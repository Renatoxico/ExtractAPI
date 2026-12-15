package io.github.renatoxico.extract.service;

import io.github.renatoxico.extract.api.v2.ReportInsightsResponse;
import io.github.renatoxico.extract.model.ExpenseData;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReportInsightsServiceTest {

    private static ExpenseData row(long id, String name, String amount, String date, String category) {
        return new ExpenseData(id, name, new BigDecimal(amount), date, category);
    }

    @Test
    void merchantKeyMatchesTheIosRule() {
        assertThat(ReportInsightsService.merchantKey("UBER UBER TRIP 123")).isEqualTo("UBER TRIP");
        assertThat(ReportInsightsService.merchantKey("UBER TRIP")).isEqualTo("UBER TRIP");
        assertThat(ReportInsightsService.merchantKey("Pão de Açúcar 1234")).isEqualTo("PAO DE ACUCAR");
        assertThat(ReportInsightsService.merchantKey("IFOOD *RESTAURANTE SABOR")).isEqualTo("IFOOD RESTAURANTE");
        assertThat(ReportInsightsService.merchantKey("Posto de")).isEqualTo("POSTO");
        assertThat(ReportInsightsService.merchantKey("12345")).isEqualTo("12345");
        assertThat(ReportInsightsService.displayName("PAO DE ACUCAR")).isEqualTo("Pao De Acucar");
    }

    @Test
    void emptyReportHasNoInsights() {
        ReportInsightsResponse insights = ReportInsightsService.compute("r", List.of());

        assertThat(insights.total()).isEqualByComparingTo("0");
        assertThat(insights.count()).isZero();
        assertThat(insights.period()).isNull();
        assertThat(insights.topCategory()).isNull();
        assertThat(insights.weekRhythm()).isNull();
        assertThat(insights.smallPurchases()).isNull();
        assertThat(insights.regulars()).isEmpty();
        assertThat(insights.biggest()).isNull();
        assertThat(insights.spending().periods()).isEmpty();
    }

    @Test
    void computesSharesRhythmSmallPurchasesRegularsAndRecords() {
        // 2025-03-02 is a Sunday; the report covers two full weeks.
        List<ExpenseData> rows = List.of(
            row(1, "IFOOD *PIZZA", "40.00", "02/03/2025", "Restaurante / Lanches"),
            row(2, "IFOOD *SUSHI", "30.00", "07/03/2025", "Restaurante / Lanches"),
            row(3, "IFOOD *PIZZA", "20.00", "14/03/2025", "Restaurante / Lanches"),
            row(4, "ALUGUEL", "600.00", "05/03/2025", "Moradia / Contas"),
            row(5, "PAO DE ACUCAR 12", "110.00", "14/03/2025", "Supermercado"),
            row(6, "Pão de Açúcar 99", "90.00", "15/03/2025", "Supermercado"),
            row(7, "PIX ENVIADO", "10.00", "15/03/2025", null)
        );

        ReportInsightsResponse insights = ReportInsightsService.compute("r", rows);

        assertThat(insights.total()).isEqualByComparingTo("900.00");
        assertThat(insights.count()).isEqualTo(7);
        assertThat(insights.period()).isEqualTo(new ReportInsightsResponse.Period(
            LocalDate.of(2025, 3, 2), LocalDate.of(2025, 3, 15), 14));

        assertThat(insights.categories()).extracting(ReportInsightsResponse.CategoryShare::category)
            .containsExactly("Moradia / Contas", "Supermercado", "Restaurante / Lanches", "Outros / Transferências");
        assertThat(insights.topCategory().category()).isEqualTo("Moradia / Contas");
        assertThat(insights.topCategory().share()).isEqualTo(0.6667);

        // Sunday: 40 over two Sundays; Wednesday: 600 over two; Friday: 30 + 20 + 110 over two; Saturday: 100 over two.
        ReportInsightsResponse.WeekRhythm rhythm = insights.weekRhythm();
        assertThat(rhythm.averages()).containsExactly(
            new BigDecimal("20.00"), new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("300.00"),
            new BigDecimal("0.00"), new BigDecimal("80.00"), new BigDecimal("50.00"));
        assertThat(rhythm.peak()).isEqualTo(3);
        assertThat(rhythm.quiet()).isEqualTo(1);

        ReportInsightsResponse.SmallPurchases small = insights.smallPurchases();
        assertThat(small.count()).isEqualTo(4);
        assertThat(small.total()).isEqualByComparingTo("100.00");
        assertThat(small.category()).isEqualTo("Restaurante / Lanches");

        assertThat(insights.regulars()).extracting(ReportInsightsResponse.Regular::merchantKey)
            .containsExactly("PAO DE ACUCAR", "IFOOD PIZZA");
        ReportInsightsResponse.Regular market = insights.regulars().getFirst();
        assertThat(market.name()).isEqualTo("Pao De Acucar");
        assertThat(market.visits()).isEqualTo(2);
        assertThat(market.total()).isEqualByComparingTo("200.00");
        assertThat(market.expenseIds()).containsExactly(5L, 6L);

        assertThat(insights.biggest().expenseId()).isEqualTo(4L);
        assertThat(insights.biggest().date()).isEqualTo(LocalDate.of(2025, 3, 5));
        assertThat(insights.priciestDay().date()).isEqualTo(LocalDate.of(2025, 3, 5));
        assertThat(insights.busiestDay().date()).isEqualTo(LocalDate.of(2025, 3, 14));
        assertThat(insights.busiestDay().count()).isEqualTo(2);

        assertThat(insights.spending().granularity()).isEqualTo("DAY");
        assertThat(insights.spending().categories().getFirst()).isEqualTo("Moradia / Contas");
        ReportInsightsResponse.SpendingPeriod friday = insights.spending().periods().stream()
            .filter(p -> p.start().equals(LocalDate.of(2025, 3, 14))).findFirst().orElseThrow();
        assertThat(friday.total()).isEqualByComparingTo("130.00");
        assertThat(friday.slices()).extracting(ReportInsightsResponse.Slice::category)
            .containsExactly("Supermercado", "Restaurante / Lanches");
    }

    @Test
    void longReportsGroupSpendingBySundayWeeks() {
        List<ExpenseData> rows = new ArrayList<>();
        rows.add(row(1, "A", "10.00", "05/03/2025", "Supermercado"));   // Wednesday, week of 02/03
        rows.add(row(2, "B", "20.00", "08/03/2025", "Supermercado"));   // Saturday, same week
        rows.add(row(3, "C", "30.00", "20/04/2025", "Supermercado"));   // Sunday, starts its own week

        ReportInsightsResponse.Spending spending = ReportInsightsService.compute("r", rows).spending();

        assertThat(spending.granularity()).isEqualTo("WEEK");
        assertThat(spending.periods()).extracting(ReportInsightsResponse.SpendingPeriod::start)
            .containsExactly(LocalDate.of(2025, 3, 2), LocalDate.of(2025, 4, 20));
        assertThat(spending.periods().getFirst().total()).isEqualByComparingTo("30.00");
    }

    @Test
    void shortReportsHaveNoWeekRhythmAndFewSmallPurchasesAreSkipped() {
        ReportInsightsResponse insights = ReportInsightsService.compute("r", List.of(
            row(1, "A", "10.00", "05/03/2025", "Supermercado"),
            row(2, "B", "20.00", "06/03/2025", "Supermercado"),
            row(3, "C", "80.00", "invalid", "Supermercado")));

        assertThat(insights.weekRhythm()).isNull();
        assertThat(insights.smallPurchases()).isNull();
        assertThat(insights.period().dayCount()).isEqualTo(2);
        assertThat(insights.biggest().expenseId()).isEqualTo(3L);
        assertThat(insights.biggest().date()).isNull();
    }
}
