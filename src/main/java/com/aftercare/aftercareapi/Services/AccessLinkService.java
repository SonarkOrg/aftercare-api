package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AccessLinkKind;
import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.config.security.CurrentStaff;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Appointment;
import com.aftercare.aftercareapi.Models.FollowUp;
import com.aftercare.aftercareapi.Models.PatientAccessLink;
import com.aftercare.aftercareapi.Repositories.PatientAccessLinkRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Issues and resolves patient access codes. The code is looked up by its SHA-256 hex and also stored
 * AES-GCM-encrypted (`code_enc`, AAD `access-link:{patientId}`) so that notifications can carry a working link;
 * only the notification renderer may decrypt it. Codes, hashes and public request paths must never be logged or
 * returned to a caller without CLINICAL_READ (A-44).
 */
@Service
public class AccessLinkService {

    public static final String NOT_FOUND_MESSAGE = "Link is invalid or expired";
    public static final Pattern CODE_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{43}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final PatientAccessLinkRepository repository;
    private final Clock clock;
    private final PhiCrypto crypto;

    public AccessLinkService(PatientAccessLinkRepository repository, Clock clock, PhiCrypto crypto) {
        this.repository = repository;
        this.clock = clock;
        this.crypto = crypto;
    }

    /** 32 random bytes, base64url without padding (43 characters). */
    public static String generateCode() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Transactional
    public String issueForFollowUp(FollowUp f, String actor) {
        revoke(repository.findByFollowUpIdAndRevokedAtIsNull(f.getId()));
        String code = generateCode();
        save(AccessLinkKind.FOLLOW_UP, f, null, code, actor);
        return code;
    }

    @Transactional
    public String issueForAppointment(Appointment a, String actor) {
        revoke(repository.findByAppointmentIdAndRevokedAtIsNull(a.getId()));
        String code = generateCode();
        save(AccessLinkKind.APPOINTMENT, null, a, code, actor);
        return code;
    }

