package io.github.renatoxico.extract.api.v2;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Plain-language highlights of a report, computed once on the server so the web and the iOS app
 * show the same numbers. Every amount is in reais; shares are fractions of {@code total} (0 to 1).
 * Blank categories count as "Outros / Transferências", the same rule the clients use.
 */
public record ReportInsightsResponse(
    String reportId,
    BigDecimal total,
    int count,
    Period period,
    List<CategoryShare> categories,
    CategoryShare topCategory,
    WeekRhythm weekRhythm,
    SmallPurchases smallPurchases,
    List<Regular> regulars,
    ExpenseResponse biggest,
    Day priciestDay,
    Day busiestDay,
    Spending spending
) {
    /** First and last expense dates, and how many calendar days that spans (both ends included). */
    public record Period(LocalDate start, LocalDate end, int dayCount) {}

    public record CategoryShare(String category, BigDecimal total, int count, double share) {}

    /**
     * Average spent per weekday, Sunday first (index 0) to Saturday (6), counting how often each
     * weekday falls in the period. {@code peak} and {@code quiet} index into {@code averages}.
     * Only present when the period covers at least a week.
     */
    public record WeekRhythm(List<BigDecimal> averages, int peak, int quiet) {}

    /** Everything under {@code threshold}: the small stuff that is easy to miss. */
    public record SmallPurchases(BigDecimal threshold, int count, BigDecimal total, double share, String category) {}

    /**
     * A merchant bought from at least twice; statement spellings of the same place are merged by
     * {@code merchantKey} (letters only, repeats collapsed, first two meaningful words).
     */
    public record Regular(String name, String merchantKey, String category, int visits, BigDecimal total,
                          List<Long> expenseIds) {}

    public record Day(LocalDate date, BigDecimal total, int count) {}

    /**
     * Spending over time: days when the period is up to 35 days, weeks (starting Sunday) beyond that.
     * {@code categories} is every category, biggest first, for a stable stacking order.
     */
    public record Spending(String granularity, List<String> categories, List<SpendingPeriod> periods) {}

    public record SpendingPeriod(LocalDate start, BigDecimal total, int count, List<Slice> slices) {}

    public record Slice(String category, BigDecimal total) {}
}
