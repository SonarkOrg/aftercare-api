package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Models.Dto.ContactPreferencesDTO;
import com.aftercare.aftercareapi.Models.Dto.ContactPreferencesRequest;
import com.aftercare.aftercareapi.Models.Dto.NotificationDTO;
import com.aftercare.aftercareapi.Models.Dto.PageResponse;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Services.AuditService;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.notifications.ConsentRegrantAudit;
import com.aftercare.aftercareapi.Services.notifications.ContactPreferencesService;
import com.aftercare.aftercareapi.Services.notifications.NotificationService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contact preferences and consent, and the notification history of a patient. */
@RestController
public class NotificationController {

    private final ContactPreferencesService preferences;
    private final NotificationService notifications;
    private final ActorResolver actors;
    private final ConsentRegrantAudit regrantAudit;
    private final AuditService audit;

    public NotificationController(ContactPreferencesService preferences, NotificationService notifications, ActorResolver actors,
                                  ConsentRegrantAudit regrantAudit, AuditService audit) {
        this.audit = audit;
        this.preferences = preferences;
        this.regrantAudit = regrantAudit;
        this.notifications = notifications;
        this.actors = actors;
    }

    @GetMapping("/api/patients/{id:\\d+}/contact-preferences")
    public ContactPreferencesDTO get(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        ContactPreferencesDTO out = preferences.get(id);
        audit.recordAccess(actors.from(jwt), AuditAction.PATIENT_DATA_VIEWED, id, AuditResource.PATIENT, id,
                "section=contact-preferences");
        return out;
    }

    @PutMapping("/api/patients/{id:\\d+}/contact-preferences")
    public ContactPreferencesDTO update(@PathVariable Long id, @Valid @RequestBody ContactPreferencesRequest body,
                                        @AuthenticationPrincipal Jwt jwt) {
        Actor actor = actors.from(jwt);
        return regrantAudit.audited(actor, () -> preferences.update(id, body, actor));
    }

    @GetMapping("/api/patients/{id:\\d+}/notifications")
    public PageResponse<NotificationDTO> list(@PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size, @AuthenticationPrincipal Jwt jwt) {
        Paging.check(page, size);
        PageResponse<NotificationDTO> out = notifications.listForPatient(id, page, size);
        audit.recordAccess(actors.from(jwt), AuditAction.PATIENT_DATA_VIEWED, id, AuditResource.NOTIFICATION, null,
                "section=notifications");
        return out;
    }
}
