package com.aftercare.aftercareapi.Services;

import com.aftercare.aftercareapi.Enums.AccessRole;
import com.aftercare.aftercareapi.Enums.AuditAction;
import com.aftercare.aftercareapi.Enums.AuditResource;
import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.Enums.PrivacyGateKey;
import com.aftercare.aftercareapi.Exceptions.ApiException;
import com.aftercare.aftercareapi.Models.PrivacyGate;
import com.aftercare.aftercareapi.Repositories.PrivacyGateRepository;
import com.aftercare.aftercareapi.config.DeploymentProfiles;
import com.aftercare.aftercareapi.config.security.RolePermissions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The privacy switches (PRIV-A-40): two decisions the clinic records before the product may collect the health-card number.
 *
 * <ul>
 *   <li>{@code NAM_COLLECTION} (decision P1): off, the four NAM write/lookup paths answer 409 {@code NAM_COLLECTION_OFF}.</li>
 *   <li>{@code HEALTH_CARD_CAPTURE} (decision Q1): off, no role holds the {@code HEALTH_CARD_CAPTURE} permission.</li>
 * </ul>
 *
 * Both are <b>enforced in deployed profiles</b> (dev, qa, staging, prod). In {@code local} and {@code test} nothing changes
 * (the desk works as before) unless {@code aftercare.privacy-gates.enforce=true} is set, which the gate tests do. When no
 * environment profile is active the gates are enforced (most protective). A missing row counts as off. The answer is cached
 * for the duration of one request and dropped when a gate changes.
 */
@Service
public class PrivacyGates {

    public static final String NAM_COLLECTION_OFF = "NAM_COLLECTION_OFF";
    public static final String NAM_COLLECTION_OFF_MESSAGE = "Health numbers are not collected in this clinic";
    static final int REF_MAX = 200;
    private static final String CACHE = PrivacyGates.class.getName() + ".open";

    private final PrivacyGateRepository repository;
    private final AuditService audit;
    private final Clock clock;
    private final boolean enforced;

    public PrivacyGates(PrivacyGateRepository repository, AuditService audit, Clock clock, Environment env,
                        @Value("${aftercare.privacy-gates.enforce:}") String enforceOverride) {
        this.repository = repository;
        this.audit = audit;
        this.clock = clock;
        this.enforced = decideEnforced(env, enforceOverride);
    }

    /**
     * The override may only FORCE enforcement on. {@code false} is accepted (and changes nothing) in {@code local} and
     * {@code test}, where gates are not enforced anyway; anywhere else it fails startup, so a deployment can never open the
     * gates by configuration instead of a recorded decision (review fix).
     */
    static boolean decideEnforced(Environment env, String override) {
        boolean deployedOrUnknown;
        try {
            deployedOrUnknown = DeploymentProfiles.isDeployed(env);
        } catch (IllegalStateException noOrManyProfiles) {
            deployedOrUnknown = true; // DeploymentProfileCheck reports it; until then, the protective answer
        }
        if (override != null && !override.isBlank()) {
            String v = override.trim();
            if (Boolean.parseBoolean(v)) {
                return true;
            }
            if (deployedOrUnknown) {
                throw new IllegalStateException("aftercare.privacy-gates.enforce may only be set to true outside the local and"
                        + " test profiles; the privacy gates open only through a recorded decision (Settings)");
            }
            if (!"false".equalsIgnoreCase(v)) {
                throw new IllegalStateException("aftercare.privacy-gates.enforce must be true or false");
            }
        }
        return deployedOrUnknown;
    }

    /** True in deployed profiles (or when forced): an off gate really blocks. */
    public boolean enforced() {
        return enforced;
    }

    /** The stored switch, whatever the profile. */
    @Transactional(readOnly = true)
    public boolean isEnabled(PrivacyGateKey gate) {
        return repository.findById(gate).map(PrivacyGate::isEnabled).orElse(false);
    }

    /** What the product acts on: the stored switch where gates are enforced, always open in local and test. */
    public boolean isOpen(PrivacyGateKey gate) {
        if (!enforced) {
            return true;
        }
        Map<PrivacyGateKey, Boolean> cache = cache();
        if (cache != null) {
            Boolean known = cache.get(gate);
            if (known != null) {
                return known;
            }
        }
        boolean open = isEnabled(gate);
        if (cache != null) {
            cache.put(gate, open);
        }
        return open;
    }

