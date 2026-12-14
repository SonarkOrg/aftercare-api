package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.Enums.RestrictedSection;
import com.aftercare.aftercareapi.Enums.RestrictionOverrideReason;
import com.aftercare.aftercareapi.Enums.RestrictionTargetKind;
import com.aftercare.aftercareapi.Enums.SecuritySignalKind;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Exceptions.RestrictedException;
import com.aftercare.aftercareapi.Models.Dto.RestrictionDTO;
import com.aftercare.aftercareapi.Models.Dto.RestrictionOverrideDTO;
import com.aftercare.aftercareapi.Models.Dto.RestrictionOverrideRequest;
import com.aftercare.aftercareapi.Models.Dto.RestrictionRequest;
import com.aftercare.aftercareapi.Models.PatientAccessRestriction;
import com.aftercare.aftercareapi.Models.PatientRestrictionOverride;
import com.aftercare.aftercareapi.Models.SecuritySignal;
import com.aftercare.aftercareapi.Models.StaffMember;
import com.aftercare.aftercareapi.Repositories.PatientAccessRestrictionRepository;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import com.aftercare.aftercareapi.Repositories.PatientRestrictionOverrideRepository;
import com.aftercare.aftercareapi.Repositories.SecuritySignalRepository;
import com.aftercare.aftercareapi.Repositories.StaffRepository;
import com.aftercare.aftercareapi.config.RestrictionProperties;
import com.aftercare.aftercareapi.config.security.CurrentStaff;
import com.aftercare.aftercareapi.config.security.StaffPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Art. 7 LRSSS access restrictions (PRIV-A-07): record and revoke them, decide per request whether the caller is kept out of a
 * patient's file (or a section), hide restricted patients from clinic-wide lists, and open the logged art. 7 al. 2 override.
 * <p>
 * The decision uses the staff member resolved by {@code StaffContextFilter} (request attribute); outside a staff request
 * (jobs, the seeder, the patient links) nothing is ever restricted, so notifications keep going to the patient. The caller's
 * active restrictions and overrides are read once per request and cached on the request.
 */
@Service
public class RestrictionService {

    static final String ATTRIBUTE = "aftercare.restrictions";
    private static final Ctx NONE = new Ctx(0, null, Map.of(), Map.of());

    private final PatientAccessRestrictionRepository restrictions;
    private final PatientRestrictionOverrideRepository overrides;
    private final PatientRepository patients;
    private final StaffRepository staff;
    private final SecuritySignalRepository signals;
    private final AuditService audit;
    private final RestrictionProperties props;
    private final Clock clock;

    public RestrictionService(PatientAccessRestrictionRepository restrictions, PatientRestrictionOverrideRepository overrides,
                              PatientRepository patients, StaffRepository staff, SecuritySignalRepository signals,
                              AuditService audit, RestrictionProperties props, Clock clock) {
        this.restrictions = restrictions;
        this.overrides = overrides;
        this.patients = patients;
        this.staff = staff;
        this.signals = signals;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
    }

    /** One active restriction as the check needs it. */
    private record Active(long id, Set<RestrictedSection> sections, Instant recordedAt) {
        boolean covers(RestrictedSection s) {
            return sections.contains(RestrictedSection.ALL) || sections.contains(s);
        }
    }

    /** The caller's restrictions by patient, and the patients with an unexpired override. */
    private record Ctx(long staffId, AccessRole role, Map<Long, List<Active>> byPatient, Map<Long, Instant> overrideStart) {
        boolean isEmpty() {
            return byPatient.isEmpty();
        }

        /** An override started at T bypasses only restrictions recorded at or before T; a later one applies again at once. */
        boolean bypassed(Long patientId, Active a) {
            Instant start = overrideStart.get(patientId);
            return start != null && !a.recordedAt().isAfter(start);
        }

        boolean blocks(Long patientId, Active a, RestrictedSection s) {
            return a.covers(s) && !bypassed(patientId, a);
        }
    }

    // ---- the decision

    private Ctx ctx() {
        RequestAttributes ra = RequestContextHolder.getRequestAttributes();
        if (!(ra instanceof ServletRequestAttributes sra)) {
            return NONE;
        }
        HttpServletRequest request = sra.getRequest();
        Object cached = request.getAttribute(ATTRIBUTE);
        if (cached instanceof Ctx c) {
            return c;
        }
        if (!(request.getAttribute(StaffPrincipal.ATTRIBUTE) instanceof StaffPrincipal who)) {
            return NONE; // not a staff request: never cached, a later filter step may resolve the member
        }
        Map<Long, List<Active>> byPatient = new HashMap<>();
        for (PatientAccessRestriction r : restrictions.findActiveFor(who.staffId(), who.accessRole())) {
            byPatient.computeIfAbsent(r.getPatientId(), k -> new ArrayList<>())
                    .add(new Active(r.getId(), EnumSet.copyOf(r.sectionList()), r.getRecordedAt()));
        }
        Map<Long, Instant> starts = new HashMap<>();
        if (!byPatient.isEmpty()) {
            for (Object[] row : overrides.findOverrideStarts(who.staffId(), Instant.now(clock))) {
                starts.put((Long) row[0], (Instant) row[1]);
            }
        }
        Ctx c = new Ctx(who.staffId(), who.accessRole(), byPatient, starts);
        request.setAttribute(ATTRIBUTE, c);
        return c;
    }

