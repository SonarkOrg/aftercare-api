package com.aftercare.aftercareapi.Services.notifications;

import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Enums.MessageWording;
import com.aftercare.aftercareapi.Enums.NotificationChannel;
import com.aftercare.aftercareapi.Enums.NotificationTemplate;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The four patient messages in French and English. No PHI: only the first name, the clinic name and phone, and the
 * personal link may ever appear. Never a specialty, diagnosis, appointment type or appointment date, answers or health
 * numbers. The one date allowed ({@code changeDate}) is the day a contact detail was changed, used only by the notice to
 * the old contact (PRIV-A-45), which has no link and no first name.
 */
public final class NotificationTemplates {

    /** Everything a template may substitute. {@code clinicPhoneSentence*} derive from the clinic phone only. */
    public static final Set<String> ALLOWED_PLACEHOLDERS =
            Set.of("firstName", "clinicName", "link", "clinicPhoneSentenceFr", "clinicPhoneSentenceEn", "changeDate");

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");
    private static final int MAX_FIRST_NAME = 40;

    private static final Map<NotificationTemplate, String> SMS_FR = new EnumMap<>(NotificationTemplate.class);
    private static final Map<NotificationTemplate, String> SMS_EN = new EnumMap<>(NotificationTemplate.class);
    private static final Map<NotificationTemplate, String> SUBJECT_FR = new EnumMap<>(NotificationTemplate.class);
    private static final Map<NotificationTemplate, String> SUBJECT_EN = new EnumMap<>(NotificationTemplate.class);

    // NEUTRAL wording (PRIV-A-17b, art. 104 privacy by default): says only that the clinic wants an answer, never surgery,
    // follow-up or aftercare. ALL NEUTRAL TEXTS ARE PLACEHOLDERS, TO BE VALIDATED BY THE PRIVACY OFFICER (a valider par la
    // personne responsable). The French SMS lines are GSM-7 safe (à é è ù are in the GSM 03.38 basic set; only â ê î ô û ç ë ï and
    // U+00A0/U+202F would force UCS-2, so they use a plain space before ':') and stay in 160/153-character segments; the French
    // e-mail lines use proper typography.
    private static final Map<NotificationTemplate, String> SMS_FR_NEUTRAL = new EnumMap<>(NotificationTemplate.class);
    private static final Map<NotificationTemplate, String> LINE_FR_NEUTRAL = new EnumMap<>(NotificationTemplate.class);
    private static final Map<NotificationTemplate, String> SMS_EN_NEUTRAL = new EnumMap<>(NotificationTemplate.class);
    private static final Map<NotificationTemplate, String> SUBJECT_FR_NEUTRAL = new EnumMap<>(NotificationTemplate.class);
    private static final Map<NotificationTemplate, String> SUBJECT_EN_NEUTRAL = new EnumMap<>(NotificationTemplate.class);

    private static final String FOOTER_FR =
            "Ce lien est personnel\u00a0: ne le partagez pas. Ce message est envoyé automatiquement. N'y répondez pas.\n"
                    + "En cas d'urgence, composez le 911. Pour un conseil santé, appelez Info-Santé au 811.\n"
                    + "Pour ne plus recevoir ces messages, communiquez avec la clinique{clinicPhoneSentenceFr}.";
    private static final String FOOTER_EN =
            "This link is personal: do not share it. This message is sent automatically; do not reply.\n"
                    + "In an emergency, call 911. For health advice, call Info-Santé at 811.\n"
                    + "To stop receiving these messages, contact the clinic{clinicPhoneSentenceEn}.";