    /** Seeder only: issues a link with a caller-chosen code. Public because the seeder lives in the config package. */
    @Transactional
    public String issueWithCode(Object target, String code, String actor) {
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new IllegalArgumentException("Access code must be 43 base64url characters");
        }
        if (target instanceof FollowUp f) {
            revoke(repository.findByFollowUpIdAndRevokedAtIsNull(f.getId()));
            save(AccessLinkKind.FOLLOW_UP, f, null, code, actor);
        } else if (target instanceof Appointment a) {
            revoke(repository.findByAppointmentIdAndRevokedAtIsNull(a.getId()));
            save(AccessLinkKind.APPOINTMENT, null, a, code, actor);
        } else {
            throw new IllegalArgumentException("Unsupported target");
        }
        return code;
    }

    /** Empty for malformed, unknown or revoked codes. The caller then checks the target's validity. */
    @Transactional(readOnly = true)
    public Optional<PatientAccessLink> resolve(String code) {
        if (code == null || !CODE_PATTERN.matcher(code).matches()) {
            return Optional.empty();
        }
        String hash = hash(code);
        Optional<PatientAccessLink> link = repository.findByCodeHash(hash);
        if (link.isEmpty()) {
            return Optional.empty();
        }
        PatientAccessLink l = link.get();
        boolean same = MessageDigest.isEqual(hash.getBytes(StandardCharsets.US_ASCII),
                l.getCodeHash().getBytes(StandardCharsets.US_ASCII));
        if (!same || l.getRevokedAt() != null) {
            return Optional.empty();
        }
        return link;
    }

    /**
     * Resolves a code to a link whose target is usable now (follow-up active within its grace day, appointment open and
     * still within its business day). Every unusable case (malformed, unknown, revoked, expired, closed, cancelled) yields the same 404.
     */
    @Transactional(readOnly = true)
    public PatientAccessLink usableLink(String code) {
        PatientAccessLink link = resolve(code).orElseThrow(AccessLinkService::notFound);
        boolean usable;
        if (link.getKind() == AccessLinkKind.FOLLOW_UP && link.getFollowUp() != null && link.getAppointment() == null) {
            usable = FollowUpService.linkUsable(link.getFollowUp(), LocalDate.now(clock));
        } else if (link.getKind() == AccessLinkKind.APPOINTMENT && link.getAppointment() != null && link.getFollowUp() == null) {
            usable = AppointmentService.linkUsable(link.getAppointment(), Instant.now(clock), clock.getZone());
        } else {
            usable = false;
        }
        if (!usable) {
            throw notFound();
        }
        return link;
    }

    /**
     * Like {@link #usableLink} but for the message thread: an appointment link opens the thread only until the start time
     * (the questionnaire stays usable until midnight). Same 404 for every unusable case.
     */
    @Transactional(readOnly = true)
    public PatientAccessLink usableThreadLink(String code) {
        PatientAccessLink link = usableLink(code);
        if (!link.isOpensThread() || !threadOpen(link)) {
            throw notFound();
        }
        return link;
    }

    /** Time rule of the thread for a usable link: an appointment link opens it only until the start time. */
    boolean threadOpen(PatientAccessLink link) {
        return link.getAppointment() == null || AppointmentService.threadOpenViaLink(link.getAppointment(), Instant.now(clock));
    }

    /** True when the page may show the Messages tab for this (usable) link. */
    public boolean messagesEnabled(PatientAccessLink link) {
        return link.isOpensThread() && threadOpen(link);
    }

    static ApiException notFound() {
        return ApiException.notFound(NOT_FOUND_MESSAGE);
    }

    @Transactional(readOnly = true)
    public Instant issuedAtForFollowUp(Long followUpId) {
        return repository.findByFollowUpIdAndRevokedAtIsNull(followUpId).stream()
                .map(PatientAccessLink::getCreatedAt).max(Instant::compareTo).orElse(null);
    }

    @Transactional(readOnly = true)
    public Instant issuedAtForAppointment(Long appointmentId) {
        return repository.findByAppointmentIdAndRevokedAtIsNull(appointmentId).stream()
                .map(PatientAccessLink::getCreatedAt).max(Instant::compareTo).orElse(null);
    }

    @Transactional(readOnly = true)
    public Map<Long, Instant> issuedAtForFollowUps(Collection<Long> ids) {
        Map<Long, Instant> out = new HashMap<>();
        if (ids.isEmpty()) {
            return out;
        }
        for (PatientAccessLink l : repository.findByFollowUpIdInAndRevokedAtIsNull(ids)) {
            out.merge(l.getFollowUp().getId(), l.getCreatedAt(), (a, b) -> a.isAfter(b) ? a : b);
        }
        return out;
    }

    @Transactional(readOnly = true)
    public Map<Long, Instant> issuedAtForAppointments(Collection<Long> ids) {
        Map<Long, Instant> out = new HashMap<>();
        if (ids.isEmpty()) {
            return out;
        }
        for (PatientAccessLink l : repository.findByAppointmentIdInAndRevokedAtIsNull(ids)) {
            out.merge(l.getAppointment().getId(), l.getCreatedAt(), (a, b) -> a.isAfter(b) ? a : b);
        }
        return out;
    }

    @Transactional
    public void deleteForAppointment(Long appointmentId) {
        repository.deleteAll(repository.findByAppointmentId(appointmentId));
        repository.flush();
    }

    private void revoke(List<PatientAccessLink> links) {
        Instant now = Instant.now(clock);
        links.forEach(l -> l.setRevokedAt(now));
        repository.saveAll(links);
        repository.flush();
    }

    /**
     * The decrypted code of the newest live link of a follow-up that has a stored code, or empty (no link, or only links
     * issued before codes were stored). Only the notification renderer may call this; never log the result.
     */
    @Transactional(readOnly = true)
    public Optional<String> currentCodeForFollowUp(Long followUpId) {
        return decryptNewest(repository.findByFollowUpIdAndRevokedAtIsNull(followUpId));
    }

    @Transactional(readOnly = true)
    public Optional<String> currentCodeForAppointment(Long appointmentId) {
        return decryptNewest(repository.findByAppointmentIdAndRevokedAtIsNull(appointmentId));
    }

    /** Cheap check for enqueue time: is there a live link with a stored code? (Nothing is decrypted.) */
    @Transactional(readOnly = true)
    public boolean hasCurrentCode(boolean followUp, Long targetId) {
        List<PatientAccessLink> links = followUp ? repository.findByFollowUpIdAndRevokedAtIsNull(targetId)
                : repository.findByAppointmentIdAndRevokedAtIsNull(targetId);
        return links.stream().anyMatch(l -> l.getCodeEnc() != null);
    }

    /** Id of the newest live link of a follow-up or appointment (for dedupe keys). */
    @Transactional(readOnly = true)
    public Optional<Long> currentLinkId(boolean followUp, Long targetId) {
        List<PatientAccessLink> links = followUp ? repository.findByFollowUpIdAndRevokedAtIsNull(targetId)
                : repository.findByAppointmentIdAndRevokedAtIsNull(targetId);
        return links.stream().map(PatientAccessLink::getId).max(Long::compareTo);
    }

    private Optional<String> decryptNewest(List<PatientAccessLink> links) {
        return links.stream().filter(l -> l.getCodeEnc() != null)
                .max(java.util.Comparator.comparing(PatientAccessLink::getCreatedAt).thenComparing(PatientAccessLink::getId))
                .flatMap(l -> {
                    try {
                        String code = crypto.decryptWithContext(l.getCodeEnc(), codeContext(patientIdOf(l)));
                        if (code == null || !CODE_PATTERN.matcher(code).matches()
                                || !MessageDigest.isEqual(hash(code).getBytes(StandardCharsets.US_ASCII),
                                l.getCodeHash().getBytes(StandardCharsets.US_ASCII))) {
                            return Optional.<String>empty();
                        }
                        return Optional.of(code);
                    } catch (IllegalStateException e) {
                        return Optional.<String>empty();
                    }
                });
    }

    /** AAD for stored link codes; distinct from the health-number AAD so the two ciphertexts are not interchangeable. */
    static String codeContext(long patientId) {
        return "access-link:" + patientId;
    }

    private static long patientIdOf(PatientAccessLink l) {
        return l.getFollowUp() != null ? l.getFollowUp().getPatient().getId() : l.getAppointment().getPatient().getId();
    }

    private void save(AccessLinkKind kind, FollowUp f, Appointment a, String code, String actor) {
        long patientId = f != null ? f.getPatient().getId() : a.getPatient().getId();
        repository.save(PatientAccessLink.builder()
                .kind(kind).followUp(f).appointment(a)
                .codeHash(hash(code))
                .codeEnc(crypto.encryptWithContext(code, codeContext(patientId)))
                .createdAt(Instant.now(clock))
                .createdBy(actor)
                // PRIV-A-44: a code issued by a staff request without CLINICAL_READ (reception) never opens the thread
                .opensThread(!CurrentStaff.inStaffRequest() || CurrentStaff.has(Permission.CLINICAL_READ))
                .build());
    }
}
