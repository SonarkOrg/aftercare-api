package com.aftercare.aftercareapi.Services.notifications;

import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Enums.MessageWording;
import com.aftercare.aftercareapi.Enums.NotificationTemplate;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static com.aftercare.aftercareapi.Enums.NotificationTemplate.*;
import static org.junit.jupiter.api.Assertions.*;

class NotificationTemplatesTests {

    private static final String LINK = "https://app.test/q/CODE";

    private static String sms(NotificationTemplate t, Language l) {
        return NotificationTemplates.sms(t, l, MessageWording.STANDARD, "Marie", "Clinique Saint-Laurent", LINK).body();
    }

    @Test
    void smsTextsAreExact() {
        assertEquals("Clinique Saint-Laurent : Bonjour Marie, voici votre lien personnel pour le suivi après votre intervention : " + LINK, sms(FOLLOW_UP_LINK, Language.FR));
        assertEquals("Clinique Saint-Laurent: Hi Marie, here is your personal aftercare check-in link: " + LINK, sms(FOLLOW_UP_LINK, Language.EN));
        assertEquals("Clinique Saint-Laurent : Bonjour Marie, n'oubliez pas de remplir votre suivi quotidien d'aujourd'hui : " + LINK, sms(CHECKIN_REMINDER, Language.FR));
        assertEquals("Clinique Saint-Laurent: Hi Marie, please complete today's check-in: " + LINK, sms(CHECKIN_REMINDER, Language.EN));
        assertEquals("Clinique Saint-Laurent : Bonjour Marie, merci de remplir votre questionnaire préalable à votre rendez-vous : " + LINK, sms(APPOINTMENT_LINK, Language.FR));
        assertEquals("Clinique Saint-Laurent: Hi Marie, please complete your questionnaire before your appointment: " + LINK, sms(APPOINTMENT_LINK, Language.EN));
        assertEquals("Clinique Saint-Laurent : Bonjour Marie, rappel : votre questionnaire préalable au rendez-vous n'est pas rempli : " + LINK, sms(APPOINTMENT_REMINDER, Language.FR));
        assertEquals("Clinique Saint-Laurent: Reminder - Hi Marie, your pre-appointment questionnaire is not complete yet: " + LINK, sms(APPOINTMENT_REMINDER, Language.EN));
        assertNull(NotificationTemplates.sms(FOLLOW_UP_LINK, Language.FR, MessageWording.STANDARD, "Marie", "C", LINK).subject());
    }

    private static NotificationTemplates.Rendered email(NotificationTemplate t, Language l, String phone) {
        return NotificationTemplates.email(t, l, MessageWording.STANDARD, "Marie", "Clinique Saint-Laurent", phone, LINK);
    }

    @Test
    void emailSubjectsAreExact() {
        assertEquals("Clinique Saint-Laurent \u2013 Votre suivi après l'intervention", email(FOLLOW_UP_LINK, Language.FR, null).subject());
        assertEquals("Clinique Saint-Laurent - Your aftercare check-in", email(FOLLOW_UP_LINK, Language.EN, null).subject());
        assertEquals("Clinique Saint-Laurent \u2013 Rappel\u00a0: suivi quotidien", email(CHECKIN_REMINDER, Language.FR, null).subject());
        assertEquals("Clinique Saint-Laurent - Reminder: today's check-in", email(CHECKIN_REMINDER, Language.EN, null).subject());
        assertEquals("Clinique Saint-Laurent \u2013 Questionnaire préalable à votre rendez-vous", email(APPOINTMENT_LINK, Language.FR, null).subject());
        assertEquals("Clinique Saint-Laurent - Questionnaire before your appointment", email(APPOINTMENT_LINK, Language.EN, null).subject());
        assertEquals("Clinique Saint-Laurent \u2013 Rappel\u00a0: questionnaire préalable à votre rendez-vous", email(APPOINTMENT_REMINDER, Language.FR, null).subject());
        assertEquals("Clinique Saint-Laurent - Reminder: pre-appointment questionnaire", email(APPOINTMENT_REMINDER, Language.EN, null).subject());
    }

