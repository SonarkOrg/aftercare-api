package com.aftercare.aftercareapi.export;

import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Services.export.ExportData;
import com.aftercare.aftercareapi.Services.export.PdfExportRenderer;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** PRIV-A-11: the PDF is for a patient: no code, no raw boolean, question texts instead of linkIds. */
class PdfReadableTests {

    private static final Pattern CODE = Pattern.compile("[A-Z]{2,}_[A-Z_]+");
    private static final Pattern RAW = Pattern.compile("(?<![\\p{L}\\p{N}])(true|false|null)(?![\\p{L}\\p{N}])");

    private static String text(ExportData d) throws Exception {
        try (PDDocument doc = Loader.loadPDF(PdfExportRenderer.render(d))) {
            return new PDFTextStripper().getText(doc);
        }
    }

    private static ExportData full(Language lang) {
        ExportData d = ExportFixtures.full(false, true);
        List<ExportData.Response> rs = new java.util.ArrayList<>(d.responses());
        rs.add(ExportFixtures.orthoCheckIn());
        return ExportFixtures.withResponses(ExportFixtures.in(d, lang), rs);
    }

    @Test
    void noCodeAndNoRawBooleanReachesThePatientInEitherLanguage() throws Exception {
        for (Language lang : Language.values()) {
            String t = text(full(lang));
            Matcher c = CODE.matcher(t);
            assertFalse(c.find(), lang + " code token: " + (c.hitEnd() ? "" : c.group()) + "\n" + t);
            Matcher r = RAW.matcher(t);
            assertFalse(r.find(), lang + " raw value: " + (r.hitEnd() ? "" : r.group()) + "\n" + t);
            assertFalse(t.contains("PAIN") || t.contains("WOUND_") || t.contains("TEMPERATURE"), lang + " linkId\n" + t);
        }
    }

    @Test
    void questionTextsComeFromTheAnsweredDefinitionInThePdfLanguage() throws Exception {
        String fr = text(full(Language.FR));
        assertTrue(fr.contains("quelle est l'intensité de votre douleur aujourd'hui"), fr);
        assertTrue(fr.contains("Quelle est votre température"), fr);
        assertTrue(fr.contains("Je marche sans aide"), "choice answers print their display text");
        String en = text(full(Language.EN));
        assertTrue(en.contains("how bad is your pain today?"), en);
        assertTrue(en.contains("What is your temperature?"), en);
        assertTrue(en.contains("I walk without help"), en);
        assertFalse(en.contains("quelle est l'intensité"), "no French question text in the English PDF");
    }

    @Test
    void valuesAreFormattedForReading() throws Exception {
        String fr = text(full(Language.FR));
        assertTrue(fr.contains("37,2\u00a0°C") || fr.contains("37,2 °C"), "decimal comma and the unit of the definition\n" + fr);
        assertTrue(fr.contains("Oui") && fr.contains("Non"), fr);
        assertTrue(fr.contains("38,4"), fr);
        String en = text(full(Language.EN));
        assertTrue(en.contains("37.2"), en);
        assertTrue(en.contains("Yes") && en.contains("No"), en);
    }

    @Test
    void enumsGenderFileTypesAndDatesAreWords() throws Exception {
        String fr = text(full(Language.FR));
        for (String w : new String[]{"Féminin", "Grave", "Infirmier(ère)", "Chirurgie viscérale", "Résumé de congé", "Élevée", "Résolue",
                "Terminé", "Visite de suivi postopératoire", "PDF", "Équipe de soins", "15 janvier 1990", "12 octobre 2026"}) {
            assertTrue(fr.contains(w) || fr.contains(w.replace(' ', '\u00a0')), w + "\n" + fr);
        }
        assertTrue(fr.contains("Nom\u00a0:") || fr.contains("Nom :"), "non-breaking space before the colon");
        String en = text(full(Language.EN));
        for (String w : new String[]{"Female", "Severe", "Nurse", "Visceral surgery", "Discharge summary", "High", "Resolved", "Closed",
                "January 15, 1990", "October 12, 2026"}) {
            assertTrue(en.contains(w), w + "\n" + en);
        }
    }

    @Test
    void frenchColonsAreNonBreaking() throws Exception {
        // every " : " in the French text must be a no-break space before the colon, never an ordinary space
        for (String line : text(full(Language.FR)).split("\n")) {
            if (line.startsWith("Note Zzz-Test")) {
                continue; // text typed by staff stays as typed
            }
            assertFalse(line.contains(" : "), "plain space before a colon: " + line);
        }
    }
}
