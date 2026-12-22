package com.aftercare.aftercareapi.export;

import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Services.export.ExportData;
import com.aftercare.aftercareapi.Services.export.PdfExportRenderer;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** PRIV-A-11 acceptance 4 at the renderer level (pure, no database). */
class PdfExportRendererTests {

    private static String text(byte[] pdf) throws Exception {
        try (PDDocument d = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(d);
        }
    }

    private static int pages(byte[] pdf) throws Exception {
        try (PDDocument d = Loader.loadPDF(pdf)) {
            return d.getNumberOfPages();
        }
    }

    private static ExportData withNotes(ExportData d, List<ExportData.Note> notes, Language lang) {
        return new ExportData(d.generatedAt(), d.clinicName(), lang, d.includeDocuments(), d.patient(), d.contacts(), d.allergies(),
                d.medications(), d.procedures(), d.diagnoses(), d.followUps(), d.responses(), d.alerts(), d.appointments(), notes,
                d.documents(), d.messages(), d.careTeam());
    }

    @Test
    void startsWithPdfMagicAndCarriesNamesSectionsAndFrenchTypography() throws Exception {
        byte[] pdf = PdfExportRenderer.render(ExportFixtures.full(false, false));
        assertEquals("%PDF-", new String(pdf, 0, 5, StandardCharsets.ISO_8859_1));
        String t = text(pdf);
        assertTrue(t.contains("Éloïse-Œuvre"), t);
        assertTrue(t.contains("Allergies"));
        assertTrue(t.contains("« œdème léger »"), t);
        assertTrue(t.contains("Document confidentiel"));
        assertTrue(t.contains("Clinique Zzz-Test"));
        assertTrue(t.contains("22 décembre 2026"), "long date in the header");
        assertTrue(t.matches("(?s).*Page 1 / \\d+.*"), t);
        assertFalse(t.contains("\u25A1") || t.contains("\uFFFD"), "no replacement glyph: " + t);
        assertFalse(t.contains("pas pu être affichés"), "no warning when every character has a glyph");
        assertTrue(t.contains("Zzz-Test pénicilline") && t.contains("Urticaire"));
        assertTrue(t.contains("Zzz-Test sommaire"), "documents are listed by title");
        assertFalse(t.contains(ExportFixtures.NAM));
    }

    /** « Allergies : Aucun » would be a clinical statement nobody made; an empty list only means nothing was recorded. */
    @Test
    void anEmptyListSaysNothingWasRecordedAndNeverNone() throws Exception {
        for (Language lang : List.of(Language.FR, Language.EN)) {
            ExportData d = ExportFixtures.full(false, false);
            String t = text(PdfExportRenderer.render(new ExportData(d.generatedAt(), d.clinicName(), lang, false, d.patient(), d.contacts(),
                    List.of(), List.of(), d.procedures(), d.diagnoses(), d.followUps(), d.responses(), d.alerts(), d.appointments(),
                    d.notes(), d.documents(), d.messages(), d.careTeam())));
            String said = lang == Language.FR ? "Rien de consigné au dossier" : "Nothing recorded in the file";
            assertEquals(2, t.split(said, -1).length - 1, t);
            assertFalse(t.matches("(?s).*\\b(Aucune?|None)\\b.*"), t);
        }
    }

    @Test
    void englishLabelsAndTheHealthNumberOnlyWhenIncluded() throws Exception {
        ExportData fr = ExportFixtures.full(false, true);
        ExportData en = new ExportData(fr.generatedAt(), fr.clinicName(), Language.EN, false, fr.patient(), fr.contacts(), fr.allergies(),
                fr.medications(), fr.procedures(), fr.diagnoses(), fr.followUps(), fr.responses(), fr.alerts(), fr.appointments(),
                fr.notes(), fr.documents(), fr.messages(), fr.careTeam());
        String t = text(PdfExportRenderer.render(en));
        assertTrue(t.contains("Medications") && t.contains("Confidential document"), t);
        assertTrue(t.contains(ExportFixtures.NAM));
    }

    @Test
    void charactersTheFontLacksBecomeAVisiblePlaceholderAndOneWarningLine() throws Exception {
        ExportData d = withNotes(ExportFixtures.full(false, false),
                List.of(new ExportData.Note(1, "avant 漢字 après \uD83D\uDE00 fin", Instant.parse("2026-10-12T15:00:00Z"))), Language.FR);
        String t = text(PdfExportRenderer.render(d));
        assertTrue(t.contains("avant") && t.contains("après") && t.contains("fin"));
        assertFalse(t.contains("漢"));
        assertTrue(t.contains("\u25A1"), "a visible placeholder replaces the missing glyphs: " + t);
        assertEquals(1, t.split("pas pu être affichés", -1).length - 1, "one warning line");
        assertTrue(t.contains("export structuré"));
    }

    @Test
    void patientTextIsNeverMarkupAndControlCharactersDoNotBreakTheDocument() throws Exception {
        String nasty = "<b>gras</b> (parenthèse ouverte \\ antislash %%PDF-1.4 /Name << >> \u0000\u0007 tab\there";
        ExportData d = withNotes(ExportFixtures.full(false, false), List.of(new ExportData.Note(1, nasty, Instant.parse("2026-10-12T15:00:00Z"))), Language.FR);
        String t = text(PdfExportRenderer.render(d));
        assertTrue(t.contains("<b>gras</b>"), t);
        assertTrue(t.contains("(parenthèse ouverte \\ antislash"), t);
        assertTrue(t.contains("<< >>"));
    }

    @Test
    void aVeryLongWordWrapsInsteadOfRunningOffThePage() throws Exception {
        String word = "Zzz".repeat(300);
        ExportData d = withNotes(ExportFixtures.full(false, false), List.of(new ExportData.Note(1, word, Instant.parse("2026-10-12T15:00:00Z"))), Language.FR);
        byte[] pdf = PdfExportRenderer.render(d);
        String t = text(pdf).replace("\n", "").replace(" ", "");
        assertTrue(t.contains(word), "every character survives the wrapping");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            // no text position beyond the page's right edge
            var stripper = new PDFTextStripper() {
                float maxX = 0;
                @Override
                protected void processTextPosition(org.apache.pdfbox.text.TextPosition tp) {
                    maxX = Math.max(maxX, tp.getXDirAdj() + tp.getWidthDirAdj());
                    super.processTextPosition(tp);
                }
            };
            stripper.getText(doc);
            assertTrue(stripper.maxX < doc.getPage(0).getMediaBox().getWidth() - 20, "max x " + stripper.maxX);
        }
    }

    @Test
    void fiveHundredNotesPaginateWithPageNumbersAndKeepEveryNote() throws Exception {
        List<ExportData.Note> notes = new ArrayList<>();
        for (int i = 1; i <= 600; i++) {
            notes.add(new ExportData.Note(i, "Zzz-Test note numéro " + i + " : " + "texte clinique répété ".repeat(12),
                    Instant.parse("2026-10-12T15:00:00Z").plusSeconds(i)));
        }
        byte[] pdf = PdfExportRenderer.render(withNotes(ExportFixtures.full(false, false), notes, Language.FR));
        int n = pages(pdf);
        assertTrue(n > 20, "pages " + n);
        String t = text(pdf);
        assertTrue(t.contains("note numéro 1 :") && t.contains("note numéro 300 :") && t.contains("note numéro 600 :"));
        assertTrue(t.contains("Page " + n + " / " + n) || t.contains("Page " + n + "/" + n), "last page number");
        assertTrue(pdf.length < 20_000_000);
    }
}
