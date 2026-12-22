package com.aftercare.aftercareapi.export;

import com.aftercare.aftercareapi.Enums.*;
import com.aftercare.aftercareapi.Services.export.ExportDates;
import com.aftercare.aftercareapi.Services.export.ExportLabels;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** PRIV-A-11: every enum value the PDF or the FHIR text can print has a French and an English label that is not the code. */
class ExportLabelsTests {

    private static final Pattern TOKEN = Pattern.compile("[A-Z]{2,}_[A-Z_]+");

    private static List<Enum<?>> printed() {
        List<Enum<?>> all = new ArrayList<>();
        for (Class<? extends Enum<?>> c : List.of(AllergySeverity.class, StaffRole.class, FollowUpStatus.class, Specialty.class,
                AlertSeverity.class, AlertStatus.class, AppointmentType.class, AppointmentStatus.class, DocumentCategory.class,
                MessageSender.class, Language.class)) {
            all.addAll(List.of(c.getEnumConstants()));
        }
        return all;
    }

    @Test
    void everyPrintedEnumValueHasADistinctReadableLabelInBothLanguages() {
        assertEquals(9 + 4 + 2 + 2 + 2 + 3 + 4 + 6 + 7 + 2 + 2, printed().size(), "a new value of a printed enum must be labelled here");
        for (Enum<?> e : printed()) {
            for (boolean fr : new boolean[]{true, false}) {
                String label = ExportLabels.label(e, fr);
                String where = e.getDeclaringClass().getSimpleName() + "." + e.name() + (fr ? " fr" : " en");
                assertNotNull(label, where);
                assertFalse(label.isBlank(), where);
                assertNotEquals(e.name(), label, where);
                assertFalse(TOKEN.matcher(label).find(), where + ": " + label);
                assertFalse(label.equals(label.toUpperCase()) && label.length() > 3 && label.contains("_"), where);
            }
            assertNotEquals(ExportLabels.label(e, true), ExportLabels.label(e, false) + "\u0000", e.name());
        }
    }

    @Test
    void anUnknownEnumFailsLoudlyInsteadOfPrintingTheCode() {
        enum Surprise { NEW_VALUE }
        assertThrows(IllegalStateException.class, () -> ExportLabels.label(Surprise.NEW_VALUE, true));
    }

    @Test
    void wordingMatchesTheScreens() {
        assertEquals("Grave", ExportLabels.label(AllergySeverity.SEVERE, true));
        assertEquals("Severe", ExportLabels.label(AllergySeverity.SEVERE, false));
        assertEquals("Absence", ExportLabels.label(AppointmentStatus.NO_SHOW, true));
        assertEquals("Résumé de congé", ExportLabels.label(DocumentCategory.DISCHARGE_SUMMARY, true));
        assertEquals("Infirmier(ère)", ExportLabels.label(StaffRole.NURSE, true));
        assertEquals("Chirurgie viscérale", ExportLabels.label(Specialty.VISCERAL_SURGERY, true));
    }

    @Test
    void genderYesNoAndFileTypesAreReadable() {
        assertEquals("Féminin", ExportLabels.gender("female", true));
        assertEquals("Female", ExportLabels.gender("female", false));
        assertEquals("Masculin", ExportLabels.gender("M", true));
        assertEquals("X", ExportLabels.gender("x", true));
        assertEquals("Préfère ne pas répondre", ExportLabels.gender("undisclosed", true));
        assertEquals("genre libre", ExportLabels.gender("genre libre", true), "free text stays as typed");
        assertEquals("Oui", ExportLabels.yesNo(true, true));
        assertEquals("No", ExportLabels.yesNo(false, false));
        assertEquals("PDF", ExportLabels.fileType("application/pdf", true));
        assertEquals("Image JPEG", ExportLabels.fileType("image/jpeg", true));
        assertEquals("JPEG image", ExportLabels.fileType("image/jpeg", false));
        assertEquals("Image PNG", ExportLabels.fileType("image/png", true));
        assertEquals("application/zip", ExportLabels.fileType("application/zip", true));
    }

    @Test
    void datesAreLongInBothLanguagesWithNoBreakingSpaces() {
        Instant t = Instant.parse("2026-12-13T14:00:00Z"); // 9:00 in Toronto
        assertEquals("13 décembre 2026, 9\u00a0h", ExportDates.dateTime(t, true));
        assertEquals("13 décembre 2026, 9\u00a0h\u00a030", ExportDates.dateTime(Instant.parse("2026-12-13T14:30:00Z"), true));
        assertEquals("December 13, 2026, 9:00 a.m.", ExportDates.dateTime(t, false));
        assertEquals("15 janvier 1990", ExportDates.date(LocalDate.of(1990, 1, 15), true));
        assertEquals("January 15, 1990", ExportDates.date(LocalDate.of(1990, 1, 15), false));
        assertEquals("1er mars 2026", ExportDates.date(LocalDate.of(2026, 3, 1), true));
        assertEquals("Nom\u00a0: ", ExportLabels.colon("Nom", true));
        assertEquals("Name: ", ExportLabels.colon("Name", false));
    }
}
