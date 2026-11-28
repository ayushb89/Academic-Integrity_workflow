package edu.srmist.academicintegrity.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A parsed document: every word with its position in the original text, plus which words count
 * towards the similarity score ("eligible") under the institutional policy:
 *   - text inside quotation marks is NOT eligible (a quotation is allowed if it is attributed)
 *   - the bibliography / reference list at the end is NOT eligible (two students citing the
 *     same book must not be flagged)
 * Sentences are kept with their word ranges so matches can be checked for citations and
 * compared sentence-by-sentence for paraphrasing.
 */
public final class AnalyzedText {

    private static final Pattern BIBLIOGRAPHY_HEADING = Pattern.compile(
            "(?im)^[ \\t]*(?:\\d+[.)]?[ \\t]*)?(references|reference list|bibliography|works cited|literature cited|sources)[ \\t]*:?[ \\t]*$");
    /** (Sharma, 2021) / (Sharma et al. 2021, p. 4) / [3] / [1, 4-6] / "et al." */
    private static final Pattern CITATION = Pattern.compile(
            "\\([^()]{0,120}?\\b(1[5-9]|20)\\d{2}[a-z]?\\b[^()]{0,40}\\)|\\[\\s*\\d+(\\s*[,\\u2013-]\\s*\\d+)*\\s*\\]|\\bet al\\b");
    private static final int MAX_QUOTE_CHARS = 1200;
    private static final int MIN_WORDS_BEFORE_BIBLIOGRAPHY = 30;

    public final String original;
    public final List<String> words = new ArrayList<>();
    private final List<int[]> spans = new ArrayList<>();      // [startChar, endChar) of each word
    private final List<Boolean> quoted = new ArrayList<>();
    private final List<Boolean> inBibliography = new ArrayList<>();
    private final List<int[]> sentences = new ArrayList<>();  // [fromWord, toWord) per sentence
    private final List<Integer> sentenceOf = new ArrayList<>();
    private final List<int[]> sentenceChars = new ArrayList<>();

    private AnalyzedText(String text) {
        this.original = text == null ? "" : text;
        boolean[] quotedChar = quotedCharacters(original);
        int bibStart = bibliographyStart(original);

        Matcher m = TextTools.WORD.matcher(original);
        while (m.find()) {
            words.add(m.group().toLowerCase(Locale.ROOT));
            spans.add(new int[]{m.start(), m.end()});
            quoted.add(quotedChar[m.start()]);
            inBibliography.add(m.start() >= bibStart);
        }
        splitSentences();
    }

    public static AnalyzedText of(String text) {
        return new AnalyzedText(text);
    }

    public int size() { return words.size(); }
    public boolean isQuoted(int i) { return quoted.get(i); }
    public boolean isInBibliography(int i) { return inBibliography.get(i); }
    public boolean isEligible(int i) { return !quoted.get(i) && !inBibliography.get(i); }
    public int startChar(int i) { return spans.get(i)[0]; }
    public int endChar(int i) { return spans.get(i)[1]; }
    public List<int[]> sentences() { return sentences; }
    public int sentenceOf(int wordIndex) { return sentenceOf.get(wordIndex); }

    /** Original text of words [from, to), e.g. for showing a matched passage. */
    public String excerpt(int from, int to) {
        if (from >= to) return "";
        return original.substring(startChar(from), endChar(to - 1)).replaceAll("\\s+", " ").trim();
    }

    /** True if any sentence touched by words [from, to) contains a citation marker. */
    public boolean hasCitationNear(int from, int to) {
        int s1 = sentenceOf(from);
        int s2 = sentenceOf(to - 1);
        int a = sentenceChars.get(s1)[0];
        int b = sentenceChars.get(s2)[1];
        // a citation often directly follows the quote/sentence: allow 60 extra characters
        b = Math.min(original.length(), b + 60);
        return CITATION.matcher(original.substring(a, b)).find();
    }

    private void splitSentences() {
        int n = words.size();
        int from = 0;
        for (int i = 0; i < n; i++) {
            boolean last = i == n - 1;
            if (last || endsSentence(endChar(i), startChar(i + 1))) {
                int sid = sentences.size();
                sentences.add(new int[]{from, i + 1});
                sentenceChars.add(new int[]{startChar(from), last ? original.length() : startChar(i + 1)});
                for (int j = from; j <= i; j++) sentenceOf.add(sid);
                from = i + 1;
            }
        }
    }

    /** A sentence ends if the gap between two words contains . ! ? followed by space, or a line break. */
    private boolean endsSentence(int gapStart, int gapEnd) {
        String gap = original.substring(gapStart, gapEnd);
        if (gap.indexOf('\n') >= 0 || gap.indexOf('\r') >= 0) return true;
        for (int k = 0; k < gap.length(); k++) {
            char c = gap.charAt(k);
            if ((c == '.' || c == '!' || c == '?') && k + 1 < gap.length()) {
                // "e.g." or "3.5" have no space directly inside; require whitespace after the mark
                for (int j = k + 1; j < gap.length(); j++) {
                    if (Character.isWhitespace(gap.charAt(j))) return true;
                }
            }
        }
        return false;
    }

    /** Marks characters inside "..." or “...” (unclosed or very long quotes are ignored as typos). */
    private static boolean[] quotedCharacters(String t) {
        boolean[] q = new boolean[t.length() + 1];
        int open = -1;
        char closer = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (open < 0) {
                if (c == '"') { open = i; closer = '"'; }
                else if (c == '“') { open = i; closer = '”'; }
            } else if (c == closer || (closer == '”' && c == '"')) {
                if (i - open <= MAX_QUOTE_CHARS) for (int k = open; k <= i; k++) q[k] = true;
                open = -1;
            } else if (c == '\n' && i + 1 < t.length() && t.charAt(i + 1) == '\n') {
                open = -1; // a quote never spans a blank line
            }
        }
        return q;
    }

    /** Start of the LAST "References"/"Bibliography" heading line, or end of text if there is none. */
    private static int bibliographyStart(String t) {
        Matcher m = BIBLIOGRAPHY_HEADING.matcher(t);
        int start = t.length() + 1;
        while (m.find()) {
            // a heading with almost no text before it is a title page / table of contents, not the reference list
            int wordsBefore = 0;
            Matcher w = TextTools.WORD.matcher(t.substring(0, m.start()));
            while (w.find() && wordsBefore < MIN_WORDS_BEFORE_BIBLIOGRAPHY) wordsBefore++;
            if (wordsBefore >= MIN_WORDS_BEFORE_BIBLIOGRAPHY) start = m.start();
        }
        return start;
    }
}
