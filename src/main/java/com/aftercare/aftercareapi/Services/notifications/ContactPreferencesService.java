package com.aftercare.aftercareapi.Services.notifications;

import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.ContactConsent;
import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Exceptions.ConsentRegrantRefusedException;
import com.aftercare.aftercareapi.Exceptions.Patients.PatientNotFoundException;
import com.aftercare.aftercareapi.Models.ClinicSettings;
import com.aftercare.aftercareapi.Models.Dto.ContactPreferencesDTO;
import com.aftercare.aftercareapi.Models.Dto.ContactPreferencesRequest;
import com.aftercare.aftercareapi.Models.Patient;
import com.aftercare.aftercareapi.Repositories.AuditEventRepository;
import com.aftercare.aftercareapi.Repositories.PatientRepository;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Services.ClinicSettingsService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Per-patient channel, language and consent. Consent gates every send; changes are audited by field name only. */
@Service
public class ContactPreferencesService {

    /** Subject that {@code PatientService} stamps when a contact change resets the consent to UNKNOWN. */
    public static final String CONTACT_CHANGE_SUB = "system:contact-change";

    /** EFVP A-45 (desk part): default of {@code aftercare.consent.regrant-window} (ticket: P30D, [PO] may change it). */
    public static final String DEFAULT_REGRANT_WINDOW = "P30D";

    private final PatientRepository patients;
    private final ClinicSettingsService settings;
    private final AuditService audit;
    private final AuditEventRepository auditEvents;
    private final Clock clock;
    private final Duration regrantWindow;

