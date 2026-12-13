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
