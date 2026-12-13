package io.github.renatoxico.extract.parser;

import java.util.regex.Pattern;

public enum DocumentType {
    /** Credit card bill: positive amounts are purchases, credits/refunds reduce spending. */
    FATURA,
    /** Bank account statement: only debits are spending; credits (salary, PIX received) are income. */
    EXTRATO,
    UNKNOWN;

    private static final Pattern[] FATURA_MARKERS = {
        Pattern.compile("\\bfatura\\b"), Pattern.compile("\\bvencimento\\b"),
        Pattern.compile("pagamento minimo"), Pattern.compile("limite (total|disponivel|de credito)"),
        Pattern.compile("cartao de credito"), Pattern.compile("melhor dia de compra"),
        Pattern.compile("total (desta|da) fatura"), Pattern.compile("lancamentos atuais"),
    };
    private static final Pattern[] EXTRATO_MARKERS = {
        Pattern.compile("\\bextrato\\b"), Pattern.compile("saldo anterior"), Pattern.compile("saldo do dia"),
        Pattern.compile("conta corrente"), Pattern.compile("\\bagencia\\b"), Pattern.compile("total de entradas"),
        Pattern.compile("total de saidas"), Pattern.compile("saldo (final|disponivel|em conta)"),
        Pattern.compile("s a l d o"), Pattern.compile("conta de pagamento"),
    };

    public static DocumentType detect(String normalized) {
        int fatura = score(normalized, FATURA_MARKERS);
        int extrato = score(normalized, EXTRATO_MARKERS);
        // A bill mentions "saldo anterior" and a statement may mention "fatura" (card payment),
        // so require a clear lead before committing to either reading.
        if (fatura >= 2 && fatura > extrato + 1) return FATURA;
        if (extrato >= 2 && extrato > fatura + 1) return EXTRATO;
        if (fatura >= 2 && extrato <= 1) return FATURA;
        if (extrato >= 2 && fatura <= 1) return EXTRATO;
        return UNKNOWN;
    }

    private static int score(String text, Pattern[] markers) {
        int score = 0;
        for (Pattern marker : markers) if (marker.matcher(text).find()) score++;
        return score;
    }
}