    /** True when the current staff request has at least one active restriction (any patient): the cheap pre-check. */
    public boolean callerHasRestrictions() {
        return !ctx().isEmpty();
    }

    /** Throws {@link RestrictedException} when the caller is kept out of {@code section} of this patient's file. */
    public void check(Long patientId, RestrictedSection section) {
        if (patientId == null) {
            return;
        }
        Ctx c = ctx();
        List<Active> mine = c.byPatient().get(patientId);
        if (mine == null || mine.stream().noneMatch(a -> c.blocks(patientId, a, section))) {
            return;
        }
        Set<RestrictedSection> all = EnumSet.noneOf(RestrictedSection.class);
        mine.stream().filter(a -> !c.bypassed(patientId, a)).forEach(a -> all.addAll(a.sections()));
        // the same list for every section asked: every section restricted for this caller on this patient
        List<String> names = all.stream().map(Enum::name).toList();
        throw new RestrictedException(patientId, section.name(), names, CurrentStaff.has(Permission.CLINICAL_READ));
    }

    /** The patients hidden from the caller's lists of {@code section} (restricted for the caller, no open override). */
    public Set<Long> hiddenPatientIds(RestrictedSection section) {
        Ctx c = ctx();
        if (c.isEmpty()) {
            return Set.of();
        }
        Set<Long> hidden = new HashSet<>();
        c.byPatient().forEach((patientId, list) -> {
            if (list.stream().anyMatch(a -> c.blocks(patientId, a, section))) {
                hidden.add(patientId);
            }
        });
        return hidden;
    }

    /** Of {@code ids}, those hidden from the caller's lists of {@code section}. */
    public Set<Long> hiddenPatientIds(java.util.Collection<Long> ids, RestrictedSection section) {
        Set<Long> hidden = hiddenPatientIds(section);
        if (hidden.isEmpty()) {
            return hidden;
        }
        Set<Long> out = new HashSet<>();
        for (Long id : ids) {
            if (hidden.contains(id)) {
                out.add(id);
            }
        }
        return out;
    }

    /** {@code items} without the rows of hidden patients; the same list when nothing is hidden. */
    public <T> List<T> visible(List<T> items, Function<T, Long> patientId, RestrictedSection section) {
        Set<Long> hidden = hiddenPatientIds(section);
        if (hidden.isEmpty() || items.isEmpty()) {
            return items;
        }
        return items.stream().filter(i -> !hidden.contains(patientId.apply(i))).toList();
    }

    // ---- recording

    @Transactional(readOnly = true)
    public List<RestrictionDTO> list(Long patientId) {
        requirePatient(patientId);
        List<PatientAccessRestriction> rows = restrictions.findByPatientIdOrderByIdDesc(patientId);
        Map<Long, String> names = new HashMap<>();
        staff.findAllById(rows.stream().map(PatientAccessRestriction::getTargetStaffId).filter(java.util.Objects::nonNull).distinct().toList())
                .forEach(s -> names.put(s.getId(), s.getDisplayName()));
        return rows.stream().map(r -> toDto(r, names.get(r.getTargetStaffId()))).toList();
    }

