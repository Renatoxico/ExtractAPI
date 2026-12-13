package io.github.renatoxico.extract.parser;

import java.text.Normalizer;
import java.util.regex.Pattern;

final class Text {
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0\\u2007\\u202F]+");

    private Text() {}

    /** Lower case, no accents, unified minus signs and single spaces. Same length is NOT preserved. */
    static String normalize(String value) {
        String decomposed = Normalizer.normalize(value, Normalizer.Form.NFD);
        return SPACES.matcher(MARKS.matcher(decomposed).replaceAll("")).replaceAll(" ")
            .replace('−', '-').replace('–', '-').replace('—', '-')
            .toLowerCase(java.util.Locale.ROOT).trim();
    }

    /** Keeps accents and case but unifies whitespace and minus signs, so offsets stay meaningful. */
    static String clean(String value) {
        return SPACES.matcher(value).replaceAll(" ")
            .replace('−', '-').replace('–', '-').replace('—', '-').strip();
    }

    static boolean containsWord(String normalized, String marker) {
        int from = 0;
        while (true) {
            int at = normalized.indexOf(marker, from);
            if (at < 0) return false;
            int end = at + marker.length();
            boolean leftOk = at == 0 || !Character.isLetterOrDigit(normalized.charAt(at - 1));
            boolean rightOk = end == normalized.length() || !Character.isLetterOrDigit(normalized.charAt(end));
            if (leftOk && rightOk) return true;
            from = at + 1;
        }
    }
}