    // PRIV-A-45 notice to the old contact. PLACEHOLDER WORDING, TO BE VALIDATED BY THE PRIVACY OFFICER [PO]. Never the new value.
    // SMS French text is GSM-7 (é and è only; no â ê î ô û ç ë ï) once U+00A0 becomes a plain space.
    private static final String NOTICE_FR = "{clinicName}\u00a0: les coordonnées de votre dossier ont été modifiées le {changeDate}. "
            + "Si vous n'avez pas demandé ce changement, appelez la clinique{clinicPhoneSentenceFr}.";
    private static final String NOTICE_EN = "{clinicName}: the contact details in your file were changed on {changeDate}. "
            + "If you did not ask for this, call the clinic{clinicPhoneSentenceEn}.";
    private static final String NOTICE_SUBJECT_FR = "{clinicName} \u2013 Coordonnées modifiées";
    private static final String NOTICE_SUBJECT_EN = "{clinicName} - Contact details changed";

    static {
        SMS_FR.put(NotificationTemplate.FOLLOW_UP_LINK,
                "{clinicName}\u00a0: Bonjour {firstName}, voici votre lien personnel pour le suivi après votre intervention\u00a0: {link}");
        SMS_EN.put(NotificationTemplate.FOLLOW_UP_LINK,
                "{clinicName}: Hi {firstName}, here is your personal aftercare check-in link: {link}");
        SMS_FR.put(NotificationTemplate.CHECKIN_REMINDER,
                "{clinicName}\u00a0: Bonjour {firstName}, n'oubliez pas de remplir votre suivi quotidien d'aujourd'hui\u00a0: {link}");
        SMS_EN.put(NotificationTemplate.CHECKIN_REMINDER,
                "{clinicName}: Hi {firstName}, please complete today's check-in: {link}");
        SMS_FR.put(NotificationTemplate.APPOINTMENT_LINK,
                "{clinicName}\u00a0: Bonjour {firstName}, merci de remplir votre questionnaire préalable à votre rendez-vous\u00a0: {link}");
        SMS_EN.put(NotificationTemplate.APPOINTMENT_LINK,
                "{clinicName}: Hi {firstName}, please complete your questionnaire before your appointment: {link}");
        SMS_FR.put(NotificationTemplate.APPOINTMENT_REMINDER,
                "{clinicName}\u00a0: Bonjour {firstName}, rappel\u00a0: votre questionnaire préalable au rendez-vous n'est pas rempli\u00a0: {link}");
        SMS_EN.put(NotificationTemplate.APPOINTMENT_REMINDER,
                "{clinicName}: Reminder - Hi {firstName}, your pre-appointment questionnaire is not complete yet: {link}");

        SUBJECT_FR.put(NotificationTemplate.FOLLOW_UP_LINK, "{clinicName} \u2013 Votre suivi après l'intervention");
        SUBJECT_EN.put(NotificationTemplate.FOLLOW_UP_LINK, "{clinicName} - Your aftercare check-in");
        SUBJECT_FR.put(NotificationTemplate.CHECKIN_REMINDER, "{clinicName} \u2013 Rappel\u00a0: suivi quotidien");
        SUBJECT_EN.put(NotificationTemplate.CHECKIN_REMINDER, "{clinicName} - Reminder: today's check-in");
        SUBJECT_FR.put(NotificationTemplate.APPOINTMENT_LINK, "{clinicName} \u2013 Questionnaire préalable à votre rendez-vous");
        SUBJECT_EN.put(NotificationTemplate.APPOINTMENT_LINK, "{clinicName} - Questionnaire before your appointment");
        SUBJECT_FR.put(NotificationTemplate.APPOINTMENT_REMINDER, "{clinicName} \u2013 Rappel\u00a0: questionnaire préalable à votre rendez-vous");
        SUBJECT_EN.put(NotificationTemplate.APPOINTMENT_REMINDER, "{clinicName} - Reminder: pre-appointment questionnaire");

        SMS_FR_NEUTRAL.put(NotificationTemplate.FOLLOW_UP_LINK,
                "{clinicName} : Bonjour {firstName}, la clinique vous invite à répondre à quelques questions : {link}");
        LINE_FR_NEUTRAL.put(NotificationTemplate.FOLLOW_UP_LINK,
                "{clinicName}\u00a0: Bonjour {firstName}, la clinique vous invite à répondre à quelques questions\u00a0: {link}");
        SMS_EN_NEUTRAL.put(NotificationTemplate.FOLLOW_UP_LINK,
                "{clinicName}: Hi {firstName}, the clinic invites you to answer a few questions: {link}");
        SMS_FR_NEUTRAL.put(NotificationTemplate.CHECKIN_REMINDER,
                "{clinicName} : Bonjour {firstName}, vos réponses d'aujourd'hui sont attendues : {link}");
        LINE_FR_NEUTRAL.put(NotificationTemplate.CHECKIN_REMINDER,
                "{clinicName}\u00a0: Bonjour {firstName}, vos réponses d'aujourd'hui sont attendues\u00a0: {link}");
        SMS_EN_NEUTRAL.put(NotificationTemplate.CHECKIN_REMINDER,
                "{clinicName}: Hi {firstName}, today's answers are due: {link}");
        SMS_FR_NEUTRAL.put(NotificationTemplate.APPOINTMENT_LINK,
                "{clinicName} : Bonjour {firstName}, merci de répondre à quelques questions avant votre visite : {link}");
        LINE_FR_NEUTRAL.put(NotificationTemplate.APPOINTMENT_LINK,
                "{clinicName}\u00a0: Bonjour {firstName}, merci de répondre à quelques questions avant votre visite\u00a0: {link}");
        SMS_EN_NEUTRAL.put(NotificationTemplate.APPOINTMENT_LINK,
                "{clinicName}: Hi {firstName}, please answer a few questions before your visit: {link}");
        SMS_FR_NEUTRAL.put(NotificationTemplate.APPOINTMENT_REMINDER,
                "{clinicName} : Rappel - Bonjour {firstName}, vos réponses avant la visite sont attendues : {link}");
        LINE_FR_NEUTRAL.put(NotificationTemplate.APPOINTMENT_REMINDER,
                "{clinicName}\u00a0: Rappel - Bonjour {firstName}, vos réponses avant la visite sont attendues\u00a0: {link}");
        SMS_EN_NEUTRAL.put(NotificationTemplate.APPOINTMENT_REMINDER,
                "{clinicName}: Reminder - Hi {firstName}, your answers before the visit are due: {link}");

        SUBJECT_FR_NEUTRAL.put(NotificationTemplate.FOLLOW_UP_LINK, "{clinicName} \u2013 Message de la clinique");
        SUBJECT_FR_NEUTRAL.put(NotificationTemplate.APPOINTMENT_LINK, "{clinicName} \u2013 Message de la clinique");
        SUBJECT_FR_NEUTRAL.put(NotificationTemplate.CHECKIN_REMINDER, "{clinicName} \u2013 Rappel\u00a0: message de la clinique");
        SUBJECT_FR_NEUTRAL.put(NotificationTemplate.APPOINTMENT_REMINDER, "{clinicName} \u2013 Rappel\u00a0: message de la clinique");
        SUBJECT_EN_NEUTRAL.put(NotificationTemplate.FOLLOW_UP_LINK, "{clinicName} - Message from the clinic");
        SUBJECT_EN_NEUTRAL.put(NotificationTemplate.APPOINTMENT_LINK, "{clinicName} - Message from the clinic");
        SUBJECT_EN_NEUTRAL.put(NotificationTemplate.CHECKIN_REMINDER, "{clinicName} - Reminder: message from the clinic");
        SUBJECT_EN_NEUTRAL.put(NotificationTemplate.APPOINTMENT_REMINDER, "{clinicName} - Reminder: message from the clinic");
    }