    @Test
    void emailBodyIsTheSmsLineThenTheFooter() {
        String fr = email(FOLLOW_UP_LINK, Language.FR, "514-555-0199").body();
        assertEquals(sms(FOLLOW_UP_LINK, Language.FR).replace(" : ", "\u00a0: ") + "\n\n"
                + "Ce lien est personnel\u00a0: ne le partagez pas. Ce message est envoyé automatiquement. N'y répondez pas.\n"
                + "En cas d'urgence, composez le 911. Pour un conseil santé, appelez Info-Santé au 811.\n"
                + "Pour ne plus recevoir ces messages, communiquez avec la clinique au 514-555-0199.", fr);
        String en = email(CHECKIN_REMINDER, Language.EN, "514-555-0199").body();
        assertEquals(sms(CHECKIN_REMINDER, Language.EN) + "\n\n"
                + "This link is personal: do not share it. This message is sent automatically; do not reply.\n"
                + "In an emergency, call 911. For health advice, call Info-Santé at 811.\n"
                + "To stop receiving these messages, contact the clinic at 514-555-0199.", en);
    }

    @Test
    void theFooterWithoutAClinicPhone() {
        assertTrue(email(FOLLOW_UP_LINK, Language.FR, null).body().endsWith("communiquez avec la clinique."));
        assertTrue(email(FOLLOW_UP_LINK, Language.FR, "  ").body().endsWith("communiquez avec la clinique."));
        assertTrue(email(FOLLOW_UP_LINK, Language.EN, null).body().endsWith("contact the clinic."));
    }

    @Test
    void onlyTheWhitelistedPlaceholdersAreUsed() {
        Set<String> used = new HashSet<>();
        for (String raw : NotificationTemplates.allRawTemplates()) {
            used.addAll(NotificationTemplates.placeholdersOf(raw));
        }
        assertEquals(Set.of("firstName", "clinicName", "link", "clinicPhoneSentenceFr", "clinicPhoneSentenceEn", "changeDate"), used);
        assertEquals(NotificationTemplates.ALLOWED_PLACEHOLDERS, used);
        // rendering leaves no placeholder behind and never mentions clinical words
        for (NotificationTemplate t : NotificationTemplates.linkTemplates()) {
            for (Language l : Language.values()) {
                String all = email(t, l, "514-555-0199").subject() + email(t, l, "514-555-0199").body() + sms(t, l);
                assertFalse(all.contains("{"), all);
                for (String banned : BANNED_WORDS) {
                    assertFalse(all.toLowerCase().contains(banned), t + " " + l + " mentions " + banned);
                }
            }
        }
    }

    private static final java.util.List<String> BANNED_WORDS = java.util.List.of("surgery", "chirurgie", "orthop", "visceral",
            "diagnos", "ramq", "genou", "knee", "consult", "rendez-vous le", "appointment on");

    @Test
    void worstCaseSmsStaysUnder320Characters() {
        String name = "N".repeat(60); // cut to 40
        String clinic = "C".repeat(120);
        String link = "https://app.example.ca/q/" + "x".repeat(43);
        for (MessageWording w : MessageWording.values()) {
            for (NotificationTemplate t : NotificationTemplates.linkTemplates()) {
                for (Language l : Language.values()) {
                    String body = NotificationTemplates.sms(t, l, w, name, clinic, link).body();
                    assertTrue(body.length() <= 320, w + " " + t + " " + l + " " + body.length());
                }
            }
        }
    }

