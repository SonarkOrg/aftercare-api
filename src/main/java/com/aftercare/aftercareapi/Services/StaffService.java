package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.StaffDTO;
import com.aftercare.aftercareapi.Models.Dto.StaffRequest;
import com.aftercare.aftercareapi.Models.StaffMember;
import com.aftercare.aftercareapi.Repositories.StaffRepository;
import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.config.security.CurrentStaff;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/** The clinic staff directory. Deactivating a member keeps their care-team assignments and history. */
@Service
public class StaffService {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern SUBJECT = Pattern.compile("^[^\\s]+$");

    private final StaffRepository repository;
    private final AuditService audit;
    private final Clock clock;

    public StaffService(StaffRepository repository, AuditService audit, Clock clock) {
        this.repository = repository;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<StaffDTO> list(boolean includeInactive) {
        List<StaffMember> all = includeInactive ? repository.findAll() : repository.findByActiveTrue();
        // Logins are visible to administrators only (fixes display-name spoofing through linked subjects).
        boolean subjects = CurrentStaff.has(Permission.STAFF_MANAGE);
        return all.stream()
                .sorted(Comparator.comparing(StaffMember::getDisplayName, Texts.collation()).thenComparing(StaffMember::getId))
                .map(s -> toDto(s, subjects)).toList();
    }

    @Transactional
    public StaffDTO create(StaffRequest r, Actor actor) {
        Clean c = validate(r);
        checkDuplicates(c, null);
        Instant now = Instant.now(clock);
        StaffMember s = new StaffMember();
        s.setActive(true);
        s.setCreatedAt(now);
        s.setCreatedBySub(actor.sub());
        apply(s, c, r, now, actor);
        s.setPrivacyOfficer(Boolean.TRUE.equals(r.privacyOfficer()));
        s = repository.saveAndFlush(s);
        audit.recordChange(actor, AuditAction.STAFF_CREATED, null, AuditResource.STAFF, s.getId(), null);
        if (s.isPrivacyOfficer()) {
            audit.recordChange(actor, AuditAction.STAFF_ROLE_CHANGED, null, AuditResource.STAFF, s.getId(), "privacyOfficer=on");
        }
        return toDto(s, true);
    }

    @Transactional
    public StaffDTO update(Long id, StaffRequest r, Actor actor) {
        StaffMember s = find(id);
        Clean c = validate(r);
        checkDuplicates(c, id);
        List<String> changed = new ArrayList<>();
        AccessRole oldRole = s.getAccessRole();
        if (!s.getDisplayName().equals(c.displayName)) changed.add("displayName");
        if (!Objects.equals(s.getEmail(), c.email)) changed.add("email");
        if (s.getRole() != r.role()) changed.add("role");
        if (oldRole != r.accessRole()) changed.add("accessRole");
        if (!Objects.equals(s.getAuth0Subject(), c.subject)) changed.add("auth0Subject");
        // null keeps the stored value (a client that does not know the field must not clear the grant)
        boolean oldOfficer = s.isPrivacyOfficer();
        boolean newOfficer = r.privacyOfficer() == null ? oldOfficer : r.privacyOfficer();
        if (oldOfficer != newOfficer) changed.add("privacyOfficer");
        if (oldRole == AccessRole.ADMIN && s.isActive()
                && (r.accessRole() != AccessRole.ADMIN || !Objects.equals(s.getAuth0Subject(), c.subject))) {
            guardLastAdmin(s);
        }
        apply(s, c, r, Instant.now(clock), actor);
        s.setPrivacyOfficer(newOfficer);
        s = repository.saveAndFlush(s);
        audit.recordChange(actor, AuditAction.STAFF_UPDATED, null, AuditResource.STAFF, id,
                changed.isEmpty() ? null : String.join(",", changed));
        if (oldRole != r.accessRole()) {
            audit.recordChange(actor, AuditAction.STAFF_ROLE_CHANGED, null, AuditResource.STAFF, id,
                    oldRole + "->" + r.accessRole());
        }
        if (oldOfficer != newOfficer) {
            audit.recordChange(actor, AuditAction.STAFF_ROLE_CHANGED, null, AuditResource.STAFF, id,
                    "privacyOfficer=" + (newOfficer ? "on" : "off"));
        }
        return toDto(s, true);
    }

    @Transactional
    public StaffDTO deactivate(Long id, Actor actor) {
        StaffMember s = find(id);
        if (!s.isActive()) {
            throw ApiException.invalidState("Staff member is already inactive");
        }
        if (s.getAccessRole() == AccessRole.ADMIN) {
            guardLastAdmin(s);
        }
        return setActive(s, false, AuditAction.STAFF_DEACTIVATED, actor);
    }

    @Transactional
    public StaffDTO reactivate(Long id, Actor actor) {
        StaffMember s = find(id);
        if (s.isActive()) {
            throw ApiException.invalidState("Staff member is already active");
        }
        return setActive(s, true, AuditAction.STAFF_REACTIVATED, actor);
    }

    /**
     * The last active, linked administrator (one with an auth0 subject, i.e. who can log in) can be neither demoted,
     * deactivated nor unlinked or relinked. The admins are read with a row lock in this transaction, so two concurrent
     * changes cannot both pass.
     */
    private void guardLastAdmin(StaffMember target) {
        List<StaffMember> admins = repository.findByAccessRoleAndActiveTrueAndAuth0SubjectIsNotNull(AccessRole.ADMIN);
        if (admins.size() == 1 && admins.get(0).getId().equals(target.getId())) {
            throw ApiException.conflict("LAST_ADMIN", "At least one active administrator is required");
        }
    }

    private StaffDTO setActive(StaffMember s, boolean active, AuditAction action, Actor actor) {
        s.setActive(active);
        s.setUpdatedAt(Instant.now(clock));
        s.setUpdatedBySub(actor.sub());
        s = repository.saveAndFlush(s);
        audit.recordChange(actor, action, null, AuditResource.STAFF, s.getId(), null);
        return toDto(s, true);
    }

    private record Clean(String displayName, String email, String subject) {
    }

    private Clean validate(StaffRequest r) {
        Fields f = new Fields();
        String name = f.required("displayName", r.displayName(), 120);
        String email = f.optional("email", r.email(), 255);
        if (email != null) {
            if (EMAIL.matcher(email).matches()) {
                email = email.toLowerCase(Locale.ROOT);
            } else {
                f.error("email", "must be a well-formed email address");
            }
        }
        String subject = f.optional("auth0Subject", r.auth0Subject(), 255);
        if (subject != null && !SUBJECT.matcher(subject).matches()) {
            f.error("auth0Subject", "must not contain whitespace");
        }
        f.check();
        return new Clean(name, email, subject);
    }

    private void checkDuplicates(Clean c, Long selfId) {
        if (c.email != null && repository.findByEmailIgnoreCase(c.email).filter(o -> !o.getId().equals(selfId)).isPresent()
                || c.subject != null && repository.findByAuth0Subject(c.subject).filter(o -> !o.getId().equals(selfId)).isPresent()) {
            throw ApiException.conflict("DUPLICATE_STAFF", "A staff member with this email or login already exists");
        }
    }

    private void apply(StaffMember s, Clean c, StaffRequest r, Instant now, Actor actor) {
        s.setDisplayName(c.displayName);
        s.setEmail(c.email);
        s.setRole(r.role());
        s.setAccessRole(r.accessRole());
        s.setAuth0Subject(c.subject);
        s.setUpdatedAt(now);
        s.setUpdatedBySub(actor.sub());
    }

    private StaffMember find(Long id) {
        return repository.findById(id).orElseThrow(() -> ApiException.notFound("Not found"));
    }

    static StaffDTO toDto(StaffMember s, boolean includeSubject) {
        return new StaffDTO(s.getId(), s.getDisplayName(), s.getEmail(), s.getRole(), s.getAccessRole(),
                includeSubject ? s.getAuth0Subject() : null, s.isActive(), s.getCreatedAt(), s.getUpdatedAt(), s.isPrivacyOfficer());
    }
}
