package edu.srmist.academicintegrity.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared text-cleaning rules, so every part of the system "sees" a document the same way. */
public final class TextTools {

    /** Sentences end at . ! ? or a line break (Word/PDF paragraphs usually end with a line break). */
    public static final String SENTENCE_SPLIT = "[.!?\\n\\r]+";

    private TextTools() {}

    /**
     * Lower-case and return the words: runs of letters (with their accent/vowel marks, so Hindi
     * and accented words stay whole) and digits. Example: "It's 2026!" -> [it, s, 2026]
     */
    public static List<String> tokens(String text) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        Matcher m = WORD.matcher(text);
        while (m.find()) out.add(m.group().toLowerCase(Locale.ROOT));
        return out;
    }

    /** One word = letters + combining marks + digits. Used everywhere words are counted. */
    public static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}\\p{N}]+");
}
