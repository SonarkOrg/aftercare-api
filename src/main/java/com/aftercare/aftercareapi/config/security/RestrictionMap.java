package com.aftercare.aftercareapi.config.security;

import com.aftercare.aftercareapi.Enums.Permission;
import com.aftercare.aftercareapi.Enums.RestrictedSection;
import org.springframework.http.HttpMethod;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.aftercare.aftercareapi.Enums.RestrictedSection.*;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

/**
 * Which section of a patient's file each {@link AccessPolicy} rule touches, and how to find the patient (PRIV-A-07). Keyed by
 * method and rule pattern, so the table follows the policy: {@code RestrictionMappingTests} fails when a rule on a patient-scoped
 * path has neither an entry here nor an entry in {@link #EXEMPT}.
 * <p>
 * Routes that carry the patient id in the body ({@code POST /api/appointments}, {@code POST /api/appointments/walk-in}) and the
 * clinic-wide lists are not here: the controller checks the first, the services filter the others.
 */
public final class RestrictionMap {

    /** Where the patient id comes from: the path ({@code /api/patients/{id}/...}) or the entity named by the first id. */
    public enum Scope { PATIENT, APPOINTMENT, DOCUMENT, NOTE, ALERT, FOLLOW_UP }

    public record Entry(Scope scope, RestrictedSection section) {
    }

    /**
     * Rules on a patient-scoped path that are NOT checked: the access log (AUDIT_READ must stay readable by someone restricted by
     * name, or the restriction could not be reviewed) and the four restriction routes themselves.
     */
    public static final Set<String> EXEMPT = Set.of(
            "GET /api/patients/*/audit",
            "GET /api/patients/*/restrictions",
            "POST /api/patients/*/restrictions",
            "POST /api/patients/*/restrictions/*/revoke",
            "POST /api/patients/*/restriction-override");

    private static final Map<String, Entry> ENTRIES = new HashMap<>();

    private static void add(HttpMethod m, String pattern, Scope scope, RestrictedSection section) {
        ENTRIES.put(m + " " + pattern, new Entry(scope, section));
    }

    private static void patient(HttpMethod m, String suffix, RestrictedSection section) {
        add(m, "/api/patients/*" + suffix, Scope.PATIENT, section);
    }