    /** 409 {@code NAM_COLLECTION_OFF} unless decision P1 is recorded (or gates are not enforced here). */
    public void requireNamCollection() {
        if (!isOpen(PrivacyGateKey.NAM_COLLECTION)) {
            throw ApiException.conflict(NAM_COLLECTION_OFF, NAM_COLLECTION_OFF_MESSAGE);
        }
    }

    /** The permissions of one person: role plus grants, minus {@code HEALTH_CARD_CAPTURE} while decision Q1 is off. */
    public List<Permission> permissions(AccessRole role, boolean privacyOfficer) {
        List<Permission> effective = RolePermissions.effective(role, privacyOfficer);
        if (!effective.contains(Permission.HEALTH_CARD_CAPTURE) || isOpen(PrivacyGateKey.HEALTH_CARD_CAPTURE)) {
            return effective;
        }
        List<Permission> reduced = new ArrayList<>(effective);
        reduced.remove(Permission.HEALTH_CARD_CAPTURE);
        return reduced;
    }

    @Transactional(readOnly = true)
    public List<PrivacyGate> all() {
        return repository.findAll().stream().sorted(Comparator.comparing(PrivacyGate::getGate)).toList();
    }

    /**
     * Records a decision. Turning a gate on needs a non-blank reference of at most 200 characters that is not NAM-shaped
     * (field {@code decisionRef}: it must not hold a structurally valid number). The audit detail of an enable keeps the
     * reference ({@code on; ref=...}), so the history survives a later off/on; a PUT that does not change the state is a no-op.
     */
    @Transactional
    public PrivacyGate set(PrivacyGateKey key, boolean enable, String decisionRef, Actor actor) {
        String ref = decisionRef == null || decisionRef.isBlank() ? null : decisionRef.trim();
        if (ref != null && ref.length() > REF_MAX) {
            throw ApiException.validation("decisionRef", "must be at most " + REF_MAX + " characters");
        }
        if (ref != null && HealthNumbers.containsValidHealthNumber(ref)) {
            throw ApiException.validation("decisionRef", "must not contain a health number");
        }
        if (enable && ref == null) {
            throw ApiException.validation("decisionRef", "is required to enable a privacy gate");
        }
        java.util.Optional<PrivacyGate> existing = repository.findById(key);
        boolean current = existing.map(PrivacyGate::isEnabled).orElse(false);
        if (current == enable) {
            // same state: no row, no audit, the reference of the decision that opened the gate is kept (review fix)
            return existing.orElseGet(() -> {
                PrivacyGate off = new PrivacyGate();
                off.setGate(key);
                return off;
            });
        }
        PrivacyGate g = existing.orElseGet(() -> {
            PrivacyGate created = new PrivacyGate();
            created.setGate(key);
            return created;
        });
        g.setEnabled(enable);
        if (ref != null || enable) {
            g.setDecisionRef(ref);
        }
        g.setDecidedAt(Instant.now(clock));
        g.setDecidedBySub(actor.sub());
        g.setDecidedByName(actor.name());
        g = repository.saveAndFlush(g);
        audit.recordChange(actor, AuditAction.PRIVACY_GATE_CHANGED, null, AuditResource.SETTINGS, null,
                "gate=" + key.name() + "; " + (enable ? "on; ref=" + ref : "off"));
        Map<PrivacyGateKey, Boolean> cache = cache();
        if (cache != null) {
            cache.clear();
        }
        return g;
    }

    @SuppressWarnings("unchecked")
    private static Map<PrivacyGateKey, Boolean> cache() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return null;
        }
        Object found = attributes.getAttribute(CACHE, RequestAttributes.SCOPE_REQUEST);
        if (found == null) {
            found = new EnumMap<PrivacyGateKey, Boolean>(PrivacyGateKey.class);
            attributes.setAttribute(CACHE, found, RequestAttributes.SCOPE_REQUEST);
        }
        return (Map<PrivacyGateKey, Boolean>) found;
    }
}