    public ContactPreferencesService(PatientRepository patients, ClinicSettingsService settings, AuditService audit,
                                     AuditEventRepository auditEvents, Clock clock,
                                     @Value("${aftercare.consent.regrant-window:" + DEFAULT_REGRANT_WINDOW + "}") Duration regrantWindow) {
        if (regrantWindow == null || regrantWindow.isNegative() || regrantWindow.isZero()) {
            throw new IllegalStateException("aftercare.consent.regrant-window must be a positive duration");
        }
        this.regrantWindow = regrantWindow;
        this.patients = patients;
        this.auditEvents = auditEvents;
        this.settings = settings;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public ContactPreferencesDTO get(Long patientId) {
        Patient p = patients.findById(patientId).orElseThrow(PatientNotFoundException::new);
        return toDto(p, settings.current());
    }

    @Transactional
    public ContactPreferencesDTO update(Long patientId, ContactPreferencesRequest r, Actor actor) {
        Patient p = patients.findById(patientId).orElseThrow(PatientNotFoundException::new);
        if (r.contactConsent() == ContactConsent.UNKNOWN && p.getContactConsent() != ContactConsent.UNKNOWN) {
            throw ApiException.validation("contactConsent", "cannot be reset to UNKNOWN");
        }
        checkRegrant(p, r.contactConsent(), actor);
        List<String> changed = new ArrayList<>();
        if (p.getPreferredChannel() != r.preferredChannel()) changed.add("preferredChannel");
        if (p.getPreferredLanguage() != r.language()) changed.add("language");
        boolean consentChanged = p.getContactConsent() != r.contactConsent();
        if (consentChanged) changed.add("contactConsent");
        p.setPreferredChannel(r.preferredChannel());
        p.setPreferredLanguage(r.language());
        if (consentChanged) {
            p.setContactConsent(r.contactConsent());
            p.setContactConsentUpdatedAt(Instant.now(clock));
            p.setContactConsentUpdatedBySub(actor.sub());
            p.setContactConsentUpdatedByName(actor.name());
        }
        patients.saveAndFlush(p);
        if (!changed.isEmpty()) {
            changed.sort(null);
            audit.recordChange(actor, AuditAction.CONTACT_PREFERENCES_UPDATED, patientId, AuditResource.PATIENT, patientId,
                    String.join(",", changed));
        }
        return toDto(p, settings.current());
    }

    /**
     * Desk shortcut: records a FIRST consent answer only (channel and language untouched). The same value again writes
     * nothing. UNKNOWN is never a valid answer here (a consent is not reset through this path).
     * <p>It never overrides an answer already given (GRANTED ↔ WITHDRAWN) and never re-grants a consent that a contact
     * change has just reset to UNKNOWN: those stay in the patient file ({@code PUT …/contact-preferences}), where the
     * EFVP control A-45 (second person, reason or notice to the old contact) will sit. Otherwise « change the e-mail,
     * one click on the desk, send the link » would redirect the patient's messages in three clicks.
     */
    @Transactional
    public ContactConsent setConsent(Long patientId, ContactConsent consent, Actor actor) {
        if (consent == null || consent == ContactConsent.UNKNOWN) {
            throw ApiException.validation("contactConsent", "must be GRANTED or WITHDRAWN");
        }
        Patient p = patients.findById(patientId).orElseThrow(PatientNotFoundException::new);
        ContactConsent from = p.getContactConsent();
        if (from == consent) {
            return consent;
        }
        if (from != ContactConsent.UNKNOWN) {
            throw ApiException.invalidState("Consent is already recorded; change it in the patient's contact preferences");
        }
        if (CONTACT_CHANGE_SUB.equals(p.getContactConsentUpdatedBySub())) {
            throw ApiException.invalidState("Consent was reset by a contact change; record it in the patient's contact preferences");
        }
        checkRegrant(p, consent, actor);
        p.setContactConsent(consent);
        p.setContactConsentUpdatedAt(Instant.now(clock));
        p.setContactConsentUpdatedBySub(actor.sub());
        p.setContactConsentUpdatedByName(actor.name());
        patients.saveAndFlush(p);
        audit.recordChange(actor, AuditAction.CONTACT_PREFERENCES_UPDATED, patientId, AuditResource.PATIENT, patientId,
                "contactConsent; via=desk; from=" + from.name());
        return consent;
    }

    /**
     * A-45 (desk part). Setting GRANTED on a file whose consent is not GRANTED is refused when the actor made ANY e-mail or
     * phone change of the patient within {@code aftercare.consent.regrant-window} (default 30 days), whoever changed it
     * afterwards (review S4: a later change by someone else must not free the first changer). "Who" comes from the
     * {@code PATIENT_UPDATED} audit rows ({@code PatientService.update} writes them in the same transaction as the
     * change). Another staff member can record it. The refusal is a {@link ConsentRegrantRefusedException}; the
     * CONTROLLER audits it after the rollback (journal [p1b-fix]: no REQUIRES_NEW inside the service transaction).
     */
    private void checkRegrant(Patient p, ContactConsent target, Actor actor) {
        ContactConsent from = p.getContactConsent();
        if (target != ContactConsent.GRANTED || from == ContactConsent.GRANTED || actor.sub() == null) {
            return;
        }
        Instant since = Instant.now(clock).minus(regrantWindow);
        if (auditEvents.existsContactChangeBy(p.getId(), AuditAction.PATIENT_UPDATED, since, actor.sub())) {
            throw new ConsentRegrantRefusedException(p.getId(), from);
        }
    }

    private static ContactPreferencesDTO toDto(Patient p, ClinicSettings cfg) {
        Language effective = p.getPreferredLanguage() != null ? p.getPreferredLanguage() : cfg.getDefaultLanguage();
        boolean email = cfg.isEmailEnabled() && Recipients.email(p.getEmail()).isPresent();
        boolean sms = cfg.isSmsEnabled() && Recipients.phoneE164(p.getPhone()).isPresent();
        return new ContactPreferencesDTO(p.getId(), p.getPreferredChannel(), p.getPreferredLanguage(), effective,
                p.getContactConsent(), p.getContactConsentUpdatedAt(), p.getContactConsentUpdatedByName(), email, sms);
    }
}
