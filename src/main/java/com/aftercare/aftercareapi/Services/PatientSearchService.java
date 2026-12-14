package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Appointment;
import com.aftercare.aftercareapi.Models.Dto.PatientMatchDTO;
import com.aftercare.aftercareapi.Models.Dto.PatientSearchRequest;
import com.aftercare.aftercareapi.Models.Dto.PatientSearchResponse;
import com.aftercare.aftercareapi.Models.Dto.TodayAppointmentDTO;
import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Repositories.AppointmentRepository;
import com.aftercare.aftercareapi.Repositories.PatientDuplicateFlagRepository;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import com.aftercare.aftercareapi.config.security.CurrentStaff;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Front-desk patient search (spec 11.3). Two steps so the controller can apply the rate limit between them: {@link #parse}
 * validates the request without touching the database, {@link #run} reads. Nothing here logs or returns the number, its mask
 * or the query. Desk shapes only ({@link DeskPatients}).
 */
@Service
public class PatientSearchService {

    public static final int MAX_MATCHES = 8;
    public static final int MAX_CANDIDATES = 5;
    private static final int NAME_PAGE = 200;
    private static final int PHONE_PAGE = 50;
    private static final Pattern DIGITS_4_10 = Pattern.compile("^\\d{4,10}$");
    private static final String REQUIRED = "query, dateOfBirth, phoneDigits or healthNumber is required";

    public enum Mode { HEALTH_NUMBER, NAME, PHONE }

    /** A validated request. {@code nam} is the normalized number (card mode only); never printed. */
    public record Query(Mode mode, String nam, List<String> tokens, LocalDate dateOfBirth, String phoneDigits) {
        public boolean card() {
            return mode == Mode.HEALTH_NUMBER;
        }

        /** {@code HEALTH_NUMBER}, {@code NAME}, {@code DOB} or {@code PHONE}: the {@code by=} value of the audit detail. */
        public String by() {
            return mode == Mode.NAME && tokens.isEmpty() ? "DOB" : mode.name();
        }

        @Override
        public String toString() {
            return "Query[" + mode + "]";
        }
    }

    /** The response and the ids the audit batch covers (matches and candidates). */
    public record Result(PatientSearchResponse response, List<Long> patientIds, String by) {
    }

    private final PatientRepository patients;
    private final AppointmentRepository appointments;
    private final PatientDuplicateFlagRepository flags;
    private final PhiCrypto crypto;
    private final Clock clock;

    private final RestrictionService restrictions;

    public PatientSearchService(PatientRepository patients, AppointmentRepository appointments,
                                PatientDuplicateFlagRepository flags, PhiCrypto crypto, Clock clock, RestrictionService restrictions) {
        this.restrictions = restrictions;
        this.patients = patients;
        this.appointments = appointments;
        this.flags = flags;
        this.crypto = crypto;
        this.clock = clock;
    }

    /** Shape, permission and format checks. No database access. */
    public Query parse(PatientSearchRequest req) {
        String health = blankToNull(req == null ? null : req.healthNumber());
        String query = blankToNull(req == null ? null : req.query());
        LocalDate dob = req == null ? null : req.dateOfBirth();
        String phone = blankToNull(req == null ? null : req.phoneDigits());
        boolean nameForm = query != null || dob != null;
        int forms = (health != null ? 1 : 0) + (nameForm ? 1 : 0) + (phone != null ? 1 : 0);
        if (forms != 1) {
            throw ApiException.validation("query", REQUIRED);
        }
        if (health != null) {
            if (!CurrentStaff.has(Permission.HEALTH_CARD_CAPTURE)) {
                throw ApiException.forbidden("FORBIDDEN", "You do not have permission for this action");
            }
            String nam = HealthNumbers.normalize(health);
            if (!HealthNumbers.isValid(nam)) {
                throw ApiException.validation("healthNumber", "must be a valid RAMQ number (4 letters, 8 digits)");
            }
            return new Query(Mode.HEALTH_NUMBER, nam, List.of(), null, null);
        }
        if (phone != null) {
            if (!DIGITS_4_10.matcher(phone).matches()) {
                throw ApiException.validation("phoneDigits", "must be 4 to 10 digits");
            }
            return new Query(Mode.PHONE, null, List.of(), null, phone);
        }
        List<String> tokens = query == null ? List.of() : NameKeys.queryTokens(query);
        if (query != null && tokens.stream().mapToInt(String::length).sum() < 2) {
            throw ApiException.validation("query", "must be at least 2 characters");
        }
        return new Query(Mode.NAME, null, tokens, dob, null);
    }

    /** {@code keyedHash("aftercare/audit-probe/v1", nam)} for a card lookup: the audit row of a fruitless lookup carries only this. */
    public String probeHash(Query q) {
        return q.nam() == null ? null : crypto.keyedHash("aftercare/audit-probe/v1", q.nam());
    }

    @Transactional(readOnly = true)
    public Result run(Query q) {
        LocalDate today = LocalDate.now(clock);
        return switch (q.mode()) {
            case HEALTH_NUMBER -> byHealthNumber(q, today);
            case NAME -> byName(q, today);
            case PHONE -> byPhone(q, today);
        };
    }

    private Result byHealthNumber(Query q, LocalDate today) {
        List<Patient> found = shown(patients.findByHealthNumberHashOrderByIdAsc(crypto.blindIndex(q.nam()),
                PageRequest.of(0, MAX_MATCHES)));
        List<String> warnings = new ArrayList<>();
        List<PatientMatchDTO> candidates = List.of();
        List<PatientMatchDTO> matches;
        if (found.isEmpty()) {
            List<LocalDate> dates = HealthNumbers.birthDates(q.nam(), today);
            List<Patient> byDate = dates.isEmpty() ? List.of()
                    : patients.findWithoutNumberBornOn(dates, PageRequest.of(0, NAME_PAGE));
            matches = List.of();
            Map<Long, List<Appointment>> open = openByPatient(byDate, today);
            candidates = build(limited(byDate, open, MAX_CANDIDATES), p -> "CARD_BIRTH_DATE", today, open);
        } else {
            Map<Long, List<Appointment>> open = openByPatient(found, today);
            matches = build(limited(found, open, MAX_MATCHES), p -> "HEALTH_NUMBER", today, open);
            if (found.size() >= 2) {
                warnings.add("SHARED_CARD");
            } else if (found.get(0).getDateOfBirth() != null
                    && !HealthNumbers.consistentWithBirthDate(q.nam(), found.get(0).getDateOfBirth())) {
                warnings.add("CARD_BIRTH_DATE_MISMATCH");
            }
        }
        return result(Mode.HEALTH_NUMBER, matches, candidates, warnings, q.by());
    }

    private Result byName(Query q, LocalDate today) {
        List<Patient> raw;
        if (q.tokens().isEmpty()) {
            raw = patients.findByDateOfBirthOrderByIdAsc(q.dateOfBirth(), PageRequest.of(0, NAME_PAGE));
        } else {
            String longest = q.tokens().stream().max(Comparator.comparingInt(String::length)).orElseThrow();
            Pageable page = PageRequest.of(0, NAME_PAGE);
            raw = q.dateOfBirth() == null ? patients.searchByToken(longest, page)
                    : patients.searchByTokenAndDob(longest, q.dateOfBirth(), page);
            raw = raw.stream().filter(p -> q.tokens().stream()
                    .allMatch(t -> NameKeys.matches(t, p.getFirstNameKey(), p.getLastNameKey(), p.getNameTokens()))).toList();
        }
        raw = shown(raw);
        Map<Long, List<Appointment>> open = openByPatient(raw, today);
        List<PatientMatchDTO> matches = build(limited(raw, open, MAX_MATCHES), p -> q.tokens().isEmpty() ? "DOB" : "NAME", today, open);
        return result(Mode.NAME, matches, List.of(), List.of(), q.by());
    }

    private Result byPhone(Query q, LocalDate today) {
        String reversed = new StringBuilder(q.phoneDigits()).reverse().toString();
        List<Patient> raw = shown(patients.searchByPhoneRev(reversed, PageRequest.of(0, PHONE_PAGE)));
        Map<Long, List<Appointment>> open = openByPatient(raw, today);
        return result(Mode.PHONE, build(limited(raw, open, MAX_MATCHES), p -> "PHONE", today, open), List.of(), List.of(), q.by());
    }

    private static Result result(Mode mode, List<PatientMatchDTO> matches, List<PatientMatchDTO> candidates,
                                 List<String> warnings, String by) {
        List<Long> ids = new ArrayList<>();
        for (PatientMatchDTO m : matches) {
            ids.add(m.patient().id());
        }
        for (PatientMatchDTO m : candidates) {
            ids.add(m.patient().id());
        }
        return new Result(new PatientSearchResponse(mode.name(), matches, candidates, List.copyOf(warnings)), ids, by);
    }

    // ---- shared with the duplicate guard and the clinical number path

    /** Match records for {@code found}, in the given order (the duplicate guard and the clinical number path use this). */
    @Transactional(readOnly = true)
    public List<PatientMatchDTO> build(List<Patient> found, Function<Patient, String> matchedBy, LocalDate today) {
        return build(found, matchedBy, today, openByPatient(found, today));
    }

    /** The patients of {@code list} that an art. 7 restriction does not hide from this caller (DEMOGRAPHICS). */
    private List<Patient> shown(List<Patient> list) {
        return restrictions.visible(list, Patient::getId, com.aftercare.aftercareapi.Enums.RestrictedSection.DEMOGRAPHICS);
    }

    /** One query for today's open appointments of all given patients, grouped by patient, by time. */
    private Map<Long, List<Appointment>> openByPatient(List<Patient> found, LocalDate today) {
        Map<Long, List<Appointment>> out = new HashMap<>();
        if (found.isEmpty()) {
            return out;
        }
        Instant start = today.atStartOfDay(clock.getZone()).toInstant();
        Instant end = today.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        appointments.findByPatientIdInAndScheduledAtGreaterThanEqualAndScheduledAtLessThan(
                        found.stream().map(Patient::getId).toList(), start, end).stream()
                .filter(a -> AppointmentService.isOpen(a.getStatus()))
                .sorted(Comparator.comparing(Appointment::getScheduledAt).thenComparing(Appointment::getId))
                .forEach(a -> out.computeIfAbsent(a.getPatient().getId(), k -> new ArrayList<>()).add(a));
        return out;
    }

    /** One query for the open duplicate flags, then the records. */
    private List<PatientMatchDTO> build(List<Patient> found, Function<Patient, String> matchedBy, LocalDate today,
                                        Map<Long, List<Appointment>> open) {
        found = shown(found); // PRIV-A-07: also the duplicate-guard candidates, so a 409 body never names a hidden file
        if (found.isEmpty()) {
            return List.of();
        }
        Set<Long> flagged = new HashSet<>(flags.findPatientIdsWithOpenFlag(found.stream().map(Patient::getId).toList()));
        List<PatientMatchDTO> out = new ArrayList<>();
        for (Patient p : found) {
            List<TodayAppointmentDTO> todays = open.getOrDefault(p.getId(), List.of()).stream()
                    .map(a -> new TodayAppointmentDTO(a.getId(), LocalDateTime.ofInstant(a.getScheduledAt(), clock.getZone()),
                            a.getType(), a.getStatus(), a.getArrivedAt() != null)).toList();
            out.add(new PatientMatchDTO(DeskPatients.toDto(p, today, flagged.contains(p.getId())), matchedBy.apply(p), todays));
        }
        return out;
    }

    /** Open appointment today first, then last name key, first name key, id; at most {@code max}. */
    private static List<Patient> limited(List<Patient> raw, Map<Long, List<Appointment>> open, int max) {
        Comparator<String> text = Comparator.nullsLast(Comparator.<String>naturalOrder());
        return raw.stream()
                .sorted(Comparator.<Patient, Boolean>comparing(p -> !open.containsKey(p.getId()))
                        .thenComparing(Patient::getLastNameKey, text)
                        .thenComparing(Patient::getFirstNameKey, text)
                        .thenComparing(Patient::getId))
                .limit(max).toList();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
