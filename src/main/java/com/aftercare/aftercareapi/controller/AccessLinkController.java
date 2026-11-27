package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Models.Dto.RevokedLinksDTO;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.LinkRevocationService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Link revocation without reissue (PRIV-A-06). No body; answers {@code {"revoked": n}} (n may be 0), 404 for an unknown
 * target. The public side answers a revoked code with the same 404 as an unknown one.
 */
@RestController
public class AccessLinkController {

    private final LinkRevocationService revocation;
    private final ActorResolver actors;

    public AccessLinkController(LinkRevocationService revocation, ActorResolver actors) {
        this.revocation = revocation;
        this.actors = actors;
    }

    /** CLINICAL_WRITE. */
    @PostMapping("/api/follow-ups/{id:\\d+}/access-code/revoke")
    public RevokedLinksDTO revokeFollowUp(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return revocation.revokeForFollowUp(id, actors.from(jwt));
    }

    /** APPOINTMENT_WRITE (reception included). */
    @PostMapping("/api/appointments/{id:\\d+}/access-code/revoke")
    public RevokedLinksDTO revokeAppointment(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return revocation.revokeForAppointment(id, actors.from(jwt));
    }

    /** PATIENT_WRITE: every live link of every follow-up and appointment of the patient. */
    @PostMapping("/api/patients/{id:\\d+}/access-links/revoke")
    public RevokedLinksDTO revokeAllForPatient(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return revocation.revokeAllForPatient(id, actors.from(jwt));
    }
}
