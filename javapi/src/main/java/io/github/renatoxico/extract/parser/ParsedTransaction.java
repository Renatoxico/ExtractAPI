package io.github.renatoxico.extract.parser;

import java.math.BigDecimal;
import java.util.List;

/**
 * One spending row. {@code date} is dd/MM/yyyy when the year could be inferred from the document,
 * otherwise dd/MM. {@code amount} is positive for money spent and negative for refunds/credits.
 */
public record ParsedTransaction(
    String date,
    String description,
    BigDecimal amount,
    Kind kind,
    List<String> reviewReasons
) {
    public enum Kind { PURCHASE, FEE, REFUND, DEBIT }

    public boolean needsReview() {
        return !reviewReasons.isEmpty();
    }
}