    @Test
    void firstNameIsTrimmedCleanedAndCut() {
        assertEquals("Marie", NotificationTemplates.sanitizeFirstName("  Marie \n"));
        assertEquals("MarieClaire", NotificationTemplates.sanitizeFirstName("Marie\u0000\u0007\r\n\tClaire"));
        assertEquals(40, NotificationTemplates.sanitizeFirstName("A".repeat(100)).length());
        assertEquals("", NotificationTemplates.sanitizeFirstName(null));
        String body = NotificationTemplates.sms(FOLLOW_UP_LINK, Language.EN, MessageWording.STANDARD, "Eve\nEvil", "Clinic", LINK).body();
        assertFalse(body.contains("\n"));
        assertTrue(body.contains("Hi EveEvil,"));
    }

    @Test
    void aFirstNameLookingLikeAPlaceholderIsNotExpanded() {
        String body = NotificationTemplates.sms(FOLLOW_UP_LINK, Language.EN, MessageWording.STANDARD, "{link}", "Clinic", LINK).body();
        assertTrue(body.contains("Hi {link},"), body);
    }

    // ---- PRIV-A-17b neutral wording

    private static final java.util.List<String> CLINICAL_WORDS = java.util.List.of("interven", "chirurg", "surg", "aftercare",
            "suivi", "follow-up", "opérat", "post-op");

    @Test
    void bothWordingsUseOnlyTheWhitelistedPlaceholders() {
        for (MessageWording w : MessageWording.values()) {
            for (String raw : NotificationTemplates.allRawTemplates(w)) {
                assertTrue(NotificationTemplates.ALLOWED_PLACEHOLDERS.containsAll(NotificationTemplates.placeholdersOf(raw)), w + " " + raw);
            }
        }
    }

    @Test
    void neutralTextsMentionNoSurgeryOrFollowUp() {
        for (String raw : NotificationTemplates.allRawTemplates(MessageWording.NEUTRAL)) {
            for (String banned : CLINICAL_WORDS) {
                assertFalse(raw.toLowerCase().contains(banned), raw + " mentions " + banned);
            }
        }
        for (NotificationTemplate t : NotificationTemplates.linkTemplates()) {
            for (Language l : Language.values()) {
                String all = NotificationTemplates.email(t, l, MessageWording.NEUTRAL, "Marie", "Clinique Saint-Laurent", "514-555-0199", LINK).subject()
                        + NotificationTemplates.email(t, l, MessageWording.NEUTRAL, "Marie", "Clinique Saint-Laurent", "514-555-0199", LINK).body()
                        + NotificationTemplates.sms(t, l, MessageWording.NEUTRAL, "Marie", "Clinique Saint-Laurent", LINK).body();
                for (String banned : CLINICAL_WORDS) {
                    assertFalse(all.toLowerCase().contains(banned), t + " " + l + " mentions " + banned);
                }
            }
        }
    }

    // GSM 03.38 basic set and extension table
    private static final String GSM_BASIC = "@\u00a3$\u00a5\u00e8\u00e9\u00f9\u00ec\u00f2\u00c7\n\u00d8\u00f8\r\u00c5\u00e5\u0394_\u03a6\u0393\u039b\u03a9\u03a0\u03a8\u03a3\u0398\u039e"
            + "\u00c6\u00e6\u00df\u00c9 !\"#\u00a4%&'()*+,-./0123456789:;<=>?\u00a1ABCDEFGHIJKLMNOPQRSTUVWXYZ\u00c4\u00d6\u00d1\u00dc\u00a7"
            + "\u00bfabcdefghijklmnopqrstuvwxyz\u00e4\u00f6\u00f1\u00fc\u00e0";
    private static final String GSM_EXT = "^{}\\[~]|\u20ac";

    static int gsmUnits(String s) {
        int units = 0;
        for (char c : s.toCharArray()) {
            if (GSM_BASIC.indexOf(c) >= 0) units += 1;
            else if (GSM_EXT.indexOf(c) >= 0) units += 2;
            else throw new AssertionError("not GSM-7: U+" + Integer.toHexString(c) + " in " + s);
        }
        return units;
    }