    private NotificationTemplates() {
    }

    /** Subject and body of an email, or just the body of an SMS (subject null). */
    public record Rendered(String subject, String body) {
    }

    /**
     * SMS body. U+00A0 and U+202F (French typography) are outside GSM-7 and would force UCS-2 (70 characters per segment), so
     * they become a plain space here and only here: e-mail bodies keep them.
     */
    public static Rendered sms(NotificationTemplate t, Language lang, MessageWording wording, String firstName,
                               String clinicName, String link) {
        String body = fill(smsRaw(t, lang, wording), values(firstName, clinicName, null, link));
        return new Rendered(null, body.replace('\u00a0', ' ').replace('\u202f', ' '));
    }

    public static Rendered email(NotificationTemplate t, Language lang, MessageWording wording, String firstName,
                                 String clinicName, String clinicPhone, String link) {
        Function<String, String> v = values(firstName, clinicName, clinicPhone, link);
        String subject = fill(subjectRaw(t, lang, wording), v);
        String body = fill(emailLineRaw(t, lang, wording), v) + "\n\n" + fill(footerRaw(lang), v);
        return new Rendered(subject, body);
    }

    /**
     * PRIV-A-45: the notice sent to the OLD e-mail or phone after a contact change. It names the clinic and the day of the
     * change only: no link, no first name, no new value, no footer. The SMS body has no U+00A0/U+202F (GSM-7); the e-mail
     * keeps the French typography.
     *
     * @param changeDate the day of the change, already formatted by the caller ({@link #noticeDate})
     */
    public static Rendered contactChangedNotice(NotificationChannel channel, Language lang, String clinicName, String clinicPhone,
                                                String changeDate) {
        Function<String, String> v = noticeValues(clinicName, clinicPhone, changeDate);
        String body = fill(lang == Language.EN ? NOTICE_EN : NOTICE_FR, v);
        if (channel == NotificationChannel.SMS) {
            return new Rendered(null, body.replace('\u00a0', ' ').replace('\u202f', ' '));
        }
        return new Rendered(fill(lang == Language.EN ? NOTICE_SUBJECT_EN : NOTICE_SUBJECT_FR, v), body);
    }

