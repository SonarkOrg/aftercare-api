package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.ContactConsent;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.ContactConsentRequest;
import com.aftercare.aftercareapi.Models.Dto.ContactConsentResponse;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.Actor;
import com.aftercare.aftercareapi.Services.notifications.ConsentRegrantAudit;
import com.aftercare.aftercareapi.Services.notifications.ContactPreferencesService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Front-desk consent capture: one click, without touching the channel or the language (spec 5.5). */
@RestController
public class DeskConsentController {

    private final ContactPreferencesService preferences;
    private final ActorResolver actors;
    private final ConsentRegrantAudit regrantAudit;

    public DeskConsentController(ContactPreferencesService preferences, ActorResolver actors, ConsentRegrantAudit regrantAudit) {
        this.preferences = preferences;
        this.regrantAudit = regrantAudit;
        this.actors = actors;
    }

    @PutMapping("/api/patients/{id:\\d+}/contact-consent")
    public ResponseEntity<ContactConsentResponse> setConsent(@PathVariable Long id,
                                                             @RequestBody(required = false) ContactConsentRequest body,
                                                             @AuthenticationPrincipal Jwt jwt) {
        // the body is checked before the patient lookup, so {} answers 400 even for an unknown id
        ContactConsent value = parse(body == null ? null : body.contactConsent());
        Actor actor = actors.from(jwt);
        ContactConsent stored = regrantAudit.audited(actor, () -> preferences.setConsent(id, value, actor));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ContactConsentResponse(stored));
    }

    private static ContactConsent parse(String raw) {
        if (raw != null) {
            for (ContactConsent c : new ContactConsent[]{ContactConsent.GRANTED, ContactConsent.WITHDRAWN}) {
                if (c.name().equals(raw)) {
                    return c;
                }
            }
        }
        throw ApiException.validation("contactConsent", "must be GRANTED or WITHDRAWN");
    }
}
