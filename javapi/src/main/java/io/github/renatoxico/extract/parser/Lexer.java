package io.github.renatoxico.extract.parser;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the two things every statement row is made of: a leading date and BRL-formatted amounts. */
final class Lexer {
    private Lexer() {}

    static final Map<String, Integer> MONTHS = Map.ofEntries(
        Map.entry("jan", 1), Map.entry("fev", 2), Map.entry("mar", 3), Map.entry("abr", 4), Map.entry("mai", 5),
        Map.entry("jun", 6), Map.entry("jul", 7), Map.entry("ago", 8), Map.entry("set", 9), Map.entry("out", 10),
        Map.entry("nov", 11), Map.entry("dez", 12));

    /** Three-letter abbreviation or the full Portuguese name; "10 MAIS" or "3 OUTROS" are not dates. */
    private static final String MONTH_WORD =
        "(?<mon>jan|fev|mar|abr|mai|jun|jul|ago|set|out|nov|dez)"
        + "(?:eiro|ereiro|[cç]o|il|o|ho|sto|embro|ubro)?\\.?(?![\\p{L}])";

    /**
     * Numeric (15/03, 15/03/25, 15/03/2025, 15.03.2025, 15-03-2025) or textual (15 MAR, 15/MAR,
     * 15 de março de 2025) date. Group names: d, m, y for numeric; d2, mon, y2 for textual.
     */
    private static final String DATE_BODY =
        "(?:(?<d>\\d{2})(?<sep>[/.-])(?<m>\\d{2})(?:\\k<sep>(?<y>\\d{4}|\\d{2}))?"
        + "|(?<d2>\\d{1,2})(?:\\s*(?:de\\s+)?|[/-])" + MONTH_WORD + "(?:(?:\\s*(?:de\\s+)?|[/-])(?<y2>\\d{4}))?)";

    /**
     * Some bills print an icon in a column before the date (Santander marks online and contactless
     * purchases with "@"), and PDF text extraction can turn that glyph into a lone digit: "2 06/07 DL
     * *UBERRIDES 25,54". Up to two symbols, or one lone digit followed by a space, are skipped.
     */
    private static final String ROW_ICONS = "(?:(?:[@#•·►▸*\\p{So}\\p{Co}]\\s*){1,2}|\\d\\s+(?=\\d{2}[/.-]))?";

    private static final Pattern LEADING_DATE = Pattern.compile(
        "^\\s*" + ROW_ICONS + DATE_BODY + "(?=$|[\\s:;,|-])", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern ANY_DATE = Pattern.compile(
        "(?<![\\d/.])" + DATE_BODY + "(?![\\d/]|\\.\\d)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /**
     * BRL-formatted amount: thousands with dots, exactly two decimals after a comma. Optional currency
     * marker, leading sign, trailing sign, D/C marker or parentheses. Percentages and 4-decimal
     * exchange rates are not amounts.
     */
    private static final Pattern AMOUNT = Pattern.compile(
        "(?<![\\p{L}\\d.,/])"
        + "(?<open>\\()?"
        + "(?<sign1>[-+])?"
        + "(?<cur>R\\$|US\\$|U\\$|USD|EUR|€|GBP|£)?\\s?"
        + "(?<sign2>[-+])?\\s?"
        + "(?<num>\\d{1,3}(?:\\.\\d{3})+|\\d+),(?<cents>\\d{2})"
        + "(?![\\d%]|,\\d|\\.\\d|\\s?%)"
        + "(?<close>\\))?"
        + "(?<trail>-(?![\\p{L}\\d])|\\s?[DC](?![\\p{L}\\d])|\\s?\\((?:-|\\+)\\))?",
        Pattern.UNICODE_CASE);

    record LeadDate(int day, int month, Integer year, int end) {}

    enum Sign { NEGATIVE, POSITIVE, NONE }

    record Amount(BigDecimal value, Sign sign, boolean foreign, boolean explicitBrl, boolean dcMarker, int start, int end) {
        BigDecimal signed() {
            return sign == Sign.NEGATIVE ? value.negate() : value;
        }
    }

    static LeadDate leadingDate(String line) {
        Matcher m = LEADING_DATE.matcher(line);
        if (!m.find()) return null;
        return toDate(m, m.end());
    }

    /** A date token anywhere in the text (used for anchors such as "Vencimento: 10 FEV 2025"). */
    static List<LeadDate> allDates(String line) {
        List<LeadDate> dates = new ArrayList<>();
        Matcher m = ANY_DATE.matcher(line);
        while (m.find()) {
            LeadDate date = toDate(m, m.end());
            if (date != null) dates.add(date);
        }
        return dates;
    }

    /** True when {@code text} starts (after spaces) with a date followed by a letter: a new row. */
    static int dateThenWordAt(String text) {
        Matcher m = LEADING_DATE.matcher(text);
        if (!m.find()) return -1;
        String rest = text.substring(m.end()).stripLeading();
        return !rest.isEmpty() && Character.isLetter(rest.charAt(0)) && toDate(m, m.end()) != null ? m.start() : -1;
    }

    private static LeadDate toDate(Matcher m, int end) {
        int day;
        int month;
        String yearText;
        if (m.group("d") != null) {
            day = Integer.parseInt(m.group("d"));
            month = Integer.parseInt(m.group("m"));
            yearText = m.group("y");
        } else {
            day = Integer.parseInt(m.group("d2"));
            month = MONTHS.get(m.group("mon").toLowerCase(java.util.Locale.ROOT));
            yearText = m.group("y2");
        }
        if (day < 1 || day > 31 || month < 1 || month > 12) return null;
        Integer year = null;
        if (yearText != null) {
            year = Integer.parseInt(yearText);
            if (yearText.length() == 2) year += 2000;
        }
        return new LeadDate(day, month, year, end);
    }

    static List<Amount> amounts(String line) {
        List<Amount> amounts = new ArrayList<>();
        Matcher m = AMOUNT.matcher(line);
        while (m.find()) {
            boolean open = m.group("open") != null;
            boolean close = m.group("close") != null;
            String trail = m.group("trail") == null ? "" : m.group("trail").strip();
            String cur = m.group("cur");
            Sign sign = Sign.NONE;
            if ("-".equals(m.group("sign1")) || "-".equals(m.group("sign2")) || trail.equals("-")
                || trail.equals("D") || trail.equals("(-)") || (open && close)) {
                sign = Sign.NEGATIVE;
            } else if ("+".equals(m.group("sign1")) || "+".equals(m.group("sign2")) || trail.equals("C")
                || trail.equals("(+)")) {
                sign = Sign.POSITIVE;
            }
            boolean dc = trail.equals("D") || trail.equals("C");
            boolean foreign = cur != null && !cur.equals("R$");
            if (!foreign) foreign = foreignLabelBefore(line, m.start());
            String digits = m.group("num").replace(".", "") + "." + m.group("cents");
            int start = open ? m.start("open") : (m.group("sign1") != null ? m.start("sign1") : m.start());
            amounts.add(new Amount(new BigDecimal(digits), sign, foreign, "R$".equals(cur), dc, start, m.end()));
        }
        return amounts;
    }

    private static final Pattern FOREIGN_LABEL = Pattern.compile(
        "(?:US\\$|U\\$|USD|EUR|€|GBP|£|d[oó]lar(?:es)?|euros?)\\s*[:=]?\\s*$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static boolean foreignLabelBefore(String line, int start) {
        int from = Math.max(0, start - 12);
        return FOREIGN_LABEL.matcher(line.substring(from, start)).find();
    }
}