    private static final String[] MONTHS_FR = {"janvier", "f\u00e9vrier", "mars", "avril", "mai", "juin", "juillet",
            "ao\u00fbt", "septembre", "octobre", "novembre", "d\u00e9cembre"};
    private static final String[] MONTHS_EN = {"January", "February", "March", "April", "May", "June", "July", "August",
            "September", "October", "November", "December"};

    /**
     * Day shown in the notice. E-mail: long form in the patient's language (fr-CA "30 novembre 2026", en-CA
     * "November 30, 2026"). SMS: the numeric yyyy-MM-dd form that fr-CA and en-CA both use, because the French month names
     * ao\u00fbt and f\u00e9vrier would put the SMS outside GSM-7 (u-circumflex) and double its cost.
     */
    public static String noticeDate(NotificationChannel channel, Language lang, java.time.LocalDate day) {
        if (channel == NotificationChannel.SMS) {
            return day.toString();
        }
        int m = day.getMonthValue() - 1;
        return lang == Language.EN ? MONTHS_EN[m] + " " + day.getDayOfMonth() + ", " + day.getYear()
                : day.getDayOfMonth() + (day.getDayOfMonth() == 1 ? "er " : " ") + MONTHS_FR[m] + " " + day.getYear();
    }

    /** The four templates that carry a personal link (everything except the notice to an old contact). */
    public static List<NotificationTemplate> linkTemplates() {
        List<NotificationTemplate> out = new ArrayList<>();
        for (NotificationTemplate t : NotificationTemplate.values()) {
            if (t != NotificationTemplate.CONTACT_CHANGED_NOTICE) {
                out.add(t);
            }
        }
        return out;
    }

    /** First name as it may appear in a message: trimmed, control characters removed, at most 40 characters. */
    public static String sanitizeFirstName(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        raw.codePoints().filter(cp -> !Character.isISOControl(cp)).forEach(sb::appendCodePoint);
        String s = sb.toString().trim();
        if (s.codePointCount(0, s.length()) > MAX_FIRST_NAME) {
            s = s.substring(0, s.offsetByCodePoints(0, MAX_FIRST_NAME)).trim();
        }
        return s;
    }

