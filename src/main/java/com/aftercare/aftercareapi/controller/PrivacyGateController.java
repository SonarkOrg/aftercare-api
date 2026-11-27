package com.aftercare.aftercareapi.controller;

import com.aftercare.aftercareapi.Enums.PrivacyGateKey;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.Dto.PrivacyGateDTO;
import com.aftercare.aftercareapi.Models.Dto.PrivacyGateRequest;
import com.aftercare.aftercareapi.Models.PrivacyGate;
import com.aftercare.aftercareapi.Services.ActorResolver;
import com.aftercare.aftercareapi.Services.PrivacyGates;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Privacy switches (PRIV-A-40), SETTINGS_MANAGE (ADMIN). The decider's login subject is never returned. */
@RestController
public class PrivacyGateController {

    private final PrivacyGates gates;
    private final ActorResolver actors;

    public PrivacyGateController(PrivacyGates gates, ActorResolver actors) {
        this.gates = gates;
        this.actors = actors;
    }

    @GetMapping("/api/settings/privacy-gates")
    public List<PrivacyGateDTO> list() {
        return gates.all().stream().map(PrivacyGateController::toDto).toList();
    }

    @PutMapping("/api/settings/privacy-gates/{gate}")
    public PrivacyGateDTO set(@PathVariable String gate, @Valid @RequestBody PrivacyGateRequest body, @AuthenticationPrincipal Jwt jwt) {
        PrivacyGateKey key;
        try {
            key = PrivacyGateKey.valueOf(gate);
        } catch (IllegalArgumentException unknown) {
            throw ApiException.notFound("Not found");
        }
        return toDto(gates.set(key, body.enabled(), body.decisionRef(), actors.from(jwt)));
    }

    private static PrivacyGateDTO toDto(PrivacyGate g) {
        return new PrivacyGateDTO(g.getGate(), g.isEnabled(), g.getDecisionRef(), g.getDecidedAt(), g.getDecidedByName());
    }
}
