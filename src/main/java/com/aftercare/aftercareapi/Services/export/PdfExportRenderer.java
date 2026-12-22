package com.aftercare.aftercareapi.Services.export;

import com.aftercare.aftercareapi.Enums.Language;
import com.aftercare.aftercareapi.Enums.MessageSender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.fontbox.ttf.CmapLookup;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * PRIV-A-11: the readable PDF of a patient's file (same content as the FHIR Bundle, in sections, in the patient's language).
 * <ul>
 *   <li>Font: LiberationSans-Regular.ttf shipped INSIDE the PDFBox jar (Apache-2.0 jar, SIL OFL-1.1 font), embedded as a subset,
 *       so names and text outside WinAnsi (œ, Ł, ő ...) survive. A character the font has no glyph for is shown as {@code □}
 *       (U+25A1, or {@code ?} if the font lacked even that) and the PDF then says once that some characters could not be shown
 *       and are in the structured export. Nothing is dropped silently.</li>
 *   <li>Patient text is only ever passed to {@code showText} as a string, never interpreted as markup or PDF syntax; control
 *       characters become spaces; long words are broken so no line leaves the page; pages are added as needed (600 notes is fine).</li>
 *   <li>Every page: clinic name and date on top, « Document confidentiel » and « Page i / n » at the bottom. Document bytes are
 *       NEVER embedded: documents are listed by title, date, type and size.</li>
 * </ul>
 */
public final class PdfExportRenderer {

