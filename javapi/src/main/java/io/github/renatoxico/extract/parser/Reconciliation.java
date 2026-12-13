package io.github.renatoxico.extract.parser;

import java.math.BigDecimal;

/**
 * Cross-check of the extracted rows against figures the document states about itself: the bill
 * total for a fatura, opening/closing balances for an extrato.
 */
public record Reconciliation(Status status, BigDecimal expected, BigDecimal computed) {
    public enum Status {
        /** The document's own total/balance agrees with the extracted rows to the cent. */
        MATCH,
        /** The document states a total/balance and the rows do not add up to it. */
        MISMATCH,
        /** The document states nothing we could check against. */
        UNAVAILABLE
    }

    static Reconciliation unavailable() {
        return new Reconciliation(Status.UNAVAILABLE, null, null);
    }
}
