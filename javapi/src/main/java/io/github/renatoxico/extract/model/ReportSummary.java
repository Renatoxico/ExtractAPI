package io.github.renatoxico.extract.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * One line of the report history. The first four fields come straight from the database; the rest
 * (period, banks, document types, confidence) are filled in afterwards and are empty for reports
 * read before the parser recorded them.
 */
public record ReportSummary(
    String reportId,
    Instant createdAt,
    BigDecimal total,
    Long countExpenses,
    LocalDate periodStart,
    LocalDate periodEnd,
    List<String> banks,
    List<String> documentTypes,
    String confidence
) {
    public ReportSummary(String reportId, Instant createdAt, BigDecimal total, Long countExpenses) {
        this(reportId, createdAt, total, countExpenses, null, null, List.of(), List.of(), "UNKNOWN");
    }
}
