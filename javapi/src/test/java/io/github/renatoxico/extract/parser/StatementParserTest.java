package io.github.renatoxico.extract.parser;

import io.github.renatoxico.extract.parser.Reconciliation.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class StatementParserTest {
    private final StatementParser parser = new StatementParser();

    private ParseResult parse(String text) {
        return parser.parse(text);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "15/03 LOJA 10,00|15/03/2025",
        "15/03/24 LOJA 10,00|15/03/2024",
        "15.03.2025 LOJA 10,00|15/03/2025",
        "15 MAR LOJA 10,00|15/03/2025",
        "15 mar. LOJA 10,00|15/03/2025",
        "15/MAR LOJA 10,00|15/03/2025",
        "15 de março LOJA 10,00|15/03/2025",
        "5 de Março de 2025 LOJA 10,00|05/03/2025",
        "20/12 LOJA 10,00|20/12/2024",
    })
    void readsNumericAndWrittenDatesAndInfersYearFromDueDate(String row, String expected) {
        ParseResult result = parse("Fatura\nVencimento 25/03/2025\n" + row);
        assertThat(result.transactions()).singleElement().satisfies(tx -> assertThat(tx.date()).isEqualTo(expected));
    }

    @Test
    void wordsThatLookLikeMonthsAreNotDates() {
        assertThat(parse("10 MAIS VENDIDOS 10,00\n3 OUTROS ITENS 5,00").transactions()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "R$ 1.234,56|1234.56",
        "R$1.234,56|1234.56",
        "1234,56|1234.56",
        "-R$ 50,00|-50.00",
        "R$ -50,00|-50.00",
        "50,00-|-50.00",
        "(50,00)|-50.00",
        "−50,00|-50.00",
    })
    void readsBrlAmountsAndCreditMarkersOnBills(String amount, String expected) {
        ParseResult result = parse("Fatura\n15/03/2025 LOJA EXEMPLO " + amount);
        assertThat(result.transactions()).singleElement().satisfies(tx -> assertThat(tx.amount()).isEqualByComparingTo(expected));
    }

    @Test
    void percentagesAndExchangeRatesAreNeverAmounts() {
        ParseResult result = parse("""
            Fatura
            15/03/2025 JUROS DO ROTATIVO 14,90% a.m.
            15/03/2025 COTACAO 5,8231
            16/03/2025 LOJA EXEMPLO 10,00
            """);
        assertThat(result.transactions()).extracting(ParsedTransaction::description).containsExactly("LOJA EXEMPLO");
    }

    @Test
    void internationalRowTakesBrlNotUsd() {
        ParseResult labelled = parse("Fatura\n15/03/2025 AMAZON USD 10,00 R$ 58,20");
        assertThat(labelled.transactions()).singleElement().satisfies(tx -> {
            assertThat(tx.amount()).isEqualByComparingTo("58.20");
            assertThat(tx.description()).isEqualTo("AMAZON");
        });
        ParseResult dollarFirst = parse("Fatura\n15/03/2025 AMAZON US$ 10,00 58,20");
        assertThat(dollarFirst.transactions().getFirst().amount()).isEqualByComparingTo("58.20");
    }

    @Test
    void santanderBrlAndUsdColumnsUseTheRateLineAndCountTheIof() {
        ParseResult result = parse("""
            Banco Santander (Brasil) S.A.
            Fatura de cartão de crédito
            Vencimento 10/08/2026
            Despesas R$ US$
            @ 02/07 DL *UBERRIDES 26,79
            @ 02/07 DL *UBERRIDES 21,79
            03/07 QMS520TECHNOLOGYINTLDA 22,24 4,04
            COTAÇÃO DOLAR R$ 5,5058
            IOF DESPESA NO EXTERIOR 0,78
            VALOR TOTAL 71,60 34,04
            """);
        assertThat(result.transactions()).extracting(ParsedTransaction::description).containsExactly(
            "DL *UBERRIDES", "DL *UBERRIDES", "QMS520TECHNOLOGYINTLDA", "IOF DESPESA NO EXTERIOR - QMS520TECHNOLOGYINTLDA");
        assertThat(result.transactions()).extracting(ParsedTransaction::amount)
            .usingElementComparator(java.math.BigDecimal::compareTo)
            .containsExactly(new java.math.BigDecimal("26.79"), new java.math.BigDecimal("21.79"),
                new java.math.BigDecimal("22.24"), new java.math.BigDecimal("0.78"));
        assertThat(result.transactions().get(3).kind()).isEqualTo(ParsedTransaction.Kind.FEE);
        assertThat(result.transactions().get(3).date()).isEqualTo("03/07/2026");
        assertThat(result.reconciliation().status()).isEqualTo(Status.MATCH);
        assertThat(result.transactions()).allSatisfy(tx -> assertThat(tx.reviewReasons()).isEmpty());
    }

    @Test
    void santanderIconColumnReadAsADigitStillStartsARowAndTheBillTotalWins() {
        // Layout of a real Santander bill (values invented): the "@" icon column comes out of PDF text
        // extraction as a lone digit, and the summary lists "(+)" parts before the bill's own total.
        ParseResult result = parse("""
            Banco Santander (Brasil) S.A.
            Fatura de cartão de crédito
            Vencimento 15/07/2026
            Pagamento e Demais Créditos
            Compra Data Descrição Parcela R$ US$
             09/06 PAGAMENTO DE FATURA-INTERNET -100,00
            Parcelamentos
            Compra Data Descrição Parcela R$ US$
            3 16/03 ACADEMIA EXEMPLO 04/06 119,90
            Despesas
            Compra Data Descrição Parcela R$ US$
             04/07 LOJA EXEMPLO 12,30
            2 06/07 DL *UBERRIDES 25,54
             12/06 SERVICO EXTERIOR 136,41 25,00
            COTAÇÃO DOLAR R$ 5,4563
            IOF DESPESA NO EXTERIOR 4,77
            VALOR TOTAL 298,92 25,00
            Resumo da Fatura
            Saldo Anterior 100,00
            (+) Total Despesas/Débitos no Brasil 162,51
            (+) Total Despesas/Débitos no Exterior 136,41 25,00
            (-) Total de pagamentos 100,00
            (=) Saldo Desta Fatura 298,92
            """);
        assertThat(result.transactions()).extracting(ParsedTransaction::description).containsExactly(
            "ACADEMIA EXEMPLO 04/06", "LOJA EXEMPLO", "DL *UBERRIDES", "SERVICO EXTERIOR",
            "IOF DESPESA NO EXTERIOR - SERVICO EXTERIOR");
        assertThat(result.reconciliation()).isEqualTo(new Reconciliation(Status.MATCH,
            new java.math.BigDecimal("298.92"), new java.math.BigDecimal("298.92")));
        assertThat(result.confidence()).isEqualTo(ParseResult.Confidence.HIGH);
    }

    @Test
    void summaryPartsAreNeverTheBillTotal() {
        ParseResult result = parse("Fatura\nVencimento 10/02/2025\n(+) Total Despesas no Brasil 10,00\n05/01 LOJA 10,00\n06/01 OUTRA 5,00");
        assertThat(result.reconciliation().status()).isEqualTo(Status.UNAVAILABLE);
    }

    @Test
    void usdColumnFirstIsAlsoResolvedByTheRate() {
        ParseResult result = parse("Fatura\n03/07/2026 LOJA EXTERIOR 4,04 22,24\nCotacao dolar R$ 5,5058\n04/07/2026 LOJA 10,00");
        assertThat(result.transactions().getFirst().amount()).isEqualByComparingTo("22.24");
    }

    @Test
    void iofLineWithoutAForeignPurchaseAboveIsNotGuessed() {
        ParseResult result = parse("Fatura\n03/07/2026 LOJA 10,00\nIOF DESPESA NO EXTERIOR 0,78");
        assertThat(result.transactions()).extracting(ParsedTransaction::description).containsExactly("LOJA");
    }

    @Test
    void foreignOnlyRowWithoutBrlIsReportedNotGuessed() {
        ParseResult result = parse("Fatura\n15/03/2025 AMAZON USD 10,00\n16/03/2025 LOJA 5,00");
        assertThat(result.transactions()).extracting(ParsedTransaction::description).containsExactly("LOJA");
        assertThat(result.warnings()).contains("FOREIGN_WITHOUT_BRL_VALUE");
    }

    @Test
    void twoColumnLineSplitsButInstallmentDoesNot() {
        ParseResult result = parse("Fatura\nVencimento 10/02/2025\n10/01 LOJA PARC 03/10 1234,56 11/01 OUTRA 20,00");
        assertThat(result.transactions()).extracting(ParsedTransaction::description).containsExactly("LOJA PARC 03/10", "OUTRA");
        assertThat(result.transactions()).extracting(ParsedTransaction::date).containsExactly("10/01/2025", "11/01/2025");
    }

    @Test
    void wrappedDescriptionIsJoined() {
        ParseResult result = parse("Fatura\n15/03/2025 RESTAURANTE COM NOME\nMUITO LONGO 45,90");
        assertThat(result.transactions()).singleElement().satisfies(tx -> {
            assertThat(tx.description()).isEqualTo("RESTAURANTE COM NOME MUITO LONGO");
            assertThat(tx.amount()).isEqualByComparingTo("45.90");
        });
    }

    @Test
    void billPaymentsAreNotSpendingButRefundsReduceIt() {
        ParseResult result = parse("""
            Fatura do cartão
            Vencimento 10/02/2025
            Total desta fatura 80,00
            05/01 PAGAMENTO EFETUADO -500,00
            06/01 LOJA 100,00
            07/01 ESTORNO LOJA -20,00
            """);
        assertThat(result.transactions()).extracting(ParsedTransaction::kind)
            .containsExactly(ParsedTransaction.Kind.PURCHASE, ParsedTransaction.Kind.REFUND);
        assertThat(result.extractedTotal()).isEqualByComparingTo("80.00");
        assertThat(result.ignoredPayments()).isEqualTo(1);
        assertThat(result.reconciliation().status()).isEqualTo(Status.MATCH);
        assertThat(result.confidence()).isEqualTo(ParseResult.Confidence.HIGH);
    }

    @Test
    void merchantsNamedFaturaOrSaldoAreKeptWhenTheyAreRealPurchases() {
        ParseResult result = parse("Extrato conta corrente\nSaldo anterior 100,00\n05/01/2025 PAGAMENTO FATURA CARTAO -60,00\nSaldo do dia 40,00");
        assertThat(result.transactions()).singleElement().satisfies(tx -> assertThat(tx.amount()).isEqualByComparingTo("60.00"));
        assertThat(result.reconciliation().status()).isEqualTo(Status.MATCH);
    }

    @Test
    void futureInstallmentsAreNotCounted() {
        ParseResult result = parse("""
            Fatura
            Vencimento 10/02/2025
            Total desta fatura 100,00
            05/01 LOJA 01/03 100,00
            Compras parceladas - próximas faturas
            05/01 LOJA 02/03 100,00
            05/01 LOJA 03/03 100,00
            """);
        assertThat(result.transactions()).hasSize(1);
        assertThat(result.reconciliation().status()).isEqualTo(Status.MATCH);
    }

    @Test
    void totalThatDoesNotAddUpIsFlaggedLow() {
        ParseResult result = parse("Fatura do cartão\nVencimento 10/02/2025\nTotal desta fatura 500,00\n05/01 LOJA 100,00");
        assertThat(result.reconciliation()).isEqualTo(new Reconciliation(Status.MISMATCH, new java.math.BigDecimal("500.00"), new java.math.BigDecimal("100.00")));
        assertThat(result.confidence()).isEqualTo(ParseResult.Confidence.LOW);
        assertThat(result.warnings()).contains("TOTAL_MISMATCH");
    }

    @Test
    void billWithPreviousBalanceAndPaymentReconciles() {
        ParseResult result = parse("""
            Fatura do cartão
            Vencimento 10/02/2025
            Saldo anterior 300,00
            Total a pagar 450,00
            05/01 LOJA 150,00
            """);
        assertThat(result.reconciliation().status()).isEqualTo(Status.MATCH);
    }

    @Test
    void accountCreditsAreIncomeNotSpending() {
        ParseResult result = parse("""
            Extrato conta corrente
            Saldo anterior 1.000,00
            02/01/2025 SALARIO EMPRESA +5.000,00
            02/01/2025 PIX RECEBIDO FULANO 200,00 C
            03/01/2025 PIX ENVIADO MERCADO 150,00 D
            03/01/2025 SALDO DO DIA 6.050,00
            """);
        assertThat(result.transactions()).extracting(ParsedTransaction::description).containsExactly("PIX ENVIADO MERCADO");
        assertThat(result.ignoredIncome()).isEqualByComparingTo("5200.00");
        assertThat(result.reconciliation().status()).isEqualTo(Status.MATCH);
    }

    @Test
    void runningBalanceDecidesDirectionOfUnsignedRows() {
        // Crédito/Débito columns flattened by the PDF text layer: the amount alone has no sign.
        ParseResult result = parse("""
            Extrato
            Data Histórico Crédito Débito Saldo
            02/01/2025 SALDO ANTERIOR 1.000,00
            02/01/2025 TRANSFERENCIA EMPRESA 300,00 1.300,00
            03/01/2025 DEPOSITO ESTRANHO 50,00 1.250,00
            """);
        assertThat(result.transactions()).singleElement().satisfies(tx -> {
            assertThat(tx.description()).isEqualTo("DEPOSITO ESTRANHO");
            assertThat(tx.amount()).isEqualByComparingTo("50.00");
            assertThat(tx.needsReview()).isFalse();
        });
        assertThat(result.ignoredIncome()).isEqualByComparingTo("300.00");
        assertThat(result.reconciliation().status()).isEqualTo(Status.MATCH);
    }

    @Test
    void unsignedRowsWithoutBalancesAreFlaggedForReview() {
        ParseResult result = parse("Extrato conta corrente agência 1234\n02/01/2025 TRANSFERENCIA FULANO 300,00\n03/01/2025 MERCADO 50,00");
        assertThat(result.transactions()).allSatisfy(tx -> assertThat(tx.reviewReasons()).contains("DIRECTION_GUESSED"));
        assertThat(result.confidence()).isNotEqualTo(ParseResult.Confidence.HIGH);
    }

    @Test
    void balanceThatDoesNotAddUpIsMismatch() {
        ParseResult result = parse("Extrato conta corrente\nSaldo anterior 100,00\n02/01/2025 MERCADO -30,00\nSaldo do dia 10,00");
        assertThat(result.reconciliation().status()).isEqualTo(Status.MISMATCH);
        assertThat(result.confidence()).isEqualTo(ParseResult.Confidence.LOW);
        assertThat(result.transactions()).allSatisfy(tx -> assertThat(tx.reviewReasons()).contains("BALANCE_MISMATCH"));
    }

    @Test
    void investmentMovesAreNeitherSpendingNorIncome() {
        ParseResult result = parse("Extrato conta corrente\nSaldo anterior 100,00\n02/01/2025 APLICACAO CDB -50,00\n02/01/2025 MERCADO -10,00\nSaldo do dia 40,00");
        assertThat(result.transactions()).extracting(ParsedTransaction::description).containsExactly("MERCADO");
        assertThat(result.ignoredIncome()).isZero();
        assertThat(result.warnings()).contains("INVESTMENT_MOVES_IGNORED");
    }

    @Test
    void unknownLayoutStillParsesButIsNeverHighConfidence() {
        ParseResult result = parse("15/03 MERCADO 10,00");
        assertThat(result.documentType()).isEqualTo(DocumentType.UNKNOWN);
        assertThat(result.transactions()).hasSize(1);
        assertThat(result.confidence()).isNotEqualTo(ParseResult.Confidence.HIGH);
        assertThat(result.warnings()).contains("DOCUMENT_TYPE_UNKNOWN", "BANK_UNKNOWN");
    }

    @Test
    void merchantNamesDoNotOutvoteTheIssuer() {
        ParseResult result = parse("Nu Pagamentos S.A.\nCNPJ 18.236.120/0001-58\nFatura\n05/01/2025 BRADESCO SEGUROS 10,00\n06/01/2025 SANTANDER LEASING 10,00");
        assertThat(result.bank()).isEqualTo(Bank.NUBANK);
    }

    @Test
    void warningsNeverContainSourceText() {
        ParseResult result = parse("Fatura\nVencimento 10/02/2025\nTotal desta fatura 1,00\n05/01 SEGREDO DO CLIENTE USD 10,00\n06/01 FULANO 5,00");
        assertThat(result.warnings()).allSatisfy(code -> assertThat(code).matches("[A-Z_]+"));
    }
}
