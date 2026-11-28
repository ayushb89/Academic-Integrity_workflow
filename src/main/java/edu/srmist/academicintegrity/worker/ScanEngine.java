package edu.srmist.academicintegrity.worker;

import edu.srmist.academicintegrity.pool.ComparisonPool;
import edu.srmist.academicintegrity.semantic.EmbeddingClient;
import edu.srmist.academicintegrity.text.AnalyzedText;
import edu.srmist.academicintegrity.text.Terms;
import edu.srmist.academicintegrity.text.TextTools;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Measures a submitted document. It does NOT decide any score: DMN "calculate_scores" does that.
 *
 * How the plagiarism check works (explain this to faculty):
 *  1. PARSE   the text into words with their positions; mark quotations and the reference list
 *             as NOT eligible (allowed content under the policy in {@link AnalyzedText}).
 *  2. WINDOWS slide a window of k words (default 5) over the text.
 *  3. COMPARE every window with the windows of every comparison document
 *             (reference-library files + earlier submissions of OTHER students).
 *  4. COVER   every word inside a matching window is "covered".
 *             matchedTokens / eligibleTokens = share of the student's own (eligible) words that
 *             appear word-for-word elsewhere  -> similarityScore in the DMN.
 *  5. PARAPHRASE  sentences that were reworded escape step 3, so each remaining sentence is also
 *             compared with every source sentence by TF-IDF cosine similarity (shared rare words).
 *             Sentences above the threshold are counted -> paraphraseScore in the DMN.
 *  6. CITATIONS  every matched passage is checked for a citation such as (Sharma, 2021) or [3]
 *             next to it; matched passages without one are counted as citation issues.
 *  7. EVIDENCE   the result is only "complete" if there was something to compare against and
 *             enough eligible text; otherwise the DMN sends the case to a human.
 * Similarity is evidence for a reviewer, not proof of plagiarism.
 */
@Component
public class ScanEngine {

    private static final List<String> AI_PHRASES = List.of(
            "furthermore", "moreover", "in conclusion", "it is important to note",
            "plays a crucial role", "in today's", "delve", "tapestry", "landscape of",
            "leverage", "multifaceted", "in the realm of");

    private static final int MAX_PASSAGES = 5;
    private static final int MAX_PASSAGE_CHARS = 300;
    private static final int MAX_SOURCES_LISTED = 5;
    private static final int MIN_ELIGIBLE_TOKENS = 20;
    private static final int MIN_SENTENCE_TERMS = 6;

    private final ComparisonPool pool;
    private final int shingleSize;
    private final double paraphraseThreshold;
    private final EmbeddingClient embeddings;      // optional: meaning-based matching (step 5b)
    private final double semanticThreshold;

    /** Without semantic matching (used by the unit tests and the benchmark). */
    public ScanEngine(ComparisonPool pool, int shingleSize, double paraphraseThreshold) {
        this(pool, shingleSize, paraphraseThreshold, null, 1.0);
    }

    @Autowired
    public ScanEngine(ComparisonPool pool,
                      @Value("${integrity.shingle-size:5}") int shingleSize,
                      @Value("${integrity.paraphrase-threshold:0.35}") double paraphraseThreshold,
                      EmbeddingClient embeddings,
                      @Value("${integrity.semantic-threshold:0.72}") double semanticThreshold) {
        this.pool = pool;
        this.shingleSize = Math.max(2, shingleSize);
        this.paraphraseThreshold = paraphraseThreshold;
        this.embeddings = embeddings;
        this.semanticThreshold = semanticThreshold;
    }

    public Map<String, Object> measure(String text, String studentId, String excludeDocumentId) {
        return measureWith(text, pool.sourcesFor(studentId, excludeDocumentId));
    }

    /** Measurements plus "spans" (character ranges of copied/reworded text) for the portal's highlighted view. */
    public Map<String, Object> measureWithSpans(String text, String studentId, String excludeDocumentId) {
        Map<String, Object> m = measureWith(text, pool.sourcesFor(studentId, excludeDocumentId));
        m.put("spans", lastSpans.get());
        lastSpans.remove();
        return m;
    }

    private final ThreadLocal<List<Map<String, Object>>> lastSpans = new ThreadLocal<>();