    @Test
    void neutralSmsBodiesArePureGsm7AndTheLongestFitsTwoSegments() {
        String link77 = "https://app.example.ca/q/" + "x".repeat(52);
        assertEquals(77, link77.length());
        for (NotificationTemplate t : NotificationTemplates.linkTemplates()) {
            for (Language l : Language.values()) {
                String body = NotificationTemplates.sms(t, l, MessageWording.NEUTRAL, "Marie", "Clinique Saint-Laurent", link77).body();
                int units = gsmUnits(body);
                assertTrue(units <= 306, t + " " + l + " " + units);
            }
        }
        int fr = gsmUnits(NotificationTemplates.sms(APPOINTMENT_LINK, Language.FR, MessageWording.NEUTRAL, "Marie", "Clinique Saint-Laurent", link77).body());
        assertTrue(fr > 160 && fr <= 306, "FR APPOINTMENT_LINK = 2 segments, was " + fr);
        // proper French spelling: à and é are in the GSM-7 basic set, so they cost nothing (review fix)
        String sms = NotificationTemplates.sms(FOLLOW_UP_LINK, Language.FR, MessageWording.NEUTRAL, "Marie", "C", LINK).body();
        assertTrue(sms.contains("répondre à quelques questions"), sms);
        assertFalse(sms.contains("repondre"), sms);
        assertTrue(NotificationTemplates.sms(CHECKIN_REMINDER, Language.FR, MessageWording.NEUTRAL, "Marie", "C", LINK).body().contains("vos réponses"));
    }

    @Test
    void smsBodiesNeverCarryNonBreakingSpacesButEmailsKeepThem() {
        for (MessageWording w : MessageWording.values()) {
            for (NotificationTemplate t : NotificationTemplates.linkTemplates()) {
                for (Language l : Language.values()) {
                    String sms = NotificationTemplates.sms(t, l, w, "Marie", "Clinique Saint-Laurent", LINK).body();
                    assertFalse(sms.contains("\u00a0") || sms.contains("\u202f"), w + " " + t + " " + l);
                }
            }
        }
        // the STANDARD French SMS has the same text as before with a plain space; the e-mail line keeps the NBSP
        assertTrue(NotificationTemplates.email(FOLLOW_UP_LINK, Language.FR, MessageWording.STANDARD, "Marie", "C", null, LINK).body().contains("C\u00a0: Bonjour"));
        assertTrue(NotificationTemplates.email(FOLLOW_UP_LINK, Language.FR, MessageWording.NEUTRAL, "Marie", "C", null, LINK).body().contains("répondre à"));
    }

    @Test
    void neutralTextsAreDistinctFromStandard() {
        for (NotificationTemplate t : NotificationTemplates.linkTemplates()) {
            for (Language l : Language.values()) {
                assertNotEquals(NotificationTemplates.sms(t, l, MessageWording.STANDARD, "M", "C", LINK).body(),
                        NotificationTemplates.sms(t, l, MessageWording.NEUTRAL, "M", "C", LINK).body());
            }
        }
    }

    // ---- PRIV-A-45: the notice to the OLD contact has its own render path (no link, no first name, no footer)

    private static final String CHANGE_DATE = "2026-11-30";

