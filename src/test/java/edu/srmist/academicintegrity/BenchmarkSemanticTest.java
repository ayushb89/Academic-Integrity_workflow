package edu.srmist.academicintegrity;

import edu.srmist.academicintegrity.pool.ComparisonPool;
import edu.srmist.academicintegrity.semantic.EmbeddingClient;
import edu.srmist.academicintegrity.store.DocumentStore;
import edu.srmist.academicintegrity.worker.ScanEngine;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Same benchmark as {@link BenchmarkTest}, but with meaning-based matching switched on. Runs only when the embedding
 * service is reachable (EMBEDDING_URL, e.g. http://localhost:8001 after "docker compose up -d embedder"); skipped otherwise,
 * so the normal build and CI do not need it.
 */
class BenchmarkSemanticTest {
    @TempDir Path tmp;

    @ParameterizedTest
    @ValueSource(strings = {"tuning", "heldout"})
    void semanticMatchingKeepsZeroFalseAlarms(String set) throws Exception {
        String url = System.getenv().getOrDefault("EMBEDDING_URL", "");
        EmbeddingClient client = new EmbeddingClient(url);
        assumeTrue(!url.isBlank() && client.embed(List.of("probe sentence for the service")) != null, "embedding service not running");

        Path base = Paths.get("src/test/resources/benchmark", set);
        Map<String, String> src = BenchmarkTest.read(base.resolve("sources")), heavy = BenchmarkTest.read(base.resolve("heavy")), own = BenchmarkTest.read(base.resolve("innocent"));
        Path lib = Files.createDirectories(tmp.resolve("lib"));
        for (var e : src.entrySet()) Files.writeString(lib.resolve(e.getKey() + ".txt"), e.getValue());
        ComparisonPool pool = new ComparisonPool(new DocumentStore(tmp.resolve("d").toString()), lib.toString());
        ScanEngine words = new ScanEngine(pool, 5, 0.35);
        ScanEngine both = new ScanEngine(pool, 5, 0.35, client, 0.72);

        int heavyWords = 0, heavyBoth = 0, alarmsBoth = 0, n = 0;
        List<String> report = new ArrayList<>();
        for (String key : src.keySet()) {
            String essay = own.get(key), s = src.get(key);
            String[] ss = BenchmarkTest.sentences(s);
            n++;
            if (BenchmarkTest.flagged(words, heavy.get(key))) heavyWords++;
            if (BenchmarkTest.flagged(both, heavy.get(key))) heavyBoth++; else report.add("missed heavy " + key);
            for (String neg : List.of(essay,
                    essay.replaceFirst("\\. ", ". As one source puts it, \"" + ss[1].replaceAll("\\.$", "") + "\" (Sharma, 2021). "),
                    essay + "\n\nReferences\n" + s)) {
                if (BenchmarkTest.flagged(both, neg)) { alarmsBoth++; report.add("false alarm " + key); }
            }
        }
        System.out.printf("[benchmark-semantic %s] heavy paraphrases caught: words+TF-IDF %d/%d, with embeddings %d/%d; false alarms %d/%d %s%n",
                set, heavyWords, n, heavyBoth, n, alarmsBoth, n * 3, report);
        assertEquals(0, alarmsBoth, "false alarms with embeddings: " + report);
        assertTrue(heavyBoth >= heavyWords, "embeddings must not lose detections");
    }
}
