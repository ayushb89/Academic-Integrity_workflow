package edu.srmist.academicintegrity;

import edu.srmist.academicintegrity.mail.MailSender;
import edu.srmist.academicintegrity.pool.ComparisonPool;
import edu.srmist.academicintegrity.semantic.EmbeddingClient;
import edu.srmist.academicintegrity.store.DocumentStore;
import edu.srmist.academicintegrity.style.StyleProfile;
import edu.srmist.academicintegrity.worker.ScanEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class NewFeaturesTest {
    @TempDir Path tmp;

    @Test
    void parsesEmbeddingServiceResponse() {
        List<float[]> v = EmbeddingClient.parseVectors("{\"model\":\"m\",\"dim\":3,\"vectors\":[[0.1,0.2,0.3],[-1.0,0,1e-3]]}");
        assertEquals(2, v.size());
        assertEquals(0.2f, v.get(0)[1], 1e-6);
        assertEquals(1e-3f, v.get(1)[2], 1e-9);
    }

    @Test
    void unreachableEmbeddingServiceFallsBackQuietly() {
        EmbeddingClient c = new EmbeddingClient("http://127.0.0.1:1");
        assertNull(c.embed(List.of("a sentence")));
        assertFalse(c.available(), "backs off after a failure");
    }

    @Test
    void meaningMatchFlagsARewordedSentenceThatSharesNoWords() throws Exception {
        Path lib = Files.createDirectories(tmp.resolve("lib"));
        Files.writeString(lib.resolve("src.txt"), "Photosynthesis is the process by which green plants turn sunlight water and carbon dioxide into glucose and oxygen. Chlorophyll inside the leaves absorbs mostly red and blue light during the day.");
        String essay = "Our canteen survey ran for two weeks and we spoke with many students about lunch. "
                + "Our biology notebook describes this idea using completely different wording from any textbook we have read. "
                + "The queue was shorter after we printed menu cards for everybody waiting in line.";
        // fake service: the reworded sentence gets the same vector as the source sentence, everything else is unrelated
        EmbeddingClient fake = new EmbeddingClient("http://fake") {
            @Override public boolean available() { return true; }
            @Override public List<float[]> embed(List<String> texts) {
                List<float[]> out = new ArrayList<>();
                for (String t : texts) {
                    String l = t.toLowerCase();
                    if (l.contains("photosynthesis") || l.contains("biology notebook")) out.add(new float[]{1, 0, 0});
                    else if (l.contains("chlorophyll")) out.add(new float[]{0, 1, 0});
                    else out.add(new float[]{0, 0, 1});
                }
                return out;
            }
        };
        ScanEngine engine = new ScanEngine(new ComparisonPool(new DocumentStore(tmp.resolve("d").toString()), lib.toString()), 5, 0.35, fake, 0.65);
        Map<String, Object> m = engine.measureWithSpans(essay, "S1", null);
        assertEquals(0, m.get("paraphraseSentences") instanceof Integer i ? i - (int) m.get("semanticSentences") : -1, "TF-IDF alone does not catch it");
        assertEquals(1, m.get("semanticSentences"), "measurements: " + m);
        assertEquals("ON", m.get("semanticCheck"));
        @SuppressWarnings("unchecked") List<Map<String, Object>> spans = (List<Map<String, Object>>) m.get("spans");
        assertTrue(spans.stream().anyMatch(s -> "meaning".equals(s.get("method")) && "src.txt".equals(s.get("source"))));
        assertEquals(0, m.get("matchedTokens"), "no shared 5-word window");
    }

    @Test
    void styleShiftIsLowForTheSameWriterAndHighForADifferentOne() {
        String a1 = "I went to the lab on Monday and I measured the noise. It was loud. Then I wrote it down and I went home. "
                + "On Tuesday it was quieter, so I stayed longer and I read my notes. My friend helped me with the app. "
                + "We put a sign on the wall. People were quiet after that, mostly. I think the sign worked well for us.";
        String a2 = "I looked at the bus on Friday and I counted people. It was full. Then I told my friend and we waited. "
                + "On Monday it was better, so I sat down and I read a book. The driver was nice to us all. "
                + "We asked for a new bus. They said maybe next term. I hope they do it soon because it helps.";
        String other = "Contemporary institutional frameworks necessitate comprehensive methodological considerations regarding infrastructural optimisation, "
                + "particularly concerning transportation accessibility, environmental sustainability, socioeconomic inclusivity and administrative accountability; "
                + "consequently, stakeholders increasingly advocate evidence-based interventions, longitudinal evaluations and participatory governance mechanisms, "
                + "notwithstanding persistent budgetary constraints, organisational inertia and heterogeneous expectations among constituencies.";
        Map<String, Object> same = StyleProfile.compare(a2 + " " + a2, List.of(a1 + " " + a1));
        Map<String, Object> diff = StyleProfile.compare(other + " " + other, List.of(a1 + " " + a1));
        assertTrue((int) same.get("styleShift") < 35, "same writer: " + same);
        assertTrue((int) diff.get("styleShift") >= 35, "different writer: " + diff);
        assertNull(StyleProfile.compare(a1, List.of()).get("styleShift"), "no history, no score");
    }

    @Test
    void sendsMailOverSmtp() throws Exception {
        AtomicReference<String> got = new AtomicReference<>("");
        try (ServerSocket server = new ServerSocket(0)) {
            Thread t = new Thread(() -> {
                try (Socket s = server.accept()) {
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                    Writer out = new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8);
                    out.write("220 test\r\n"); out.flush();
                    StringBuilder all = new StringBuilder();
                    String line;
                    boolean data = false;
                    while ((line = in.readLine()) != null) {
                        all.append(line).append('\n');
                        if (data) { if (line.equals(".")) { data = false; out.write("250 queued\r\n"); out.flush(); } continue; }
                        if (line.startsWith("DATA")) { data = true; out.write("354 go\r\n"); }
                        else if (line.startsWith("QUIT")) { out.write("221 bye\r\n"); out.flush(); break; }
                        else out.write("250 ok\r\n");
                        out.flush();
                    }
                    got.set(all.toString());
                } catch (IOException ignored) { }
            });
            t.start();
            MailSender m = new MailSender("127.0.0.1", server.getLocalPort(), "desk@test");
            assertTrue(m.send("asha@student.test", "Result", "Final outcome: CLEARED"));
            t.join(3000);
        }
        assertTrue(got.get().contains("RCPT TO:<asha@student.test>"));
        assertTrue(got.get().contains("Final outcome: CLEARED"));
        assertFalse(new MailSender("", 25, "x").send("a@b.c", "s", "b"), "disabled when no host");
    }
}