    static {
        // demographics, contact details, consent, flags, notifications, links, the art. 265 register, the health card at the desk
        patient(GET, "", DEMOGRAPHICS);
        patient(PUT, "", DEMOGRAPHICS);
        patient(DELETE, "", DEMOGRAPHICS);
        // PRIV-A-10: destroying the whole file touches every section, so the controller also refuses a caller restricted on ANY section
        patient(GET, "/destruction-preview", ALL);
        patient(POST, "/destroy", ALL);
        // PRIV-A-11: the export carries every section, so the controller also refuses a caller restricted on ANY section
        patient(POST, "/export", ALL);
        patient(PUT, "/health-card", DEMOGRAPHICS);
        patient(DELETE, "/health-card", DEMOGRAPHICS);
        patient(GET, "/emergency-contacts", DEMOGRAPHICS);
        patient(POST, "/emergency-contacts", DEMOGRAPHICS);
        patient(PUT, "/emergency-contacts/*", DEMOGRAPHICS);
        patient(DELETE, "/emergency-contacts/*", DEMOGRAPHICS);
        patient(GET, "/contact-preferences", DEMOGRAPHICS);
        patient(PUT, "/contact-preferences", DEMOGRAPHICS);
        patient(PUT, "/contact-consent", DEMOGRAPHICS);
        patient(GET, "/duplicate-flags", DEMOGRAPHICS);
        patient(POST, "/duplicate-flags", DEMOGRAPHICS);
        patient(POST, "/duplicate-flags/*/clear", DEMOGRAPHICS);
        patient(GET, "/notifications", DEMOGRAPHICS);
        patient(POST, "/access-links/revoke", DEMOGRAPHICS);
        patient(GET, "/communications", DEMOGRAPHICS);
        patient(POST, "/communications", DEMOGRAPHICS);

        // medical file: summary, health number, the four medical lists, the care team
        patient(GET, "/medical", MEDICAL);
        patient(PUT, "/health-number", MEDICAL);
        patient(DELETE, "/health-number", MEDICAL);
        patient(POST, "/health-number/reveal", MEDICAL);
        for (String item : new String[]{"allergies", "medications", "procedures", "diagnoses"}) {
            patient(POST, "/" + item, MEDICAL);
            patient(PUT, "/" + item + "/*", MEDICAL);
            patient(DELETE, "/" + item + "/*", MEDICAL);
        }
        patient(GET, "/care-team", MEDICAL);
        patient(POST, "/care-team", MEDICAL);
        patient(DELETE, "/care-team/*", MEDICAL);

        // notes and timeline
        patient(GET, "/timeline", TIMELINE_NOTES);
        patient(POST, "/notes", TIMELINE_NOTES);
        add(PUT, "/api/notes/*", Scope.NOTE, TIMELINE_NOTES);
        add(POST, "/api/notes/*/delete", Scope.NOTE, TIMELINE_NOTES);

        // documents
        patient(GET, "/documents", DOCUMENTS);
        patient(POST, "/documents", DOCUMENTS);
        add(GET, "/api/documents/*/content", Scope.DOCUMENT, DOCUMENTS);
        add(POST, "/api/documents/*/delete", Scope.DOCUMENT, DOCUMENTS);

        // messages
        patient(GET, "/messages", MESSAGES);
        patient(POST, "/messages", MESSAGES);
        patient(POST, "/messages/read", MESSAGES);

        // follow-ups, check-ins, alerts
        patient(POST, "/follow-ups", FOLLOW_UPS_CHECKINS_ALERTS);
        patient(GET, "/follow-ups", FOLLOW_UPS_CHECKINS_ALERTS);
        patient(GET, "/check-ins", FOLLOW_UPS_CHECKINS_ALERTS);
        patient(GET, "/alerts", FOLLOW_UPS_CHECKINS_ALERTS);
        for (String suffix : new String[]{"/access-code", "/access-code/revoke", "/access-code/copied", "/close", "/send-link"}) {
            add(POST, "/api/follow-ups/*" + suffix, Scope.FOLLOW_UP, FOLLOW_UPS_CHECKINS_ALERTS);
        }
        add(POST, "/api/alerts/*/acknowledge", Scope.ALERT, FOLLOW_UPS_CHECKINS_ALERTS);
        add(POST, "/api/alerts/*/resolve", Scope.ALERT, FOLLOW_UPS_CHECKINS_ALERTS);

        // appointments, arrivals, the appointment link
        patient(GET, "/appointments", APPOINTMENTS);
        add(GET, "/api/appointments/*", Scope.APPOINTMENT, APPOINTMENTS);
        add(PUT, "/api/appointments/*", Scope.APPOINTMENT, APPOINTMENTS);
        add(DELETE, "/api/appointments/*", Scope.APPOINTMENT, APPOINTMENTS);
        for (String suffix : new String[]{"/access-code", "/access-code/revoke", "/access-code/copied", "/review", "/status",
                "/send-link", "/arrival", "/walk-in/undo", "/card-note"}) {
            HttpMethod m = "/card-note".equals(suffix) ? PUT : POST;
            add(m, "/api/appointments/*" + suffix, Scope.APPOINTMENT, APPOINTMENTS);
        }
        add(DELETE, "/api/appointments/*/arrival", Scope.APPOINTMENT, APPOINTMENTS);
    }

    private RestrictionMap() {
    }

    public static Optional<Entry> lookup(AccessPolicy.Rule rule) {
        return Optional.ofNullable(ENTRIES.get(rule.method() + " " + rule.pattern()));
    }

    public static boolean isExempt(AccessPolicy.Rule rule) {
        return rule.permission() == Permission.AUDIT_READ || EXEMPT.contains(rule.method() + " " + rule.pattern());
    }

    /** Every mapped key ("METHOD pattern"), for the completeness test. */
    public static Set<String> keys() {
        return Set.copyOf(ENTRIES.keySet());
    }
}