    @Transactional
    public RestrictionDTO create(Long patientId, RestrictionRequest req, Actor actor) {
        // shape first (a 400 even for an unknown patient), then the patient, then the staff member
        Map<String, String> errors = new LinkedHashMap<>();
        RestrictionTargetKind kind = parse(RestrictionTargetKind.class, req.targetKind(), "targetKind", errors);
        Set<RestrictedSection> sections = EnumSet.noneOf(RestrictedSection.class);
        if (req.sections() == null || req.sections().isEmpty()) {
            errors.putIfAbsent("sections", "must name at least one section");
        } else {
            for (String s : req.sections()) {
                RestrictedSection v = parse(RestrictedSection.class, s, "sections", errors);
                if (v != null) {
                    sections.add(v);
                }
            }
        }
        AccessRole role = null;
        if (kind == RestrictionTargetKind.STAFF) {
            if (req.targetStaffId() == null) {
                errors.putIfAbsent("targetStaffId", "is required for a staff target");
            }
            if (req.targetRole() != null) {
                errors.putIfAbsent("targetRole", "must be empty for a staff target");
            }
        } else if (kind == RestrictionTargetKind.ROLE) {
            if (req.targetStaffId() != null) {
                errors.putIfAbsent("targetStaffId", "must be empty for a category target");
            }
            role = parse(AccessRole.class, req.targetRole(), "targetRole", errors);
            if (role == AccessRole.ADMIN) {
                errors.putIfAbsent("targetRole", "the administrator category cannot be restricted");
                role = null;
            }
        }
        if (req.consequencesExplained() != null && !req.consequencesExplained()) {
            errors.putIfAbsent("consequencesExplained", "the consequences must be explained to the patient first (r.2 art. 4)");
        }
        if (req.noticeReceivedOn() != null && req.noticeReceivedOn().isAfter(LocalDate.now(clock))) {
            errors.putIfAbsent("noticeReceivedOn", "must not be in the future");
        }
        String reference = req.noticeReference() == null || req.noticeReference().isBlank() ? null : req.noticeReference().trim();
        if (reference != null && HealthNumbers.containsValidHealthNumber(reference)) {
            errors.putIfAbsent("noticeReference", "must not contain a health number");
        }
        if (!errors.isEmpty()) {
            throw ApiException.validation(errors);
        }
        requirePatient(patientId);
        String staffName = null;
        if (kind == RestrictionTargetKind.STAFF) {
            StaffMember target = staff.findById(req.targetStaffId()).filter(StaffMember::isActive)
                    .orElseThrow(() -> ApiException.validation("targetStaffId", "must be an active staff member"));
            if (target.getAccessRole() == AccessRole.ADMIN && target.getAuth0Subject() != null
                    && staff.findByAccessRoleAndActiveTrueAndAuth0SubjectIsNotNull(AccessRole.ADMIN).size() <= 1) {
                // the row-locked read: two concurrent restrictions cannot both pass while the clinic has one administrator
                throw ApiException.validation("targetStaffId", "cannot restrict the only active administrator");
            }
            staffName = target.getDisplayName();
        }
        PatientAccessRestriction saved = restrictions.save(new PatientAccessRestriction(patientId, kind,
                kind == RestrictionTargetKind.STAFF ? req.targetStaffId() : null, role, sections, req.noticeReceivedOn(), reference,
                true, Instant.now(clock), actor.sub(), actor.name()));
        audit.recordChange(actor, AuditAction.RESTRICTION_RECORDED, patientId, AuditResource.RESTRICTION, saved.getId(),
                "target=" + kind + "; sections=" + saved.getSections());
        return toDto(saved, staffName);
    }

    @Transactional
    public RestrictionDTO revoke(Long patientId, Long restrictionId, Actor actor) {
        requirePatient(patientId);
        PatientAccessRestriction r = restrictions.findByIdAndPatientId(restrictionId, patientId)
                .orElseThrow(() -> ApiException.notFound("Restriction not found"));
        if (r.revoke(Instant.now(clock), actor.sub(), actor.name())) {
            audit.recordChange(actor, AuditAction.RESTRICTION_REVOKED, patientId, AuditResource.RESTRICTION, r.getId(), null);
        }
        String name = r.getTargetStaffId() == null ? null : staff.findById(r.getTargetStaffId()).map(StaffMember::getDisplayName).orElse(null);
        return toDto(r, name);
    }

    /** Removes every restriction and override row of a patient file that is being deleted (no foreign key exists). */
    @Transactional
    public void purgeForPatient(Long patientId) {
        overrides.purgeByPatientId(patientId);
        restrictions.purgeByPatientId(patientId);
    }

    /**
     * A staff member cannot create or revoke a restriction that names them (SELF_RESTRICTION). Not transactional on purpose: the
     * refusal is audited with its own REQUIRES_NEW row before the exception, which would roll back an outer transaction.
     */
    public void refuseSelfCreate(Long patientId, RestrictionRequest req, long callerStaffId, Actor actor) {
        if ("STAFF".equals(req.targetKind() == null ? null : req.targetKind().trim()) && req.targetStaffId() != null
                && req.targetStaffId() == callerStaffId) {
            refuseSelf(patientId, actor);
        }
    }

    public void refuseSelfRevoke(Long patientId, Long restrictionId, long callerStaffId, Actor actor) {
        restrictions.findByIdAndPatientId(restrictionId, patientId).ifPresent(r -> {
            if (r.getTargetKind() == RestrictionTargetKind.STAFF && r.getTargetStaffId() != null && r.getTargetStaffId() == callerStaffId) {
                refuseSelf(patientId, actor);
            }
        });
    }

