package edu.srmist.academicintegrity.pool;

import edu.srmist.academicintegrity.store.DocumentStore;
import edu.srmist.academicintegrity.store.StoredDocument;
import edu.srmist.academicintegrity.text.DocumentRejectedException;
import edu.srmist.academicintegrity.text.AnalyzedText;
import edu.srmist.academicintegrity.text.Terms;
import edu.srmist.academicintegrity.text.TextExtractor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The set of documents a new submission is compared against:
 *   LIBRARY  every .txt/.docx/.pdf file in the reference-library folder (articles, textbooks, past work you add)
 *   PEER     every earlier submission by a DIFFERENT student (this is how copying between students is caught)
 * Nothing here is hardcoded: add or remove files and the next scan uses them.
 */
@Component
public class ComparisonPool {

    private static final Logger LOG = Logger.getLogger(ComparisonPool.class.getName());

    /** One comparison document, with its words and (cached) word windows. */
    public static final class Source {
        public final String name;
        public final String kind; // LIBRARY or PEER
        private final List<String> tokens;
        private final List<List<String>> sentenceTerms = new ArrayList<>();
        private final List<String> sentenceText = new ArrayList<>();
        private final Map<Integer, Set<String>> windowCache = new HashMap<>();

        Source(String name, String kind, String text) {
            this.name = name;
            this.kind = kind;
            AnalyzedText a = AnalyzedText.of(text);
            this.tokens = a.words;
            for (int[] s : a.sentences()) {
                sentenceTerms.add(Terms.content(a.words, s[0], s[1]));
                sentenceText.add(a.excerpt(s[0], s[1]));
            }
        }

        /** Content words of each sentence (for paraphrase comparison). */
        public List<List<String>> sentenceTerms() {
            return sentenceTerms;
        }

        public String sentenceText(int i) {
            return sentenceText.get(i);
        }

        public int wordCount() {
            return tokens.size();
        }

        /** All overlapping windows of k consecutive words, each as one space-joined string. */
        public synchronized Set<String> windows(int k) {
            return windowCache.computeIfAbsent(k, kk -> {
                Set<String> set = new HashSet<>();
                for (int i = 0; i + kk <= tokens.size(); i++) {
                    set.add(String.join(" ", tokens.subList(i, i + kk)));
                }
                return set;
            });
        }
    }

    private final DocumentStore store;
    private final Path libraryDir;
    private final Map<String, Source> libraryCache = new HashMap<>();
    private final Map<String, String> libraryStamp = new HashMap<>();
    private final Map<String, Source> peerCache = new HashMap<>();

    public ComparisonPool(DocumentStore store,
                          @Value("${integrity.library-dir:./reference-library}") String libraryDir) {
        this.store = store;
        this.libraryDir = Paths.get(libraryDir).toAbsolutePath().normalize();
        LOG.info("[pool] reference library folder: " + this.libraryDir
                + (Files.isDirectory(this.libraryDir) ? "" : "  (folder does not exist yet!)"));
    }

    public Path libraryDirectory() {
        return libraryDir;
    }

    /** Documents to compare against for this student (the student's own earlier work is excluded). */
    public synchronized List<Source> sourcesFor(String studentId, String excludeDocumentId) {
        List<Source> result = new ArrayList<>(library());
        for (StoredDocument d : store.all()) {
            if (d.getId().equals(excludeDocumentId)) continue;
            if (d.getStudentId() != null && d.getStudentId().equals(studentId)) continue;
            Source s = peerCache.computeIfAbsent(d.getId(), id -> new Source(
                    "Peer submission " + d.getId() + " (" + d.getStudentId() + ", " + d.getFileName() + ")",
                    "PEER", d.getText()));
            result.add(s);
        }
        return result;
    }

    private List<Source> library() {
        List<Source> found = new ArrayList<>();
        if (!Files.isDirectory(libraryDir)) return found;
        Map<String, Source> newCache = new HashMap<>();
        Map<String, String> newStamp = new HashMap<>();
        try (Stream<Path> walk = Files.walk(libraryDir, 3)) {
            List<Path> files = walk.filter(Files::isRegularFile).sorted().collect(Collectors.toList());
            for (Path f : files) {
                String n = f.getFileName().toString();
                String low = n.toLowerCase(Locale.ROOT);
                if (n.startsWith("~$") || n.startsWith(".")
                        || !(low.endsWith(".txt") || low.endsWith(".docx") || low.endsWith(".pdf"))) {
                    continue;
                }
                String key = f.toString();
                String stamp = Files.getLastModifiedTime(f).toMillis() + ":" + Files.size(f);
                Source s = stamp.equals(libraryStamp.get(key)) ? libraryCache.get(key) : null;
                if (s == null) {
                    try {
                        s = new Source(libraryDir.relativize(f).toString().replace('\\', '/'), "LIBRARY",
                                TextExtractor.extract(n, Files.readAllBytes(f)));
                    } catch (DocumentRejectedException | IOException e) {
                        LOG.warning("[pool] skipped library file " + n + ": " + e.getMessage());
                        continue;
                    }
                }
                newCache.put(key, s);
                newStamp.put(key, stamp);
                found.add(s);
            }
        } catch (IOException e) {
            LOG.warning("[pool] cannot read library folder: " + e.getMessage());
        }
        libraryCache.clear();
        libraryCache.putAll(newCache);
        libraryStamp.clear();
        libraryStamp.putAll(newStamp);
        return found;
    }
}
