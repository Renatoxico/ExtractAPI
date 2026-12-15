package io.github.renatoxico.extract.service;

import io.github.renatoxico.extract.api.v2.ExpenseResponse;
import io.github.renatoxico.extract.api.v2.ReportInsightsResponse;
import io.github.renatoxico.extract.api.v2.ReportInsightsResponse.CategoryShare;
import io.github.renatoxico.extract.api.v2.ReportInsightsResponse.Day;
import io.github.renatoxico.extract.api.v2.ReportInsightsResponse.Period;
import io.github.renatoxico.extract.api.v2.ReportInsightsResponse.Regular;
import io.github.renatoxico.extract.api.v2.ReportInsightsResponse.Slice;
import io.github.renatoxico.extract.api.v2.ReportInsightsResponse.SmallPurchases;
import io.github.renatoxico.extract.api.v2.ReportInsightsResponse.Spending;
import io.github.renatoxico.extract.api.v2.ReportInsightsResponse.SpendingPeriod;
import io.github.renatoxico.extract.api.v2.ReportInsightsResponse.WeekRhythm;
import io.github.renatoxico.extract.model.ExpenseData;
import io.github.renatoxico.extract.repo.ExpenseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The report's highlights (category share, weekly rhythm, small purchases, places you return to,
 * records, spending over time). Same rules as the iOS highlights page had in the client, so the
 * numbers do not change for iOS users when the app switches to this endpoint.
 */
