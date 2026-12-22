package com.aftercare.aftercareapi.Services.export;

import java.util.Locale;
import java.util.Map;

/**
 * PRIV-A-11: the words the export prints for codes. The wording is the one of the web dictionaries
 * ({@code core.fr.ts} / {@code core.en.ts}, keys {@code enum.*}, {@code patients.form.*}) so the PDF and the screens say the same
 * thing; copied by hand, so a change there must be repeated here. A value with no label THROWS (a new enum value must be labelled
 * before it can reach a patient): {@code ExportLabelsTests} loops over every printed enum in both languages.
 */
public final class ExportLabels {

    private static final String NBSP = "\u00a0";

    /** key "EnumClass.VALUE" → {fr, en}. */
    private static final Map<String, String[]> ENUMS = Map.ofEntries(
            e("AllergySeverity.SEVERE", "Grave", "Severe"), e("AllergySeverity.MODERATE", "Modérée", "Moderate"),
            e("AllergySeverity.MILD", "Légère", "Mild"), e("AllergySeverity.UNKNOWN", "Inconnue", "Unknown"),
            e("StaffRole.NURSE", "Infirmier(ère)", "Nurse"), e("StaffRole.NURSE_PRACTITIONER", "IPS", "Nurse practitioner"),
            e("StaffRole.PHYSICIAN", "Médecin", "Physician"), e("StaffRole.SURGEON", "Chirurgien(ne)", "Surgeon"),
            e("StaffRole.ANESTHESIOLOGIST", "Anesthésiologiste", "Anesthesiologist"),
            e("StaffRole.PHYSIOTHERAPIST", "Physiothérapeute", "Physiotherapist"),
            e("StaffRole.PHARMACIST", "Pharmacien(ne)", "Pharmacist"),
            e("StaffRole.ADMINISTRATIVE", "Personnel administratif", "Administrative"), e("StaffRole.OTHER", "Autre", "Other"),
            e("FollowUpStatus.ACTIVE", "Actif", "Active"), e("FollowUpStatus.CLOSED", "Terminé", "Closed"),
            e("Specialty.VISCERAL_SURGERY", "Chirurgie viscérale", "Visceral surgery"),
            e("Specialty.ORTHOPEDIC_SURGERY", "Chirurgie orthopédique", "Orthopedic surgery"),
            e("AlertSeverity.HIGH", "Élevée", "High"), e("AlertSeverity.MEDIUM", "Moyenne", "Medium"),
            e("AlertStatus.OPEN", "Ouverte", "Open"), e("AlertStatus.ACKNOWLEDGED", "Prise en charge", "Acknowledged"),
            e("AlertStatus.RESOLVED", "Résolue", "Resolved"),
            e("AppointmentType.PRE_OP_CONSULT", "Consultation préopératoire", "Pre-op consult"),
            e("AppointmentType.SURGERY", "Chirurgie", "Surgery"),
            e("AppointmentType.POST_OP_FOLLOWUP", "Visite de suivi postopératoire", "Post-op follow-up"),
            e("AppointmentType.GENERAL_CONSULT", "Consultation générale", "General consult"),
            e("AppointmentStatus.SCHEDULED", "Prévu", "Scheduled"), e("AppointmentStatus.READY", "Prêt", "Ready"),
            e("AppointmentStatus.NEEDS_REVIEW", "À examiner", "Needs review"), e("AppointmentStatus.CANCELLED", "Annulé", "Cancelled"),
            e("AppointmentStatus.COMPLETED", "Terminé", "Completed"), e("AppointmentStatus.NO_SHOW", "Absence", "No-show"),
            e("DocumentCategory.DISCHARGE_SUMMARY", "Résumé de congé", "Discharge summary"),
            e("DocumentCategory.CONSENT", "Consentement", "Consent"), e("DocumentCategory.PRESCRIPTION", "Ordonnance", "Prescription"),
            e("DocumentCategory.LAB_RESULT", "Résultat de laboratoire", "Lab result"), e("DocumentCategory.IMAGING", "Imagerie", "Imaging"),
            e("DocumentCategory.REFERRAL", "Demande de consultation", "Referral"), e("DocumentCategory.OTHER", "Autre", "Other"),
            e("MessageSender.PATIENT", "Patient", "Patient"), e("MessageSender.STAFF", "Équipe de soins", "Care team"),
            e("Language.FR", "Français", "French"), e("Language.EN", "Anglais", "English"));

    private static Map.Entry<String, String[]> e(String key, String fr, String en) {
        return Map.entry(key, new String[]{fr, en});
    }

    private ExportLabels() {
    }

    /** @throws IllegalStateException when the value has no label (never prints a code) */
    public static String label(Enum<?> value, boolean fr) {
        String[] pair = ENUMS.get(value.getDeclaringClass().getSimpleName() + "." + value.name());
        if (pair == null) {
            throw new IllegalStateException("No export label for " + value.getDeclaringClass().getSimpleName() + "." + value.name());
        }
        return fr ? pair[0] : pair[1];
    }

    public static String yesNo(boolean value, boolean fr) {
        return fr ? (value ? "Oui" : "Non") : (value ? "Yes" : "No");
    }

    /** The gender field is free text: the usual words are translated, anything else stays as typed. */
    public static String gender(String raw, boolean fr) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "m", "male", "homme", "masculin", "man" -> fr ? "Masculin" : "Male";
            case "f", "female", "femme", "féminin", "feminin", "woman" -> fr ? "Féminin" : "Female";
            case "x", "other", "autre", "non-binary", "non binaire", "non-binaire" -> "X";
            case "undisclosed" -> fr ? "Préfère ne pas répondre" : "Prefers not to say";
            default -> raw.trim();
        };
    }

    /** « PDF », « Image JPEG »…; an unknown media type is printed as stored. */
    public static String fileType(String contentType, boolean fr) {
        if (contentType == null) {
            return "";
        }
        return switch (contentType.trim().toLowerCase(Locale.ROOT)) {
            case "application/pdf" -> "PDF";
            case "image/jpeg", "image/jpg" -> fr ? "Image JPEG" : "JPEG image";
            case "image/png" -> fr ? "Image PNG" : "PNG image";
            default -> contentType;
        };
    }

    /** A label followed by its colon: French has a no-break space before « : ». */
    public static String colon(String label, boolean fr) {
        return label + (fr ? NBSP + ": " : ": ");
    }

    /** File size: octets in French (o, ko, Mo), bytes in English. */
    public static String size(long bytes, boolean fr) {
        if (bytes < 1024) {
            return bytes + NBSP + (fr ? "o" : "B");
        }
        if (bytes < 1024 * 1024) {
            return (bytes / 1024) + NBSP + (fr ? "ko" : "kB");
        }
        return (bytes / (1024 * 1024)) + NBSP + (fr ? "Mo" : "MB");
    }
}