    private static final String FONT_RESOURCE = "org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";
    private static final ZoneId ZONE = ZoneId.of("America/Toronto");
        private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZONE);
    private static final ObjectMapper OM = new ObjectMapper();

    private static final float MARGIN = 54f;
    private static final float TOP = 60f;
    private static final float BOTTOM = 54f;
    private static final float BODY = 10f;
    private static final float LEADING = 1.35f;

    private static volatile byte[] fontBytes;

    private PdfExportRenderer() {
    }

    public static byte[] render(ExportData d) {
        try {
            return new Layout(d).build();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] fontBytes() throws IOException {
        byte[] b = fontBytes;
        if (b == null) {
            try (InputStream in = PDDocument.class.getClassLoader().getResourceAsStream(FONT_RESOURCE)) {
                if (in == null) {
                    throw new IOException("The PDF font is missing from the PDFBox jar: " + FONT_RESOURCE);
                }
                b = in.readAllBytes();
            }
            fontBytes = b;
        }
        return b;
    }

    private static String l(boolean fr, String frText, String enText) {
        return fr ? frText : enText;
    }

    private static final class Layout {
        final ExportData d;
        final boolean fr;
        final PDDocument doc = new PDDocument();
        PDType0Font font;
        CmapLookup cmap;
        int placeholder;
        boolean missing;
        PDPage page;
        PDPageContentStream cs;
        float y;
        final PDRectangle size = PDRectangle.LETTER;
        final List<PDPage> pages = new ArrayList<>();

        Layout(ExportData d) {
            this.d = d;
            this.fr = d.language() != Language.EN;
        }

        byte[] build() throws IOException {
            try (doc; TrueTypeFont ttf = new TTFParser().parse(new RandomAccessReadBuffer(fontBytes()))) {
                font = PDType0Font.load(doc, ttf, true);
                cmap = ttf.getUnicodeCmapLookup();
                placeholder = cmap.getGlyphId(0x25A1) > 0 ? 0x25A1 : '?';
                // all text is sanitised while the blocks are built, so whether a glyph was missing is known before the first page is drawn
                List<Block> blocks = blocks();
                if (missing) {
                    blocks.add(1, new Block(Kind.NOTE, san(l(fr,
                            "Certains caractères n'ont pas pu être affichés (□)\u00a0; ils figurent dans l'export structuré.",
                            "Some characters could not be shown (□); they are in the structured export."))));
                }
                newPage();
                for (Block b : blocks) {
                    draw(b);
                }
                cs.close();
                footers();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                doc.save(out);
                return out.toByteArray();
            }
        }

        /** Keeps only code points the font can draw; spaces for control and space-like characters; □ for the rest (and flags it). */
        String san(String s) {
            if (s == null) {
                return "";
            }
            StringBuilder b = new StringBuilder(s.length());
            s.codePoints().forEach(cp -> {
                if (cp == '\n' || cp == '\r') {
                    b.append('\n');
                } else if (cp == '\t' || Character.isISOControl(cp) || Character.isSpaceChar(cp) && cmap.getGlyphId(cp) <= 0) {
                    b.append(' ');
                } else if (cmap.getGlyphId(cp) > 0) {
                    b.appendCodePoint(cp);
                } else {
                    missing = true;
                    b.appendCodePoint(placeholder);
                }
            });
            return b.toString().replace("\n\n", "\n \n").replace("\n\n", "\n \n");
        }

        enum Kind { TITLE, HEADING, LINE, TEXT, NOTE }

        record Block(Kind kind, String text) {
        }

        List<Block> blocks() {
            List<Block> out = new ArrayList<>();
            ExportData.Pt p = d.patient();
            out.add(new Block(Kind.TITLE, san(l(fr, "Dossier du patient", "Patient file") + " — " + p.firstName() + " " + p.lastName())));
            out.add(new Block(Kind.LINE, san(l(fr, "Généré le ", "Generated on ") + ExportDates.dateTime(d.generatedAt(), fr))));

            out.add(h(l(fr, "Identité", "Identity")));
            line(out, l(fr, "Nom", "Name"), p.firstName() + " " + p.lastName());
            line(out, l(fr, "Date de naissance", "Date of birth"), p.dateOfBirth() == null ? null : ExportDates.date(p.dateOfBirth(), fr));
            line(out, l(fr, "Genre", "Gender"), ExportLabels.gender(p.gender(), fr));
            line(out, l(fr, "Courriel", "E-mail"), p.email());
            line(out, l(fr, "Téléphone", "Phone"), p.phone());
            String addr = String.join(", ", java.util.stream.Stream.of(p.city(), p.state(), p.zip()).filter(x -> x != null && !x.isBlank()).toList());
            line(out, l(fr, "Adresse", "Address"), addr.isEmpty() ? null : addr);
            line(out, l(fr, "Langue", "Language"), p.preferredLanguage() == null ? null : ExportLabels.label(p.preferredLanguage(), fr));
            line(out, l(fr, "Numéro d'assurance maladie", "Health insurance number"), p.healthNumber());

            out.add(h(l(fr, "Personnes à contacter en cas d'urgence", "Emergency contacts")));
            list(out, d.contacts().stream().map(c -> c.name() + " (" + c.relationship() + ") — " + c.phone()).toList());

            out.add(h("Allergies"));
            list(out, d.allergies().stream().map(a -> a.substance() + " — " + ExportLabels.label(a.severity(), fr)
                    + (a.reaction() == null ? "" : " — " + a.reaction())).toList());

            out.add(h(l(fr, "Médicaments", "Medications")));
            list(out, d.medications().stream().map(m -> m.name() + join(" — ", m.dose(), m.frequency())
                    + (m.startDate() == null ? "" : " — " + l(fr, "depuis le ", "since ") + ExportDates.date(m.startDate(), fr))).toList());

            out.add(h(l(fr, "Interventions", "Procedures")));
            list(out, d.procedures().stream().map(x -> ExportDates.date(x.performedOn(), fr) + " — " + x.name()
                    + (x.surgeonName() == null ? "" : " — " + x.surgeonName())).toList());

            out.add(h(l(fr, "Diagnostics", "Diagnoses")));
            list(out, d.diagnoses().stream().map(x -> x.description() + (x.icd10Code() == null ? "" : " (" + x.icd10Code() + ")")
                    + (x.diagnosedOn() == null ? "" : " — " + ExportDates.date(x.diagnosedOn(), fr))).toList());

            out.add(h(l(fr, "Équipe de soins", "Care team")));
            list(out, d.careTeam().stream().map(m -> m.name() + " — " + ExportLabels.label(m.role(), fr)).toList());

            out.add(h(l(fr, "Suivis", "Follow-ups")));
            list(out, d.followUps().stream().map(f -> ExportLabels.label(f.specialty(), fr) + " — "
                    + l(fr, "du ", "from ") + ExportDates.date(f.dischargeDate(), fr) + l(fr, " au ", " to ") + ExportDates.date(f.endDate(), fr)
                    + " — " + ExportLabels.label(f.status(), fr)).toList());

            out.add(h(l(fr, "Réponses aux questionnaires", "Questionnaire answers")));
            if (d.responses().isEmpty()) {
                out.add(new Block(Kind.TEXT, san(none())));
            }
            for (ExportData.Response r : d.responses()) {
                QuestionnaireText q = QuestionnaireText.of(r.definitionJson());
                String title = q.title(fr);
                String what = title != null ? title : r.kind() == ExportData.Response.Kind.CHECK_IN
                        ? l(fr, "Suivi quotidien", "Daily check-in") : l(fr, "Avant le rendez-vous", "Before the appointment");
                out.add(new Block(Kind.LINE, san(ExportDates.dateTime(r.submittedAt(), fr) + " — " + what)));
                for (String a : answers(r.responseJson(), q)) {
                    out.add(new Block(Kind.TEXT, san(a)));
                }
            }

            out.add(h(l(fr, "Alertes", "Alerts")));
            list(out, d.alerts().stream().map(a -> ExportDates.dateTime(a.createdAt(), fr) + " — " + ExportLabels.label(a.severity(), fr)
                    + " — " + ExportLabels.label(a.status(), fr) + " — " + (fr ? a.messageFr() : a.messageEn())).toList());

            out.add(h(l(fr, "Rendez-vous", "Appointments")));
            list(out, d.appointments().stream().map(a -> ExportDates.dateTime(a.scheduledAt(), fr) + " — " + ExportLabels.label(a.type(), fr)
                    + " — " + ExportLabels.label(a.status(), fr) + join(" — ", a.location(), a.clinician())).toList());

            out.add(h(l(fr, "Notes cliniques", "Clinical notes")));
            if (d.notes().isEmpty()) {
                out.add(new Block(Kind.TEXT, san(none())));
            }
            for (ExportData.Note n : d.notes()) {
                out.add(new Block(Kind.LINE, san(ExportDates.dateTime(n.notedAt(), fr))));
                out.add(new Block(Kind.TEXT, san(n.body())));
            }

            out.add(h("Documents"));
            list(out, d.documents().stream().map(x -> x.title() + " — " + ExportLabels.label(x.category(), fr) + " — "
                    + ExportLabels.fileType(x.contentType(), fr) + " — " + ExportDates.date(java.time.LocalDate.ofInstant(x.uploadedAt(),
                    java.time.ZoneId.of("America/Toronto")), fr) + " — " + ExportLabels.size(x.sizeBytes(), fr)).toList());
            out.add(new Block(Kind.NOTE, san(l(fr, "Le contenu des documents n'est pas inclus dans ce PDF.",
                    "The content of the documents is not included in this PDF."))));

            out.add(h("Messages"));
            if (d.messages().isEmpty()) {
                out.add(new Block(Kind.TEXT, san(none())));
            }
            for (ExportData.Message m : d.messages()) {
                out.add(new Block(Kind.LINE, san(ExportDates.dateTime(m.sentAt(), fr) + " — " + ExportLabels.label(m.sender(), fr))));
                out.add(new Block(Kind.TEXT, san(m.body())));
            }
            return out;
        }

        private Block h(String text) {
            return new Block(Kind.HEADING, san(text));
        }

        private String none() {
            return l(fr, "Rien de consigné au dossier", "Nothing recorded in the file"); // never "none": an empty list is not a clinical negative
        }

        private void line(List<Block> out, String label, String value) {
            if (value != null && !value.isBlank()) {
                out.add(new Block(Kind.TEXT, san(ExportLabels.colon(label, fr) + value)));
            }
        }

        private void list(List<Block> out, List<String> items) {
            if (items.isEmpty()) {
                out.add(new Block(Kind.TEXT, san(none())));
            }
            for (String s : items) {
                out.add(new Block(Kind.TEXT, san("• " + s)));
            }
        }

        private static String join(String sep, String... parts) {
            StringBuilder b = new StringBuilder();
            for (String p : parts) {
                if (p != null && !p.isBlank()) {
                    b.append(sep).append(p);
                }
            }
            return b.toString();
        }

        private static String size(long bytes) {
            return bytes < 1024 ? bytes + " B" : bytes < 1024 * 1024 ? (bytes / 1024) + " kB" : (bytes / (1024 * 1024)) + " MB";
        }

        /** One « question : answer » line per answer of a stored QuestionnaireResponse (nested items included). */
        private List<String> answers(String json, QuestionnaireText q) {
            List<String> out = new ArrayList<>();
            try {
                collectAnswers(OM.readTree(json).path("item"), q, out);
            } catch (IOException ignored) {
                // the structured export carries the raw response
            }
            return out;
        }

        private void collectAnswers(JsonNode items, QuestionnaireText q, List<String> out) {
            for (JsonNode item : items) {
                String id = item.path("linkId").asText();
                String question = q.text(id, fr);
                for (JsonNode a : item.path("answer")) {
                    out.add((question != null ? question : id) + " \u2192 " + value(id, a, q)); // an arrow: question texts end with « ? »
                }
                collectAnswers(item.path("item"), q, out);
            }
        }

        private String value(String id, JsonNode a, QuestionnaireText q) {
            String unit = q.unit(id);
            String u = unit == null ? "" : "\u00a0" + unit;
            if (a.has("valueBoolean")) {
                return ExportLabels.yesNo(a.get("valueBoolean").asBoolean(), fr);
            }
            if (a.has("valueInteger")) {
                return a.get("valueInteger").asText() + u;
            }
            if (a.has("valueDecimal")) {
                String n = a.get("valueDecimal").decimalValue().toPlainString();
                return (fr ? n.replace('.', ',') : n) + u;
            }
            if (a.has("valueString")) {
                return a.get("valueString").asText();
            }
            if (a.has("valueCoding")) {
                JsonNode vc = a.get("valueCoding");
                String code = vc.path("code").asText("");
                String label = q.option(id, code, fr);
                return label != null ? label : vc.path("display").asText(code);
            }
            return a.fieldNames().hasNext() ? a.get(a.fieldNames().next()).asText() : "";
        }

        void newPage() throws IOException {
            if (cs != null) {
                cs.close();
            }
            page = new PDPage(size);
            doc.addPage(page);
            pages.add(page);
            cs = new PDPageContentStream(doc, page);
            y = size.getHeight() - TOP;
            String clinic = san(d.clinicName() == null ? "" : d.clinicName());
            String date = san(ExportDates.date(java.time.LocalDate.ofInstant(d.generatedAt(), ZONE), fr));
            text(cs, clinic, 8f, MARGIN, size.getHeight() - 30f);
            text(cs, date, 8f, size.getWidth() - MARGIN - width(date, 8f), size.getHeight() - 30f);
        }

        /** Appends « Document confidentiel » and « Page i / n » to every page, once the page count is known. */
        void footers() throws IOException {
            int n = pages.size();
            for (int i = 0; i < n; i++) {
                try (PDPageContentStream f = new PDPageContentStream(doc, pages.get(i), PDPageContentStream.AppendMode.APPEND, true, true)) {
                    String left = san(l(fr, "Document confidentiel", "Confidential document"));
                    String right = "Page " + (i + 1) + " / " + n;
                    text(f, left, 8f, MARGIN, 30f);
                    text(f, right, 8f, size.getWidth() - MARGIN - width(right, 8f), 30f);
                }
            }
        }

        float width(String s, float fontSize) throws IOException {
            return font.getStringWidth(s) / 1000f * fontSize;
        }

        void text(PDPageContentStream c, String s, float fontSize, float x, float yy) throws IOException {
            if (s.isEmpty()) {
                return;
            }
            c.beginText();
            c.setFont(font, fontSize);
            c.newLineAtOffset(x, yy);
            c.showText(s);
            c.endText();
        }

        void draw(Block b) throws IOException {
            switch (b.kind()) {
                case TITLE -> paragraph(b.text(), 17f, 0f, 6f);
                case HEADING -> {
                    y -= 8f;
                    ensure(75f); // a heading never ends a page alone
                    paragraph(b.text(), 12.5f, 0f, 2f);
                    cs.setLineWidth(0.5f);
                    cs.moveTo(MARGIN, y - 2f);
                    cs.lineTo(size.getWidth() - MARGIN, y - 2f);
                    cs.stroke();
                    y -= 4f;
                }
                case LINE -> {
                    ensure(45f); // a dated line is kept with the text under it
                    paragraph(b.text(), BODY, 0f, 1f);
                }
                case NOTE -> paragraph(b.text(), 9f, 0f, 4f);
                case TEXT -> paragraph(b.text(), BODY, 8f, 3f);
            }
        }

        void ensure(float needed) throws IOException {
            if (y - needed < BOTTOM) {
                newPage();
            }
        }

        void paragraph(String text, float fontSize, float indent, float after) throws IOException {
            float max = size.getWidth() - 2 * MARGIN - indent;
            for (String para : text.split("\n", -1)) {
                for (String line : wrap(para, fontSize, max)) {
                    ensure(fontSize * LEADING);
                    y -= fontSize * LEADING;
                    text(cs, line, fontSize, MARGIN + indent, y);
                }
            }
            y -= after;
        }

        /** Greedy wrap on spaces; a word wider than a line is broken by code points. Every character is kept. */
        List<String> wrap(String para, float fontSize, float max) throws IOException {
            List<String> lines = new ArrayList<>();
            StringBuilder cur = new StringBuilder();
            for (String word : para.split(" ", -1)) {
                String candidate = cur.length() == 0 ? word : cur + " " + word;
                if (width(candidate, fontSize) <= max) {
                    cur = new StringBuilder(candidate);
                    continue;
                }
                if (cur.length() > 0) {
                    lines.add(cur.toString());
                    cur = new StringBuilder();
                }
                if (width(word, fontSize) <= max) {
                    cur.append(word);
                    continue;
                }
                for (int cp : word.codePoints().toArray()) {
                    String next = cur + new String(Character.toChars(cp));
                    if (cur.length() > 0 && width(next, fontSize) > max) {
                        lines.add(cur.toString());
                        cur = new StringBuilder();
                    }
                    cur.appendCodePoint(cp);
                }
            }
            lines.add(cur.toString());
            return lines;
        }
    }
}
