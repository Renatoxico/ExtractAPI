package io.github.renatoxico.extract.api.v2;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A report in the history list. {@code periodStart}/{@code periodEnd} are the first and last expense
 * dates (null when the report has none); {@code banks} and {@code documentTypes} use the parser's
 * codes (SANTANDER, FATURA...) and are empty, with confidence UNKNOWN, for older reports.
 */
public record ReportSummaryResponse(
    String reportId,
    Instant createdAt,
    BigDecimal total,
    Long countExpenses,
    LocalDate periodStart,
    LocalDate periodEnd,
    List<String> banks,
    List<String> documentTypes,
    String confidence
) {}
