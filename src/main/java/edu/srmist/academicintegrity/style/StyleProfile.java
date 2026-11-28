package edu.srmist.academicintegrity.style;

import edu.srmist.academicintegrity.text.TextTools;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Writing-style fingerprint (stylometry). Compares a new submission with the same student's earlier submissions:
 * a sudden change in how someone writes (sentence length, vocabulary richness, word length, function words,
 * punctuation) is a hint that a reviewer may want to ask about. It is shown to reviewers only and never changes
 * the DMN priority.
 */
public final class StyleProfile {
    private static final Set<String> FUNCTION = Set.of("the", "a", "an", "of", "to", "in", "and", "or", "but", "is", "are",
            "was", "were", "it", "that", "this", "for", "on", "with", "as", "by", "at", "from", "be", "which", "we", "i", "our", "my");

    public static final String[] NAMES = {"Average sentence length", "Sentence length spread", "Average word length",
            "Vocabulary richness", "Function-word share", "Commas per sentence", "Long-word share"};

    public final double[] f = new double[NAMES.length];

    public static StyleProfile of(String text) {
        StyleProfile p = new StyleProfile();
        String t = text == null ? "" : text;
        List<Integer> lens = new ArrayList<>();
        for (String s : t.split(TextTools.SENTENCE_SPLIT)) { int n = TextTools.tokens(s).size(); if (n >= 3) lens.add(n); }
        List<String> words = TextTools.tokens(t);
        double mean = lens.stream().mapToInt(i -> i).average().orElse(0);
        double sd = Math.sqrt(lens.stream().mapToDouble(l -> (l - mean) * (l - mean)).average().orElse(0));
        p.f[0] = mean;
        p.f[1] = mean > 0 ? sd / mean : 0;
        p.f[2] = words.stream().mapToInt(String::length).average().orElse(0);
        List<String> head = words.subList(0, Math.min(300, words.size()));
        p.f[3] = head.isEmpty() ? 0 : (double) Set.copyOf(head).size() / head.size();
        p.f[4] = words.isEmpty() ? 0 : (double) words.stream().filter(FUNCTION::contains).count() / words.size();
        long commas = t.chars().filter(c -> c == ',').count();
        p.f[5] = lens.isEmpty() ? 0 : (double) commas / lens.size();
        p.f[6] = words.isEmpty() ? 0 : (double) words.stream().filter(w -> w.length() >= 9).count() / words.size();
        return p;
    }

    /**
     * Compares this text with earlier texts by the same student. styleShift 0-100: average relative change
     * across the features (0 = same style). Needs at least one earlier submission with 60+ words.
     */
    public static Map<String, Object> compare(String current, List<String> earlier) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<StyleProfile> base = new ArrayList<>();
        for (String e : earlier) if (TextTools.tokens(e).size() >= 60) base.add(of(e));
        out.put("styleBaselineDocs", base.size());
        if (base.isEmpty() || TextTools.tokens(current).size() < 60) {
            out.put("styleShift", null);
            out.put("styleNote", base.isEmpty() ? "No earlier submission by this student to compare with." : "Too short to compare.");
            return out;
        }
        StyleProfile cur = of(current);
        double total = 0;
        List<String> changes = new ArrayList<>();
        for (int i = 0; i < NAMES.length; i++) {
            final int k = i;
            double avg = base.stream().mapToDouble(b -> b.f[k]).average().orElse(0);
            double rel = Math.abs(cur.f[i] - avg) / Math.max(Math.abs(avg), 1e-6);
            rel = Math.min(rel, 1.0);
            total += rel;
            if (rel >= 0.35) changes.add(String.format(Locale.ROOT, "%s: %.2f now vs %.2f before", NAMES[i], cur.f[i], avg));
        }
        int shift = (int) Math.round(100 * total / NAMES.length);
        out.put("styleShift", shift);
        out.put("styleChanges", changes);
        out.put("styleNote", shift >= 35 ? "Writing style differs noticeably from this student's earlier work. Worth asking about, not proof."
                : "Writing style is consistent with this student's earlier work.");
        return out;
    }
}
