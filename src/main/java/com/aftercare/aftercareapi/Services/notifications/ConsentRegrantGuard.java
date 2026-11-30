package com.aftercare.aftercareapi.Services.notifications;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.ConsentRegrantPolicy;
import com.aftercare.aftercareapi.Enums.ContactConsent;
import com.aftercare.aftercareapi.Enums.RegrantBasis;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.ConsentRegrantRefusedException;
import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Repositories.AuditEventRepository;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.ClinicSettingsService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * EFVP A-45: the one place that decides whether a consent may be re-granted right after a contact change. Called by
 * {@link ContactPreferencesService} (preferences screen and desk shortcut) and, when phase 1C is built, by the applied
 * pre-visit proposals.
 * <p>Setting GRANTED on a file whose consent is not GRANTED is refused when the actor made ANY e-mail or phone change of
 * the patient within {@code aftercare.consent.regrant-window} (default 30 days), whoever changed it afterwards (review
 * S4: a later change by someone else must not free the first changer). "Who" comes from the {@code PATIENT_UPDATED}
 * audit rows ({@code PatientService.update} writes them in the same transaction as the change). The refusal is a
 * {@link ConsentRegrantRefusedException}; the CONTROLLER audits it after the rollback (journal [p1b-fix]: no
 * REQUIRES_NEW inside the service transaction).
 */
@Component
public class ConsentRegrantGuard {

    /** Default of {@code aftercare.consent.regrant-window} (ticket: P30D, [PO] may change it). */
    public static final String DEFAULT_REGRANT_WINDOW = "P30D";

    private final AuditEventRepository auditEvents;
    private final ClinicSettingsService settings;
    private final Clock clock;
    private final Duration regrantWindow;

    public ConsentRegrantGuard(AuditEventRepository auditEvents, ClinicSettingsService settings, Clock clock,
                               @Value("${aftercare.consent.regrant-window:" + DEFAULT_REGRANT_WINDOW + "}") Duration regrantWindow) {
        if (regrantWindow == null || regrantWindow.isNegative() || regrantWindow.isZero()) {
            throw new IllegalStateException("aftercare.consent.regrant-window must be a positive duration");
        }
        this.auditEvents = auditEvents;
        this.settings = settings;
        this.clock = clock;
        this.regrantWindow = regrantWindow;
    }

    /** What the caller must audit once the consent is saved (closed tokens only). */
    public record Regrant(RegrantBasis basis, boolean samePerson, ContactConsent from) {
        public String detail() {
            return "after=contact-change; basis=" + (basis == null ? "DESK_UNSPECIFIED" : basis.name()) + "; same-person=" + samePerson + "; from=" + from.name();
        }
    }

    /**
     * @param desk true for the desk shortcut (it has no basis field: another person may record a first answer without one,
     *             and the re-grant is returned with basis DESK_UNSPECIFIED)
     * @return what to audit, or null when nothing needs recording
     * @throws ConsentRegrantRefusedException when the actor changed a contact of this patient inside the window
     */
    public Regrant check(Patient p, ContactConsent target, Actor actor, RegrantBasis basis, Boolean confirmed, boolean desk) {
        ContactConsent from = p.getContactConsent();
        if (target != ContactConsent.GRANTED || from == ContactConsent.GRANTED || actor.sub() == null) {
            return null;
        }
        Instant since = Instant.now(clock).minus(regrantWindow);
        if (auditEvents.existsContactChangeBy(p.getId(), AuditAction.PATIENT_UPDATED, since, actor.sub())) {
            // the same person: only the CONFIRM_WITH_REASON policy lets them through, and never at the desk
            if (desk || settings.current().getConsentRegrantPolicy() != ConsentRegrantPolicy.CONFIRM_WITH_REASON) {
                throw new ConsentRegrantRefusedException(p.getId(), from);
            }
            if (basis == null) {
                throw ApiException.validation("regrantBasis", "required after a contact change");
            }
            if (!Boolean.TRUE.equals(confirmed)) {
                throw ApiException.validation("confirmed", "must be confirmed");
            }
            return new Regrant(basis, true, from);
        }
        if (!auditEvents.existsContactChange(p.getId(), AuditAction.PATIENT_UPDATED, since)) {
            return null;
        }
        if (desk) {
            // another person at the desk: no basis field there, but the re-grant must stay distinguishable in the audit
            return new Regrant(null, false, from);
        }
        if (basis == null) {
            throw ApiException.validation("regrantBasis", "required after a contact change");
        }
        return new Regrant(basis, false, from);
    }
}