    /** Same measurement against an explicit list of sources (used per source by the parallel multi-instance task). */
    public Map<String, Object> measureWith(String text, List<ComparisonPool.Source> sources) {
        String raw = text == null ? "" : text;
        AnalyzedText doc = AnalyzedText.of(raw);
        List<String> words = doc.words;
        int n = words.size();
        int k = shingleSize;

        int eligibleTokens = 0, quotedTokens = 0, bibliographyTokens = 0;
        for (int i = 0; i < n; i++) {
            if (doc.isEligible(i)) eligibleTokens++;
            else if (doc.isInBibliography(i)) bibliographyTokens++;
            else quotedTokens++;
        }

        // Steps 2-4: verbatim window matching
        List<Set<String>> sourceWindows = new ArrayList<>();
        for (ComparisonPool.Source s : sources) sourceWindows.add(s.windows(k));
        int[] perSource = new int[sources.size()];
        int totalWindows = Math.max(0, n - k + 1);
        int matchedWindows = 0;
        boolean[] covered = new boolean[n];
        int[] windowSource = new int[Math.max(0, totalWindows)];
        int[] peerOnly = new int[sources.size()];   // windows a PEER shares with this text that are NOT in any library file
        for (int i = 0; i < totalWindows; i++) {
            String window = String.join(" ", words.subList(i, i + k));
            windowSource[i] = -1;
            for (int s = 0; s < sources.size(); s++) {
                if (sourceWindows.get(s).contains(window)) {
                    perSource[s]++;
                    if (windowSource[i] < 0) windowSource[i] = s;
                }
            }
            boolean inLibrary = false;
            for (int s = 0; s < sources.size(); s++)
                if ("LIBRARY".equals(sources.get(s).kind) && sourceWindows.get(s).contains(window)) { inLibrary = true; break; }
            if (!inLibrary)
                for (int s = 0; s < sources.size(); s++)
                    if ("PEER".equals(sources.get(s).kind) && sourceWindows.get(s).contains(window)) peerOnly[s]++;
            if (windowSource[i] >= 0) {
                matchedWindows++;
                for (int j = i; j < i + k; j++) covered[j] = true;
            }
        }
        List<Map<String, Object>> spans = new ArrayList<>();
        int matchedTokens = 0;
        for (int i = 0; i < n; i++) if (covered[i] && doc.isEligible(i)) matchedTokens++;

        // matched passages (runs of covered words) + step 6 citation check
        List<int[]> runs = new ArrayList<>();
        for (int i = 0; i < n; ) {
            if (!covered[i]) { i++; continue; }
            int j = i;
            while (j < n && covered[j]) j++;
            runs.add(new int[]{i, j});
            i = j;
        }
        int citationIssueCount = 0;
        List<String> passageLabels = new ArrayList<>();
        List<int[]> sortedRuns = new ArrayList<>(runs);
        sortedRuns.sort((a, b) -> (b[1] - b[0]) - (a[1] - a[0]));
        for (int[] r : runs) {
            Map<Integer, Integer> votes = new HashMap<>();
            for (int i = r[0]; i < r[1] && i < totalWindows; i++) if (windowSource[i] >= 0) votes.merge(windowSource[i], 1, Integer::sum);
            int src = votes.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(-1);
            boolean eligibleRun = false;
            for (int j = r[0]; j < r[1]; j++) if (doc.isEligible(j)) { eligibleRun = true; break; }
            Map<String, Object> sp = new LinkedHashMap<>();
            sp.put("start", doc.startChar(r[0]));
            sp.put("end", doc.endChar(r[1] - 1));
            sp.put("kind", eligibleRun ? "COPIED" : "EXCLUDED");
            sp.put("cited", doc.hasCitationNear(r[0], r[1]));
            sp.put("source", src >= 0 ? sources.get(src).name : "");
            sp.put("words", r[1] - r[0]);
            spans.add(sp);
            boolean onlyBibliography = true;
            for (int j = r[0]; j < r[1]; j++) if (!doc.isInBibliography(j)) { onlyBibliography = false; break; }
            if (!onlyBibliography && !doc.hasCitationNear(r[0], r[1])) citationIssueCount++;
        }
        for (int idx = 0; idx < sortedRuns.size() && idx < MAX_PASSAGES; idx++) {
            int[] r = sortedRuns.get(idx);
            boolean allQuoted = true;
            for (int j = r[0]; j < r[1]; j++) if (doc.isEligible(j)) { allQuoted = false; break; }
            String ex = doc.excerpt(r[0], r[1]);
            if (ex.length() > MAX_PASSAGE_CHARS) ex = ex.substring(0, MAX_PASSAGE_CHARS) + " ...";
            passageLabels.add("chars " + doc.startChar(r[0]) + "-" + doc.endChar(r[1] - 1) + " ("
                    + (r[1] - r[0]) + " words" + (allQuoted ? ", quoted/reference list: not counted" : "")
                    + (doc.hasCitationNear(r[0], r[1]) ? ", cited" : ", NO citation") + "): " + ex);
        }

        // Step 5: paraphrase detection by TF-IDF cosine between sentences
        List<String> paraphraseMatches = new ArrayList<>();
        int paraphraseTokens = 0;
        int paraphraseSentences = 0;
        int[] paraphrasePerSource = new int[sources.size()];
        int semanticSentences = 0;
        String semanticCheck = embeddings == null || !embeddings.configured() ? "OFF" : "ON";
        if (!sources.isEmpty()) {
            List<int[]> srcSent = new ArrayList<>();          // [sourceIndex, sentenceIndex]
            List<List<String>> srcTerms = new ArrayList<>();
            for (int s = 0; s < sources.size(); s++) {
                List<List<String>> st = sources.get(s).sentenceTerms();
                for (int t = 0; t < st.size(); t++) {
                    if (st.get(t).size() >= MIN_SENTENCE_TERMS - 1) {
                        srcSent.add(new int[]{s, t});
                        srcTerms.add(st.get(t));
                    }
                }
            }
            List<int[]> candidates = new ArrayList<>();
            List<List<String>> candTerms = new ArrayList<>();
            for (int[] sent : doc.sentences()) {
                int len = sent[1] - sent[0], elig = 0, cov = 0;
                for (int j = sent[0]; j < sent[1]; j++) {
                    if (doc.isEligible(j)) { elig++; if (covered[j]) cov++; }
                }
                List<String> terms = Terms.content(words, sent[0], sent[1]);
                if (elig * 2 < len || cov * 2 >= elig || terms.size() < MIN_SENTENCE_TERMS) continue;
                candidates.add(sent);
                candTerms.add(terms);
            }
            if (!candidates.isEmpty() && !srcTerms.isEmpty()) {
                Map<String, Integer> df = new HashMap<>();
                for (List<String> t : srcTerms) for (String w : Set.copyOf(t)) df.merge(w, 1, Integer::sum);
                for (List<String> t : candTerms) for (String w : Set.copyOf(t)) df.merge(w, 1, Integer::sum);
                int docsN = srcTerms.size() + candTerms.size();
                Map<String, List<double[]>> index = new HashMap<>(); // term -> (sentenceId, weight)
                for (int id = 0; id < srcTerms.size(); id++) {
                    Map<String, Double> v = tfidf(srcTerms.get(id), df, docsN);
                    for (Map.Entry<String, Double> e : v.entrySet()) {
                        index.computeIfAbsent(e.getKey(), x -> new ArrayList<>()).add(new double[]{id, e.getValue()});
                    }
                }
                Set<Integer> flagged = new HashSet<>();
                for (int c = 0; c < candidates.size(); c++) {
                    Map<String, Double> q = tfidf(candTerms.get(c), df, docsN);
                    Map<Integer, Double> dot = new HashMap<>();
                    for (Map.Entry<String, Double> e : q.entrySet()) {
                        List<double[]> postings = index.get(e.getKey());
                        if (postings == null) continue;
                        for (double[] p : postings) dot.merge((int) p[0], e.getValue() * p[1], Double::sum);
                    }
                    int best = -1;
                    double bestCos = 0;
                    for (Map.Entry<Integer, Double> e : dot.entrySet()) {
                        if (e.getValue() > bestCos) { bestCos = e.getValue(); best = e.getKey(); }
                    }
                    if (best >= 0 && bestCos >= paraphraseThreshold) {
                        int[] sent = candidates.get(c);
                        flagged.add(c);
                        paraphraseSentences++;
                        for (int j = sent[0]; j < sent[1]; j++) if (doc.isEligible(j) && !covered[j]) paraphraseTokens++;
                        int si = srcSent.get(best)[0];
                        paraphrasePerSource[si]++;
                        Map<String, Object> sp = new LinkedHashMap<>();
                        sp.put("start", doc.startChar(sent[0]));
                        sp.put("end", doc.endChar(sent[1] - 1));
                        sp.put("kind", "REWORDED");
                        sp.put("cited", doc.hasCitationNear(sent[0], sent[1]));
                        sp.put("source", sources.get(si).name);
                        sp.put("similarity", Math.round(bestCos * 100) / 100.0);
                        sp.put("sourceSentence", shorten(sources.get(si).sentenceText(srcSent.get(best)[1])));
                        spans.add(sp);
                        if (paraphraseMatches.size() < MAX_PASSAGES) {
                            paraphraseMatches.add(String.format(Locale.ROOT, "cosine %.2f with %s: \"%s\"  ~  \"%s\"",
                                    bestCos, sources.get(si).name, shorten(doc.excerpt(sent[0], sent[1])),
                                    shorten(sources.get(si).sentenceText(srcSent.get(best)[1]))));
                        }
                    }
                }

                // Step 5b: meaning-based matching with sentence embeddings (MiniLM). Catches heavy rewording that
                // shares few words with the source. Only sentences not already flagged are checked. Optional.
                if (embeddings != null && embeddings.configured()) {
                    List<Integer> rest = new ArrayList<>();
                    for (int c = 0; c < candidates.size(); c++) if (!flagged.contains(c)) rest.add(c);
                    List<String> texts = new ArrayList<>();
                    for (int[] ss : srcSent) texts.add(sources.get(ss[0]).sentenceText(ss[1]));
                    for (int c : rest) texts.add(doc.excerpt(candidates.get(c)[0], candidates.get(c)[1]));
                    List<float[]> vec = rest.isEmpty() ? List.of() : embeddings.embed(texts);
                    if (vec == null) {
                        semanticCheck = "UNAVAILABLE";
                    } else if (!rest.isEmpty()) {
                        int nSrc = srcSent.size();
                        for (int r = 0; r < rest.size(); r++) {
                            float[] q = vec.get(nSrc + r);
                            int best = -1;
                            double bestSim = 0;
                            for (int id = 0; id < nSrc; id++) {
                                double sim = EmbeddingClient.dot(q, vec.get(id));
                                if (sim > bestSim) { bestSim = sim; best = id; }
                            }
                            if (best < 0 || bestSim < semanticThreshold) continue;
                            int[] sent = candidates.get(rest.get(r));
                            paraphraseSentences++;
                            semanticSentences++;
                            for (int j = sent[0]; j < sent[1]; j++) if (doc.isEligible(j) && !covered[j]) paraphraseTokens++;
                            int si = srcSent.get(best)[0];
                            paraphrasePerSource[si]++;
                            Map<String, Object> sp = new LinkedHashMap<>();
                            sp.put("start", doc.startChar(sent[0]));
                            sp.put("end", doc.endChar(sent[1] - 1));
                            sp.put("kind", "REWORDED");
                            sp.put("method", "meaning");
                            sp.put("cited", doc.hasCitationNear(sent[0], sent[1]));
                            sp.put("source", sources.get(si).name);
                            sp.put("similarity", Math.round(bestSim * 100) / 100.0);
                            sp.put("sourceSentence", shorten(sources.get(si).sentenceText(srcSent.get(best)[1])));
                            spans.add(sp);
                            if (paraphraseMatches.size() < MAX_PASSAGES) {
                                paraphraseMatches.add(String.format(Locale.ROOT, "meaning %.2f with %s: \"%s\"  ~  \"%s\"",
                                        bestSim, sources.get(si).name, shorten(doc.excerpt(sent[0], sent[1])),
                                        shorten(sources.get(si).sentenceText(srcSent.get(best)[1]))));
                            }
                        }
                    }
                }
            }
        }

        // which sources matched (verbatim windows + paraphrased sentences)
        List<Integer> order = new ArrayList<>();
        for (int s = 0; s < sources.size(); s++) if (perSource[s] > 0 || paraphrasePerSource[s] > 0) order.add(s);
        order.sort((a, b) -> perSource[b] != perSource[a] ? perSource[b] - perSource[a]
                : paraphrasePerSource[b] - paraphrasePerSource[a]);
        List<String> matchedSources = new ArrayList<>();
        for (int idx = 0; idx < order.size() && idx < MAX_SOURCES_LISTED; idx++) {
            int s = order.get(idx);
            matchedSources.add(sources.get(s).name + " [" + sources.get(s).kind + "]: " + perSource[s]
                    + " matching windows, " + paraphrasePerSource[s] + " paraphrased sentence(s)");
        }

        // AI-writing heuristic signals (unchanged from earlier versions; weak signal only)
        String low = raw.toLowerCase(Locale.ROOT);
        int phraseHits = 0;
        List<String> phrasesFound = new ArrayList<>();
        for (String p : AI_PHRASES) {
            int idx = 0, count = 0;
            while ((idx = low.indexOf(p, idx)) >= 0) { count++; idx += p.length(); }
            if (count > 0) { phraseHits += count; phrasesFound.add(p); }
        }
        List<Integer> lengths = new ArrayList<>();
        for (String sentence : low.split(TextTools.SENTENCE_SPLIT)) {
            if (!sentence.isBlank()) lengths.add(TextTools.tokens(sentence).size());
        }
        double mean = lengths.stream().mapToInt(i -> i).average().orElse(0);
        double variance = lengths.stream().mapToDouble(l -> (l - mean) * (l - mean)).average().orElse(0);
        double variation = mean > 0 ? Math.sqrt(variance) / mean : 0;

        spans.sort((x, y) -> Integer.compare((int) x.get("start"), (int) y.get("start")));
        lastSpans.set(spans);
        boolean evidenceComplete = !sources.isEmpty() && eligibleTokens >= MIN_ELIGIBLE_TOKENS;

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("wordCount", n);
        m.put("eligibleTokens", eligibleTokens);
        m.put("matchedTokens", matchedTokens);
        m.put("quotedTokens", quotedTokens);
        m.put("bibliographyTokens", bibliographyTokens);
        m.put("totalWindows", totalWindows);
        m.put("matchedWindows", matchedWindows);
        m.put("shingleSize", k);
        m.put("paraphraseTokens", paraphraseTokens);
        m.put("paraphraseSentences", paraphraseSentences);
        m.put("citationIssueCount", citationIssueCount);
        m.put("evidenceComplete", evidenceComplete);
        m.put("poolSize", sources.size());
        m.put("bestMatchSource", order.isEmpty() ? "none" : sources.get(order.get(0)).name);
        m.put("bestMatchKind", order.isEmpty() ? "none" : sources.get(order.get(0)).kind);
        m.put("matchedSources", matchedSources);
        m.put("matchedPassages", passageLabels);
        m.put("paraphraseMatches", paraphraseMatches);
        m.put("phraseHits", phraseHits);
        m.put("aiPhrasesFound", phrasesFound);
        m.put("sentenceCount", lengths.size());
        m.put("avgSentenceLength", mean);
        m.put("lengthVariation", variation);
        m.put("semanticCheck", semanticCheck);
        // earlier submissions by other students that this text substantially matches (used to re-check them too)
        List<String> peerMatches = new ArrayList<>();
        for (int s = 0; s < sources.size(); s++) {
            if (!"PEER".equals(sources.get(s).kind) || peerOnly[s] < 5) continue;   // shared text that is not just a common library quote
            java.util.regex.Matcher pm = java.util.regex.Pattern.compile("DOC-[A-Z0-9]+").matcher(sources.get(s).name);
            if (pm.find()) peerMatches.add(pm.group());
        }
        m.put("peerMatches", peerMatches);
        m.put("semanticSentences", semanticSentences);
        if (sources.isEmpty()) {
            m.put("comparisonWarning", "No comparison documents were available. "
                    + "Add files to the reference-library folder; similarity 0% is NOT a clean result.");
        } else if (eligibleTokens < MIN_ELIGIBLE_TOKENS) {
            m.put("comparisonWarning", "Too little of the student's own text (most of it is quoted or a reference list).");
        }
        return m;
    }

    private static Map<String, Double> tfidf(List<String> terms, Map<String, Integer> df, int docsN) {
        Map<String, Double> tf = new HashMap<>();
        for (String t : terms) tf.merge(t, 1.0, Double::sum);
        double norm = 0;
        for (Map.Entry<String, Double> e : tf.entrySet()) {
            double w = e.getValue() * (Math.log((docsN + 1.0) / (df.getOrDefault(e.getKey(), 0) + 1.0)) + 1.0);
            e.setValue(w);
            norm += w * w;
        }
        norm = Math.sqrt(norm);
        if (norm > 0) for (Map.Entry<String, Double> e : tf.entrySet()) e.setValue(e.getValue() / norm);
        return tf;
    }

    private static String shorten(String s) {
        return s.length() > 160 ? s.substring(0, 160) + " ..." : s;
    }
}
