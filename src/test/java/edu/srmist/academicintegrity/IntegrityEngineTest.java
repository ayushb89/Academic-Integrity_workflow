package edu.srmist.academicintegrity;

import edu.srmist.academicintegrity.pool.ComparisonPool;
import edu.srmist.academicintegrity.store.DocumentStore;
import edu.srmist.academicintegrity.store.StoredDocument;
import edu.srmist.academicintegrity.text.DocumentRejectedException;
import edu.srmist.academicintegrity.text.TextExtractor;
import edu.srmist.academicintegrity.worker.ScanEngine;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/** Plain unit tests (no Spring context, no Camunda cluster): real PDFBox, real files on disk. */
class IntegrityEngineTest {

    static final String CLIMATE = "Climate change refers to long-term shifts in temperatures and weather patterns. Such shifts can be natural, due to changes in the sun's activity or large volcanic eruptions. Since the 1800s, human activities have been the main driver of climate change, primarily due to the burning of fossil fuels like coal, oil and gas. Burning fossil fuels generates greenhouse gas emissions that act like a blanket wrapped around the earth, trapping the sun's heat and raising temperatures.";
    static final String OWN = "My project explores how a campus canteen can reduce food waste by predicting daily demand. I interviewed twelve students and the canteen manager, then built a small spreadsheet model to compare orders with leftovers across two weeks.";

    @TempDir Path tmp;
    DocumentStore store;
    ScanEngine engine;

    @BeforeEach
    void setUp() throws Exception {
        Path lib = Files.createDirectories(tmp.resolve("lib"));
        Files.writeString(lib.resolve("climate.txt"), CLIMATE);
        store = new DocumentStore(tmp.resolve("data").toString());
        engine = new ScanEngine(new ComparisonPool(store, lib.toString()), 5, 0.4);
    }

    static long pct(Map<String, Object> m, String key) {
        int el = (int) m.get("eligibleTokens");
        return el == 0 ? 0 : Math.round(100.0 * (int) m.get(key) / el);
    }

    @Test
    void realPdfIsExtractedWithPdfBox() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                cs.setLeading(14);
                cs.newLineAtOffset(50, 700);
                for (String line : new String[]{"My project explores how a campus canteen can reduce food waste",
                        "by predicting daily demand. I interviewed twelve students and the canteen",
                        "manager, then built a small spreadsheet model to compare orders."}) {
                    cs.showText(line);
                    cs.newLine();
                }
                cs.endText();
            }
            doc.save(out);
        }
        String text = TextExtractor.extract("essay.pdf", out.toByteArray());
        assertTrue(text.contains("campus canteen"), text);
        assertTrue(text.contains("spreadsheet model"), text);
    }

    @Test
    void docxParagraphsAreExtracted() throws Exception {
        String xml = "<?xml version=\"1.0\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"
                + "<w:p><w:r><w:t>" + OWN.substring(0, 90) + "</w:t></w:r></w:p><w:p><w:r><w:t>" + OWN.substring(90) + "</w:t></w:r></w:p></w:body></w:document>";
        ByteArrayOutputStream zip = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(zip)) {
            z.putNextEntry(new ZipEntry("word/document.xml"));
            z.write(xml.getBytes(StandardCharsets.UTF_8));
        }
        String text = TextExtractor.extract("essay.docx", zip.toByteArray());
        assertTrue(text.contains("twelve students"));
        assertTrue(text.contains("\n"), "paragraphs end with a line break");
    }

    @Test
    void badUploadsAreRejected() {
        assertThrows(DocumentRejectedException.class, () -> TextExtractor.extract("x.exe", "MZ".getBytes()));
        assertThrows(DocumentRejectedException.class, () -> TextExtractor.extract("x.pdf", "MZ not a pdf at all".getBytes()));
        assertThrows(DocumentRejectedException.class, () -> TextExtractor.extract("x.txt", "too short".getBytes()));
        assertThrows(DocumentRejectedException.class, () -> TextExtractor.extract("x.pdf", "%PDF-1.4 broken".getBytes()));
    }

    @Test
    void exactCopyScoresFullSimilarityWithCitationIssue() {
        Map<String, Object> m = engine.measure(CLIMATE, "S1", null);
        assertEquals(100, pct(m, "matchedTokens"));
        assertTrue((int) m.get("citationIssueCount") >= 1);
        assertEquals("climate.txt", m.get("bestMatchSource"));
    }

    @Test
    void quotedAndCitedSentenceIsNotCounted() {
        String t = "In my essay on energy policy I discuss emissions. According to the United Nations, \"burning fossil fuels generates greenhouse gas emissions that act like a blanket wrapped around the earth\" (United Nations, 2023). I then argue that our city should invest in rooftop solar panels and better bus routes.";
        Map<String, Object> m = engine.measure(t, "S2", null);
        assertEquals(0, pct(m, "matchedTokens"));
        assertEquals(0, m.get("citationIssueCount"));
    }

    @Test
    void referenceListOverlapIsNotCounted() {
        String t = OWN + "\n\nReferences\n" + CLIMATE;
        assertEquals(0, pct(engine.measure(t, "S3", null), "matchedTokens"));
    }

    @Test
    void mediumRewriteIsCaughtAsParaphrase() {
        String t = "Climate change describes lasting shifts in temperature and weather. These shifts might be natural, owing to variation in the sun's activity or huge volcanic eruptions. From the 1800s onward, human activity became the main cause of climate change, chiefly through burning fossil fuels for example coal, oil and gas.";
        Map<String, Object> m = engine.measure(t, "S4", null);
        assertTrue(pct(m, "matchedTokens") < 25);
        assertTrue(pct(m, "paraphraseTokens") >= 30, "paraphrase " + pct(m, "paraphraseTokens"));
    }

    @Test
    void originalWorkScoresZero() {
        Map<String, Object> m = engine.measure(OWN, "S5", null);
        assertEquals(0, pct(m, "matchedTokens"));
        assertEquals(0, pct(m, "paraphraseTokens"));
        assertEquals(true, m.get("evidenceComplete"));
    }

    @Test
    void copyingBetweenStudentsIsCaughtButOwnWorkIsNot() {
        StoredDocument a = store.save("S-A", "A", "C", "a.txt", OWN, "x");
        Map<String, Object> b = engine.measure(OWN, "S-B", null);
        assertEquals("PEER", b.get("bestMatchKind"));
        assertEquals(100, pct(b, "matchedTokens"));
        assertEquals(0, pct(engine.measure(OWN, "S-A", null), "matchedTokens"));
        assertNotEquals("PEER", engine.measure(OWN, "S-B", a.getId()).get("bestMatchKind"), "never compared with itself");
    }

    @Test
    void emptyPoolMeansEvidenceIncomplete() {
        ScanEngine empty = new ScanEngine(new ComparisonPool(new DocumentStore(tmp.resolve("d2").toString()), tmp.resolve("none").toString()), 5, 0.4);
        Map<String, Object> m = empty.measure(OWN, "S", null);
        assertEquals(false, m.get("evidenceComplete"));
        assertNotNull(m.get("comparisonWarning"));
    }

    @Test
    void sanctionsCountAsPriorOffences() {
        StoredDocument d = store.save("S-X", "X", "C", "x.txt", OWN, "y");
        assertEquals(0, store.priorOffences("S-X", null));
        store.recordOutcome(d.getId(), "WARNING");
        assertEquals(1, store.priorOffences("S-X", null));
        store.recordOutcome(d.getId(), "OVERTURNED");
        assertEquals(0, store.priorOffences("S-X", null));
        assertEquals(List.of(), List.of());
    }
}
