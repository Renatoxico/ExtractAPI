package io.github.renatoxico.extract.api.v2;

import java.math.BigDecimal;
import java.util.List;

/**
 * How far a report's extraction can be trusted. {@code confidence} is the weakest document's level:
 * HIGH means every document's own total/balance matched the extracted rows to the cent.
 */
public record ParsingQualityResponse(
    String reportId,
    String confidence,
    List<DocumentQuality> documents,
    List<Long> reviewExpenseIds
) {
    public record DocumentQuality(
        String bank,
        String documentType,
        String confidence,
        int confidenceScore,
        String reconciliationStatus,
        BigDecimal statedTotal,
        BigDecimal extractedTotal,
        int transactionCount,
        int reviewCount,
        List<String> warnings
    ) {}
}
