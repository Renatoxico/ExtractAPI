package io.github.renatoxico.extract.parser;

import java.util.List;

/**
 * Issuers the parser knows by name. Detection only uses issuer markers (legal names,
 * CNPJ roots, product names), never merchant-like words, so a purchase at
 * "BRADESCO SEGUROS" on a Nubank bill cannot outvote the Nubank header.
 */
public enum Bank {
    NUBANK("Nubank", List.of("18.236.120", "nu pagamentos", "nu financeira"), List.of("nubank")),
    ITAU("Itaú", List.of("60.701.190", "17.192.451", "itau unibanco", "itaucard"), List.of("itau", "personnalite", "uniclass")),
    BRADESCO("Bradesco", List.of("60.746.948", "banco bradesco", "bradescard"), List.of("bradesco")),
    BANCO_DO_BRASIL("Banco do Brasil", List.of("00.000.000", "banco do brasil", "ouvidoria bb"), List.of("ourocard", "bb rf", "sac bb")),
    CAIXA("Caixa", List.of("00.360.305", "caixa economica federal"), List.of("caixa tem", "cef")),
    SANTANDER("Santander", List.of("90.400.888", "banco santander"), List.of("santander")),
    INTER("Inter", List.of("00.416.968", "banco inter", "inter&co"), List.of("bancointer", "inter pag")),
    C6("C6 Bank", List.of("31.872.495", "banco c6", "c6 bank"), List.of("c6 carbon", "c6 consig")),
    UNKNOWN("Desconhecido", List.of(), List.of());

    private final String displayName;
    private final List<String> strongMarkers;
    private final List<String> weakMarkers;

    Bank(String displayName, List<String> strongMarkers, List<String> weakMarkers) {
        this.displayName = displayName;
        this.strongMarkers = strongMarkers;
        this.weakMarkers = weakMarkers;
    }

    public String displayName() {
        return displayName;
    }

    /** @param normalized text already lower-cased and accent-free (see {@link Text#normalize}). */
    public static Bank detect(String normalized) {
        Bank best = UNKNOWN;
        int bestScore = 0;
        boolean tie = false;
        for (Bank bank : values()) {
            int score = 0;
            for (String marker : bank.strongMarkers) if (Text.containsWord(normalized, marker)) score += 3;
            for (String marker : bank.weakMarkers) if (Text.containsWord(normalized, marker)) score += 1;
            if (score > bestScore) {
                best = bank;
                bestScore = score;
                tie = false;
            } else if (score == bestScore && score > 0) {
                tie = true;
            }
        }
        return tie || bestScore < 2 ? UNKNOWN : best;
    }
}
