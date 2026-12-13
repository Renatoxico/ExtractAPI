package io.github.renatoxico.extract.parser;

import java.math.BigDecimal;
import java.util.List;

/**
 * Everything the parser concluded about one document. {@link #transactions()} holds only what counts
 * as spending (purchases, fees, debits; refunds as negatives). Warnings are stable codes, never
 * source text, so they are safe to store and log.
 */
public record ParseResult(
    Bank bank,
    DocumentType documentType,
    List<ParsedTransaction> transactions,
    Reconciliation reconciliation,
    int confidenceScore,
    Confidence confidence,
    List<String> warnings,
    BigDecimal ignoredIncome,
    int ignoredPayments
) {
    public enum Confidence { HIGH, MEDIUM, LOW }

    public long reviewCount() {
        return transactions.stream().filter(ParsedTransaction::needsReview).count();
    }

    public BigDecimal extractedTotal() {
        return transactions.stream().map(ParsedTransaction::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