    /** Every raw template string of both wordings, for the no-PHI whitelist test. */
    public static List<String> allRawTemplates() {
        List<String> all = new ArrayList<>();
        for (MessageWording w : MessageWording.values()) {
            all.addAll(allRawTemplates(w));
        }
        return all;
    }

    /** Every raw template string of one wording (SMS lines, e-mail lines, subjects, footers). */
    public static List<String> allRawTemplates(MessageWording wording) {
        List<String> all = new ArrayList<>();
        for (NotificationTemplate t : linkTemplates()) {
            for (Language l : Language.values()) {
                all.add(smsRaw(t, l, wording));
                all.add(emailLineRaw(t, l, wording));
                all.add(subjectRaw(t, l, wording));
            }
        }
        all.add(FOOTER_FR);
        all.add(FOOTER_EN);
        all.add(NOTICE_FR);
        all.add(NOTICE_EN);
        all.add(NOTICE_SUBJECT_FR);
        all.add(NOTICE_SUBJECT_EN);
        return all;
    }

    /** The placeholder names used in a raw template string. */
    public static Set<String> placeholdersOf(String raw) {
        Set<String> out = new LinkedHashSet<>();
        Matcher m = PLACEHOLDER.matcher(raw);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    private static String smsRaw(NotificationTemplate t, Language lang, MessageWording wording) {
        if (wording == MessageWording.NEUTRAL) {
            return lang == Language.EN ? SMS_EN_NEUTRAL.get(t) : SMS_FR_NEUTRAL.get(t);
        }
        return lang == Language.EN ? SMS_EN.get(t) : SMS_FR.get(t);
    }

    /** First line of an e-mail: the SMS line, except French NEUTRAL which keeps accents and non-breaking spaces. */
    private static String emailLineRaw(NotificationTemplate t, Language lang, MessageWording wording) {
        if (wording == MessageWording.NEUTRAL && lang != Language.EN) {
            return LINE_FR_NEUTRAL.get(t);
        }
        return smsRaw(t, lang, wording);
    }

    private static String subjectRaw(NotificationTemplate t, Language lang, MessageWording wording) {
        if (wording == MessageWording.NEUTRAL) {
            return lang == Language.EN ? SUBJECT_EN_NEUTRAL.get(t) : SUBJECT_FR_NEUTRAL.get(t);
        }
        return lang == Language.EN ? SUBJECT_EN.get(t) : SUBJECT_FR.get(t);
    }

    private static String footerRaw(Language lang) {
        return lang == Language.EN ? FOOTER_EN : FOOTER_FR;
    }

    private static Function<String, String> noticeValues(String clinicName, String clinicPhone, String changeDate) {
        Function<String, String> base = values(null, clinicName, clinicPhone, null);
        return name -> "changeDate".equals(name) ? (changeDate == null ? "" : changeDate) : base.apply(name);
    }

    private static Function<String, String> values(String firstName, String clinicName, String clinicPhone, String link) {
        boolean phone = clinicPhone != null && !clinicPhone.isBlank();
        return name -> switch (name) {
            case "firstName" -> sanitizeFirstName(firstName);
            case "clinicName" -> clinicName == null ? "" : clinicName;
            case "link" -> link;
            case "clinicPhoneSentenceFr" -> phone ? " au " + clinicPhone.trim() : "";
            case "clinicPhoneSentenceEn" -> phone ? " at " + clinicPhone.trim() : "";
            default -> throw new IllegalStateException("Unknown template placeholder");
        };
    }

    /** Single pass, so a substituted value is never scanned for placeholders again. */
    private static String fill(String raw, Function<String, String> values) {
        Matcher m = PLACEHOLDER.matcher(raw);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement(values.apply(m.group(1))));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