@Service
public class ReportInsightsService {
    public static final String FALLBACK_CATEGORY = "Outros / Transferências";
    static final BigDecimal SMALL_PURCHASE_THRESHOLD = new BigDecimal("50");
    static final int MAX_REGULARS = 4;
    static final int MAX_DAILY_SPAN = 35;
    private static final Set<String> CONNECTORS = Set.of("DE", "DO", "DA", "DOS", "DAS", "E");
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter STORED_DATE =
        DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);

    private final ExpenseRepository expenseRepository;

    public ReportInsightsService(ExpenseRepository expenseRepository) {
        this.expenseRepository = expenseRepository;
    }

    @Transactional(readOnly = true)
    public ReportInsightsResponse insights(String reportId) {
        return compute(reportId, expenseRepository.findExpenseDataByReportId(reportId));
    }

    static ReportInsightsResponse compute(String reportId, List<ExpenseData> expenses) {
        BigDecimal total = sum(expenses);
        List<Row> rows = expenses.stream().map(Row::of).toList();
        List<Row> dated = rows.stream().filter(r -> r.date != null).toList();

        Period period = null;
        if (!dated.isEmpty()) {
            LocalDate first = dated.stream().map(Row::date).min(Comparator.naturalOrder()).orElseThrow();
            LocalDate last = dated.stream().map(Row::date).max(Comparator.naturalOrder()).orElseThrow();
            period = new Period(first, last, (int) ChronoUnit.DAYS.between(first, last) + 1);
        }

        List<CategoryShare> categories = categoryShares(rows, total);
        // "?" is the classifier's "unknown" marker; every other category can lead.
        CategoryShare top = total.signum() <= 0 ? null
            : categories.stream().filter(c -> !"?".equals(c.category())).findFirst().orElse(null);

        return new ReportInsightsResponse(
            reportId,
            total,
            expenses.size(),
            period,
            categories,
            top,
            weekRhythm(dated, period),
            smallPurchases(rows, total),
            regulars(rows),
            biggest(expenses),
            priciestDay(dated),
            busiestDay(dated),
            spending(dated, period)
        );
    }

    /** Category key shared with the clients: trimmed, blank folded into "Outros / Transferências". */
    public static String categoryKey(String category) {
        String trimmed = category == null ? "" : category.strip();
        return trimmed.isEmpty() ? FALLBACK_CATEGORY : trimmed;
    }

    /**
     * A statement name reduced to what identifies the merchant, so variants of the same place group
     * together: "UBER UBER TRIP 123" and "UBER TRIP" both become "UBER TRIP". Letters only, repeated
     * words collapsed, cut after two meaningful words (connectors such as "DE" are kept but not
     * counted: "PAO DE ACUCAR"). A name with no letters keys as itself.
     */
    public static String merchantKey(String name) {
        if (name == null) return "";
        String folded = Normalizer.normalize(name.toUpperCase(PT_BR), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        List<String> words = new ArrayList<>();
        int meaningful = 0;
        for (String word : folded.split("[^\\p{L}]+")) {
            if (word.codePointCount(0, word.length()) <= 1) continue;
            if (!words.isEmpty() && words.getLast().equals(word)) continue;
            words.add(word);
            if (!CONNECTORS.contains(word)) meaningful++;
            if (meaningful == 2) break;
        }
        while (!words.isEmpty() && CONNECTORS.contains(words.getLast())) words.removeLast();
        return words.isEmpty() ? name : String.join(" ", words);
    }

    /** "PAO DE ACUCAR" -> "Pao De Acucar", the display name the iOS app used for regulars. */
    static String displayName(String key) {
        StringBuilder out = new StringBuilder();
        for (String word : key.toLowerCase(PT_BR).split(" ")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.appendCodePoint(Character.toTitleCase(word.codePointAt(0)));
            out.append(word.substring(Character.charCount(word.codePointAt(0))));
        }
        return out.toString();
    }

    private static List<CategoryShare> categoryShares(List<Row> rows, BigDecimal total) {
        Map<String, BigDecimal> totals = new LinkedHashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (Row row : rows) {
            totals.merge(row.category, row.amount, BigDecimal::add);
            counts.merge(row.category, 1, Integer::sum);
        }
        return totals.entrySet().stream()
            .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
            .map(e -> new CategoryShare(e.getKey(), e.getValue(), counts.get(e.getKey()), share(e.getValue(), total)))
            .toList();
    }

    private static WeekRhythm weekRhythm(List<Row> dated, Period period) {
        if (period == null || period.dayCount() < 7) return null;
        int[] occurrences = new int[7];
        for (LocalDate day = period.start(); !day.isAfter(period.end()); day = day.plusDays(1)) {
            occurrences[weekdayIndex(day)]++;
        }
        BigDecimal[] sums = new BigDecimal[7];
        java.util.Arrays.fill(sums, BigDecimal.ZERO);
        for (Row row : dated) sums[weekdayIndex(row.date)] = sums[weekdayIndex(row.date)].add(row.amount);
        List<BigDecimal> averages = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            averages.add(occurrences[i] == 0 ? BigDecimal.ZERO
                : sums[i].divide(BigDecimal.valueOf(occurrences[i]), 2, RoundingMode.HALF_UP));
        }
        int peak = 0;
        for (int i = 1; i < 7; i++) if (averages.get(i).compareTo(averages.get(peak)) > 0) peak = i;
        if (averages.get(peak).signum() <= 0) return null;
        int quiet = -1;
        for (int i = 0; i < 7; i++) {
            if (occurrences[i] == 0) continue;
            if (quiet < 0 || averages.get(i).compareTo(averages.get(quiet)) < 0) quiet = i;
        }
        return new WeekRhythm(averages, peak, quiet);
    }

    private static SmallPurchases smallPurchases(List<Row> rows, BigDecimal total) {
        List<Row> small = rows.stream()
            .filter(r -> r.amount.signum() > 0 && r.amount.compareTo(SMALL_PURCHASE_THRESHOLD) < 0)
            .toList();
        if (small.size() < 3 || total.signum() <= 0) return null;
        BigDecimal smallTotal = small.stream().map(Row::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, Integer> byCategory = new LinkedHashMap<>();
        for (Row row : small) byCategory.merge(row.category, 1, Integer::sum);
        String category = byCategory.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
        return new SmallPurchases(SMALL_PURCHASE_THRESHOLD, small.size(), smallTotal, share(smallTotal, total), category);
    }

    private static List<Regular> regulars(List<Row> rows) {
        Map<String, List<Row>> byMerchant = new LinkedHashMap<>();
        for (Row row : rows) byMerchant.computeIfAbsent(merchantKey(row.name), k -> new ArrayList<>()).add(row);
        List<Regular> found = new ArrayList<>();
        byMerchant.forEach((key, group) -> {
            if (key.isEmpty() || group.size() < 2) return;
            Map<String, Integer> categories = new LinkedHashMap<>();
            for (Row row : group) categories.merge(row.category, 1, Integer::sum);
            String category = categories.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
            found.add(new Regular(displayName(key), key, category, group.size(),
                group.stream().map(Row::amount).reduce(BigDecimal.ZERO, BigDecimal::add),
                group.stream().map(Row::id).toList()));
        });
        found.sort(Comparator.comparingInt(Regular::visits).reversed()
            .thenComparing(Regular::total, Comparator.reverseOrder())
            .thenComparing(Regular::merchantKey));
        return found.stream().limit(MAX_REGULARS).toList();
    }

    private static ExpenseResponse biggest(List<ExpenseData> expenses) {
        return expenses.stream()
            .max(Comparator.comparing(ExpenseData::amount).thenComparing(e -> -e.expenseId()))
            .map(e -> new ExpenseResponse(e.expenseId(), e.expenseName(), e.amount(), parse(e.date()),
                e.category(), e.categorySource(), e.source()))
            .orElse(null);
    }

    private static Day priciestDay(List<Row> dated) {
        return days(dated).stream()
            .max(Comparator.comparing(Day::total).thenComparingInt(Day::count).thenComparing(Day::date, Comparator.reverseOrder()))
            .orElse(null);
    }

    private static Day busiestDay(List<Row> dated) {
        return days(dated).stream()
            .max(Comparator.comparingInt(Day::count).thenComparing(Day::total).thenComparing(Day::date, Comparator.reverseOrder()))
            .orElse(null);
    }

    private static List<Day> days(List<Row> dated) {
        Map<LocalDate, List<Row>> byDay = new TreeMap<>();
        for (Row row : dated) byDay.computeIfAbsent(row.date, k -> new ArrayList<>()).add(row);
        return byDay.entrySet().stream()
            .map(e -> new Day(e.getKey(), e.getValue().stream().map(Row::amount).reduce(BigDecimal.ZERO, BigDecimal::add),
                e.getValue().size()))
            .toList();
    }

    private static Spending spending(List<Row> dated, Period period) {
        boolean daily = period == null || period.dayCount() - 1 <= MAX_DAILY_SPAN;
        Map<String, BigDecimal> categoryTotals = new HashMap<>();
        for (Row row : dated) categoryTotals.merge(row.category, row.amount, BigDecimal::add);
        List<String> order = categoryTotals.entrySet().stream()
            .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
            .map(Map.Entry::getKey).toList();

        Map<LocalDate, List<Row>> byStart = new TreeMap<>();
        for (Row row : dated) {
            LocalDate start = daily ? row.date : row.date.minusDays(weekdayIndex(row.date));
            byStart.computeIfAbsent(start, k -> new ArrayList<>()).add(row);
        }
        List<SpendingPeriod> periods = new ArrayList<>();
        byStart.forEach((start, group) -> {
            Map<String, BigDecimal> slices = new HashMap<>();
            for (Row row : group) slices.merge(row.category, row.amount, BigDecimal::add);
            List<Slice> ordered = order.stream().filter(slices::containsKey).map(c -> new Slice(c, slices.get(c))).toList();
            periods.add(new SpendingPeriod(start, group.stream().map(Row::amount).reduce(BigDecimal.ZERO, BigDecimal::add),
                group.size(), ordered));
        });
        return new Spending(daily ? "DAY" : "WEEK", order, periods);
    }

    /** Sunday = 0 ... Saturday = 6. */
    private static int weekdayIndex(LocalDate date) {
        return date.getDayOfWeek().getValue() % 7;
    }

    private static double share(BigDecimal part, BigDecimal total) {
        if (total.signum() <= 0) return 0;
        return part.divide(total, 4, RoundingMode.HALF_UP).doubleValue();
    }

    private static BigDecimal sum(List<ExpenseData> expenses) {
        return expenses.stream().map(ExpenseData::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static LocalDate parse(String date) {
        if (date == null) return null;
        try {
            return LocalDate.parse(date, STORED_DATE);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private record Row(Long id, String name, BigDecimal amount, LocalDate date, String category) {
        static Row of(ExpenseData e) {
            return new Row(e.expenseId(), e.expenseName() == null ? "" : e.expenseName(),
                e.amount() == null ? BigDecimal.ZERO : e.amount(), parse(e.date()), categoryKey(e.category()));
        }
    }
}