    @Test
    void theContactChangedNoticeNamesTheClinicAndTheDateAndNothingElse() {
        for (Language l : Language.values()) {
            for (com.aftercare.aftercareapi.Enums.NotificationChannel ch : com.aftercare.aftercareapi.Enums.NotificationChannel.values()) {
                NotificationTemplates.Rendered r = NotificationTemplates.contactChangedNotice(ch, l, "Clinique Zzz-Test", "514-555-0199", CHANGE_DATE);
                String all = (r.subject() == null ? "" : r.subject()) + r.body();
                assertFalse(all.contains("{"), all);
                assertTrue(all.contains("Clinique Zzz-Test") && all.contains(CHANGE_DATE) && all.contains("514-555-0199"), all);
                assertFalse(all.toLowerCase().contains("http") || all.contains("lien") || all.contains("link"), "no link in the notice: " + all);
                assertEquals(ch == com.aftercare.aftercareapi.Enums.NotificationChannel.EMAIL, r.subject() != null);
                for (String banned : BANNED_WORDS) {
                    assertFalse(all.toLowerCase().contains(banned), banned);
                }
            }
        }
        assertTrue(NotificationTemplates.contactChangedNotice(com.aftercare.aftercareapi.Enums.NotificationChannel.EMAIL, Language.EN,
                "C", null, CHANGE_DATE).body().endsWith("call the clinic."), "no phone: the sentence closes cleanly");
    }

    @Test
    void theNoticeSmsIsPureGsm7WithoutNbspAndTheEmailKeepsFrenchTypography() {
        String sms = NotificationTemplates.contactChangedNotice(com.aftercare.aftercareapi.Enums.NotificationChannel.SMS, Language.FR,
                "Clinique Saint-Laurent", "514-555-0199", CHANGE_DATE).body();
        assertFalse(sms.contains("\u00a0") || sms.contains("\u202f"), sms);
        assertTrue(gsmUnits(sms) <= 306, "at most two segments, was " + gsmUnits(sms));
        gsmUnits(NotificationTemplates.contactChangedNotice(com.aftercare.aftercareapi.Enums.NotificationChannel.SMS, Language.EN,
                "Clinique Saint-Laurent", "514-555-0199", CHANGE_DATE).body());
        NotificationTemplates.Rendered mail = NotificationTemplates.contactChangedNotice(com.aftercare.aftercareapi.Enums.NotificationChannel.EMAIL,
                Language.FR, "Clinique Saint-Laurent", "514-555-0199", CHANGE_DATE);
        assertTrue(mail.body().contains("Clinique Saint-Laurent\u00a0: "), mail.body());
    }

    @Test
    void theNoticeTemplateIsNotAMemberOfTheLinkTemplates() {
        assertFalse(NotificationTemplates.linkTemplates().contains(NotificationTemplate.CONTACT_CHANGED_NOTICE));
        assertEquals(4, NotificationTemplates.linkTemplates().size());
        // the raw notice strings are part of the whitelist test
        assertTrue(NotificationTemplates.allRawTemplates().stream().anyMatch(r -> r.contains("{changeDate}")));
    }

    @Test
    void noticeDateIsLocalizedForEmailAndNumericForSmsInEveryMonth() {
        var email = com.aftercare.aftercareapi.Enums.NotificationChannel.EMAIL;
        var sms = com.aftercare.aftercareapi.Enums.NotificationChannel.SMS;
        assertEquals("1er ao\u00fbt 2026", NotificationTemplates.noticeDate(email, Language.FR, java.time.LocalDate.of(2026, 8, 1)));
        assertEquals("30 novembre 2026", NotificationTemplates.noticeDate(email, Language.FR, java.time.LocalDate.of(2026, 11, 30)));
        assertEquals("February 3, 2026", NotificationTemplates.noticeDate(email, Language.EN, java.time.LocalDate.of(2026, 2, 3)));
        for (int m = 1; m <= 12; m++) {
            java.time.LocalDate d = java.time.LocalDate.of(2026, m, 15);
            for (Language l : Language.values()) {
                assertEquals(d.toString(), NotificationTemplates.noticeDate(sms, l, d));
                String body = NotificationTemplates.contactChangedNotice(sms, l, "Clinique Zzz-Test", "514-555-0199",
                        NotificationTemplates.noticeDate(sms, l, d)).body();
                assertTrue(gsmUnits(body) <= 306, "month " + m + " " + l + ": " + gsmUnits(body));
            }
        }
    }
}
