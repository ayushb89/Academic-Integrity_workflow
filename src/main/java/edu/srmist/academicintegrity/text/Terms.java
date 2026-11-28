package edu.srmist.academicintegrity.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Content words for paraphrase comparison: common English function words are ignored. */
public final class Terms {

    private static final Set<String> STOPWORDS = Set.of(
            "a", "an", "the", "and", "or", "but", "if", "of", "to", "in", "on", "at", "by", "for", "with",
            "from", "as", "is", "are", "was", "were", "be", "been", "being", "it", "its", "this", "that",
            "these", "those", "which", "who", "whom", "what", "there", "their", "they", "them", "we", "our",
            "you", "your", "he", "she", "his", "her", "i", "my", "me", "so", "than", "then", "also", "into",
            "over", "such", "can", "could", "will", "would", "should", "may", "might", "has", "have", "had",
            "do", "does", "did", "not", "no", "all", "any", "each", "more", "most", "other", "some", "about",
            "s", "t", "very", "just", "only", "own", "same", "both", "through", "while", "during", "without");

    /**
     * Synonym groups (each word maps to the first word of its group), so a sentence that swaps
     * "global warming" for "climate change" or "planet" for "earth" still shares terms with its source.
     * Words are matched after stemming.
     */
    private static final Map<String, String> SYNONYMS = Map.ofEntries(
            Map.entry("accurate", "correct"),
            Map.entry("aid", "help"),
            Map.entry("alteration", "change"),
            Map.entry("annotate", "label"),
            Map.entry("approach", "method"),
            Map.entry("assist", "help"),
            Map.entry("atmosphere", "air"),
            Map.entry("attack", "storm"),
            Map.entry("believe", "trust"),
            Map.entry("break", "split"),
            Map.entry("buyer", "shopper"),
            Map.entry("chief", "main"),
            Map.entry("clear", "cut"),
            Map.entry("climb", "rise"),
            Map.entry("commence", "begin"),
            Map.entry("conclude", "end"),
            Map.entry("consensu", "agree"),
            Map.entry("consequence", "result"),
            Map.entry("constant", "continuou"),
            Map.entry("create", "make"),
            Map.entry("crown", "monarchy"),
            Map.entry("crucial", "important"),
            Map.entry("crude", "oil"),
            Map.entry("culprit", "cause"),
            Map.entry("customer", "shopper"),
            Map.entry("decline", "fall"),
            Map.entry("decrease", "fall"),
            Map.entry("demonstrate", "show"),
            Map.entry("descend", "fall"),
            Map.entry("discharge", "release"),
            Map.entry("display", "show"),
            Map.entry("distribut", "share"),
            Map.entry("distribute", "share"),
            Map.entry("dramatic", "radical"),
            Map.entry("drastic", "radical"),
            Map.entry("driver", "cause"),
            Map.entry("drop", "fall"),
            Map.entry("droplet", "drop"),
            Map.entry("emblem", "symbol"),
            Map.entry("emit", "release"),
            Map.entry("employ", "use"),
            Map.entry("endless", "continuou"),
            Map.entry("endur", "long"),
            Map.entry("equal", "equality"),
            Map.entry("era", "period"),
            Map.entry("essential", "important"),
            Map.entry("fell", "cut"),
            Map.entry("fingerprint", "hash"),
            Map.entry("finish", "end"),
            Map.entry("frequent", "common"),
            Map.entry("fuel", "gas"),
            Map.entry("generate", "make"),
            Map.entry("globe", "earth"),
            Map.entry("glucose", "sugar"),
            Map.entry("goodness", "quality"),
            Map.entry("grow", "rise"),
            Map.entry("hardship", "poverty"),
            Map.entry("heat", "warm"),
            Map.entry("hold", "trap"),
            Map.entry("huge", "big"),
            Map.entry("humanity", "human"),
            Map.entry("icon", "symbol"),
            Map.entry("image", "picture"),
            Map.entry("increase", "rise"),
            Map.entry("individual", "human"),
            Map.entry("information", "data"),
            Map.entry("instance", "example"),
            Map.entry("keep", "trap"),
            Map.entry("key", "main"),
            Map.entry("kill", "execute"),
            Map.entry("large", "big"),
            Map.entry("last", "long"),
            Map.entry("leav", "leaf"),
            Map.entry("ledger", "record"),
            Map.entry("liberty", "freedom"),
            Map.entry("little", "small"),
            Map.entry("log", "record"),
            Map.entry("longterm", "long"),
            Map.entry("machine", "computer"),
            Map.entry("mail", "email"),
            Map.entry("major", "big"),
            Map.entry("mankind", "human"),
            Map.entry("minor", "small"),
            Map.entry("model", "program"),
            Map.entry("modify", "alter"),
            Map.entry("moisture", "water"),
            Map.entry("monarch", "king"),
            Map.entry("movement", "journey"),
            Map.entry("neverend", "continuou"),
            Map.entry("ocean", "sea"),
            Map.entry("outcome", "result"),
            Map.entry("participant", "stranger"),
            Map.entry("people", "human"),
            Map.entry("person", "human"),
            Map.entry("petroleum", "oil"),
            Map.entry("photo", "picture"),
            Map.entry("planet", "earth"),
            Map.entry("power", "energy"),
            Map.entry("precipitation", "rain"),
            Map.entry("primary", "main"),
            Map.entry("principal", "main"),
            Map.entry("produce", "make"),
            Map.entry("quantity", "amount"),
            Map.entry("rainfall", "rain"),
            Map.entry("raise", "rise"),
            Map.entry("reason", "cause"),
            Map.entry("rebellion", "upris"),
            Map.entry("recommend", "suggest"),
            Map.entry("remove", "cut"),
            Map.entry("require", "need"),
            Map.entry("retain", "trap"),
            Map.entry("reveal", "show"),
            Map.entry("revolt", "upris"),
            Map.entry("revolution", "upris"),
            Map.entry("rewrite", "alter"),
            Map.entry("right", "correct"),
            Map.entry("royalty", "monarchy"),
            Map.entry("save", "store"),
            Map.entry("shift", "change"),
            Map.entry("sky", "air"),
            Map.entry("software", "program"),
            Map.entry("solar", "sun"),
            Map.entry("spam", "junk"),
            Map.entry("start", "begin"),
            Map.entry("steam", "vapour"),
            Map.entry("study", "learn"),
            Map.entry("sunlight", "light"),
            Map.entry("support", "help"),
            Map.entry("sweep", "abolish"),
            Map.entry("system", "program"),
            Map.entry("tag", "label"),
            Map.entry("tamper", "alter"),
            Map.entry("taxation", "tax"),
            Map.entry("technique", "method"),
            Map.entry("time", "period"),
            Map.entry("tiny", "small"),
            Map.entry("transformation", "change"),
            Map.entry("travel", "journey"),
            Map.entry("trigger", "cause"),
            Map.entry("typical", "common"),
            Map.entry("upheaval", "upris"),
            Map.entry("usual", "common"),
            Map.entry("utilise", "use"),
            Map.entry("utilize", "use"),
            Map.entry("vapor", "vapour"),
            Map.entry("vast", "big"),
            Map.entry("vital", "important"),
            Map.entry("volume", "amount"),
            Map.entry("way", "method"),
            Map.entry("weighty", "heavy"),
            Map.entry("woodland", "forest"),
            Map.entry("world", "earth"));

    private Terms() {}

    static String canonical(String stemmed) {
        return SYNONYMS.getOrDefault(stemmed, stemmed);
    }

    /** Very light suffix stripping so "emissions"/"emission", "burning"/"burn" compare equal. */
    static String stem(String w) {
        if (w.length() <= 4) return w;
        if (w.endsWith("ies")) return w.substring(0, w.length() - 3) + "y";
        if (w.endsWith("ing") && w.length() > 5) return w.substring(0, w.length() - 3);
        if (w.endsWith("ed") && w.length() > 5) return w.substring(0, w.length() - 2);
        if (w.endsWith("ly") && w.length() > 5) return w.substring(0, w.length() - 2);
        if (w.endsWith("es") && w.length() > 5) return w.substring(0, w.length() - 2);
        if (w.endsWith("s") && !w.endsWith("ss")) return w.substring(0, w.length() - 1);
        return w;
    }

    public static List<String> content(List<String> words, int from, int to) {
        List<String> out = new ArrayList<>();
        for (int i = from; i < to; i++) {
            String w = words.get(i);
            if (w.length() > 1 && !STOPWORDS.contains(w)) out.add(canonical(stem(w)));
        }
        return out;
    }
}