    private void refuseSelf(Long patientId, Actor actor) {
        if (patients.existsById(patientId)) {
            audit.recordAccess(actor, AuditAction.ACCESS_DENIED, patientId, AuditResource.RESTRICTION, null, "self-restriction");
        }
        throw ApiException.conflict("SELF_RESTRICTION", "Another administrator must change a restriction that names you");
    }

    // ---- the art. 7 al. 2 override

    /**
     * Opens (or returns the open) override of the caller on this patient. The caller must be restricted on the patient (else
     * 409: nothing to override) and a CLINICAL_READ holder (the endpoint rule). Idempotent inside the window: no new row, no new
     * audit row, no new signal. One audit row {@code RESTRICTION_OVERRIDDEN} and one signal increment per opened override.
     */
    @Transactional
    public RestrictionOverrideDTO override(Long patientId, RestrictionOverrideRequest req, Actor actor, long staffId, AccessRole role) {
        Map<String, String> errors = new LinkedHashMap<>();
        RestrictionOverrideReason reason = parse(RestrictionOverrideReason.class, req.reason(), "reason", errors);
        if (!Boolean.TRUE.equals(req.consentNotObtainableInTime())) {
            errors.putIfAbsent("consentNotObtainableInTime", "must be confirmed");
        }
        if (!errors.isEmpty()) {
            throw ApiException.validation(errors);
        }
        requirePatient(patientId);
        Instant now = Instant.now(clock);
        var open = overrides.findFirstByStaffIdAndPatientIdAndExpiresAtGreaterThanOrderByIdDesc(staffId, patientId, now);
        List<PatientAccessRestriction> mine = restrictions.findActiveFor(staffId, role).stream()
                .filter(r -> r.getPatientId().equals(patientId)).toList();
        // idempotent only while the open override still covers every active restriction (none recorded after it began)
        if (open.isPresent() && mine.stream().noneMatch(r -> r.getRecordedAt().isAfter(open.get().getStartedAt()))) {
            PatientRestrictionOverride o = open.get();
            return new RestrictionOverrideDTO(patientId, o.getStartedAt(), o.getExpiresAt(), minutes(o));
        }
        if (mine.isEmpty()) {
            throw ApiException.conflict("NO_RESTRICTION", "No restriction applies to you on this file");
        }
        int minutes = props.effectiveOverrideMinutes();
        PatientRestrictionOverride o = overrides.save(new PatientRestrictionOverride(patientId, staffId, mine.get(0).getId(), reason,
                now, now.plus(Duration.ofMinutes(minutes))));
        audit.recordChange(actor, AuditAction.RESTRICTION_OVERRIDDEN, patientId, AuditResource.RESTRICTION, mine.get(0).getId(),
                "reason=" + reason + "; minutes=" + minutes);
        signal(actor, now);
        return new RestrictionOverrideDTO(patientId, o.getStartedAt(), o.getExpiresAt(), minutes);
    }

    /** One row per (day, kind, actor): the first override creates it, the next ones count and re-open it for review. */
    private void signal(Actor actor, Instant now) {
        LocalDate day = LocalDate.now(clock);
        var existing = signals.findBySignalDayAndKindAndActorSub(day, SecuritySignalKind.RESTRICTION_OVERRIDE, actor.sub());
        if (existing.isPresent()) {
            existing.get().another();
        } else {
            signals.save(new SecuritySignal(day, SecuritySignalKind.RESTRICTION_OVERRIDE, actor.sub(), actor.name(), 1, null, now));
        }
    }

    // ---- helpers

    private static int minutes(PatientRestrictionOverride o) {
        return (int) Duration.between(o.getStartedAt(), o.getExpiresAt()).toMinutes();
    }

    private void requirePatient(Long patientId) {
        if (!patients.existsById(patientId)) {
            throw new PatientNotFoundException();
        }
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String value, String field, Map<String, String> errors) {
        if (value == null || value.isBlank()) {
            errors.putIfAbsent(field, "must not be blank");
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim());
        } catch (IllegalArgumentException e) {
            errors.putIfAbsent(field, "is not a valid value");
            return null;
        }
    }

    private static RestrictionDTO toDto(PatientAccessRestriction r, String staffName) {
        return new RestrictionDTO(r.getId(), r.getPatientId(), r.getTargetKind(), r.getTargetStaffId(), staffName, r.getTargetRole(),
                r.sectionList(), r.getNoticeReceivedOn(), r.getNoticeReference(), r.isConsequencesExplained(), r.getRecordedAt(),
                r.getRecordedByName(), r.getRevokedAt(), r.getRevokedByName());
    }
}
