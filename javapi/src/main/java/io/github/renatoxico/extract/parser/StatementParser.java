package io.github.renatoxico.extract.parser;

import io.github.renatoxico.extract.parser.Lexer.Amount;
import io.github.renatoxico.extract.parser.Lexer.LeadDate;
import io.github.renatoxico.extract.parser.Lexer.Sign;
import io.github.renatoxico.extract.parser.ParsedTransaction.Kind;
import io.github.renatoxico.extract.parser.Reconciliation.Status;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Turns the text layer of a Brazilian credit card bill (fatura) or account statement (extrato) into
 * spending rows, and says how much it trusts the result.
 *
 * <p>Design rules, in order of importance:
 * <ol>
 *   <li>Never silently wrong: every document is cross-checked against the figures it states about
 *       itself (bill total, account balances). Rows the parser had to guess are flagged for review.</li>
 *   <li>A transaction row starts with a date. Amounts and dates in the middle of a line (installment
 *       "03/10", exchange rates, limits) never start a transaction.</li>
 *   <li>Money that is not spending is not counted: bill payments, account credits (salary, PIX
 *       received), investment moves, future installments and balances.</li>
 * </ol>
 *
 * <p>Stateless and thread-safe. Contains no logging: the input is sensitive.
 */
public final class StatementParser {
    private static final BigDecimal CENT = new BigDecimal("0.01");
    private static final int MAX_AMBIGUOUS_FOR_SEARCH = 14;

    // ---- Shared vocabulary (matched against normalized, accent-free, lower-case text) ----
    private static final Pattern SUMMARY_START = Pattern.compile(
        "^(saldo|s a l d o|sdo|total|subtotal|sub-total|pagamento minimo|valor minimo|limite|vencimento|"
        + "data de vencimento|fechamento|melhor dia|valor da fatura|fatura anterior|encargos do proximo|"
        + "juros do (rotativo|parcelamento)|taxa|cet\\b|cotacao|dolar de conversao)");
    private static final Pattern TOTAL_LABEL = Pattern.compile(
        "(total (desta|da) fatura|valor total|total a pagar|total da sua fatura|saldo (total|atual) da fatura|"
        + "total (dos )?lancamentos( atuais)?|valor da fatura|total de compras|total (das )?despesas|"
        + "total geral|total fatura|saldo desta fatura|^total\\b)");
    /** "(+) Total Despesas no Brasil 6.257,05" is one part of the bill, never the bill's total. */
    private static final Pattern SUMMARY_PART = Pattern.compile("^\\(?[+-]\\)");
    private static final Pattern PREVIOUS_BALANCE = Pattern.compile("(saldo anterior|fatura anterior|saldo da fatura anterior|total da fatura anterior)");
    private static final Pattern SUMMARY_PAYMENT = Pattern.compile("^(\\(-\\) )?(pagamentos?( efetuados?| recebidos?)?|pagamentos? e (demais )?creditos|creditos e pagamentos)\\b(?!.*minimo)");
    /** Exchange-rate lines ("Cotação: USD 1 = R$ 5,82") must never be mistaken for a converted value. */
    private static final Pattern RATE_LINE = Pattern.compile("(cotacao|taxa de cambio|dolar de conversao|\\b1 ?= ?r\\$|= ?r\\$)");
    /** The rate itself on a rate line: "COTAÇÃO DOLAR R$ 5,5058" -> 5,5058. */
    private static final Pattern RATE_VALUE = Pattern.compile("(\\d{1,3}),(\\d{2,6})(?!\\d)");
    /** Undated IOF line printed under an international purchase ("IOF DESPESA NO EXTERIOR 0,78"). */
    private static final Pattern IOF_LINE = Pattern.compile("^iof\\b");
    private static final BigDecimal RATE_TOLERANCE = new BigDecimal("0.05");
    /** Second line of an account-statement row (payer/payee, time of a PIX). */
    private static final Pattern COMPLEMENT_LINE = Pattern.compile("^(rem|des|favorecido|pagador|origem|destino|recebedor)\\b ?:");
    private static final Pattern TIME_PREFIX = Pattern.compile("^\\d{2}:\\d{2}(:\\d{2})?\\s*(\\d{6,}\\s*)?");
    private static final Pattern OFFER_NOISE = Pattern.compile("(parcel|juros|\\bcet\\b|% ?a\\.?m|rotativo|minimo|limite|simula)");

    /** Rows below these headers are not this period's spending, even when the header carries a figure. */
    private static final Pattern FUTURE_SECTION = Pattern.compile(
        "(proximas? faturas?|parcelas? (a vencer|futuras)|lancamentos futuros|compras parceladas - proximas|"
        + "agendamentos?|lancamentos agendados|proximos lancamentos)");
    private static final Pattern SKIP_SECTION = Pattern.compile(
        "(limites? de credito|limite disponivel|encargos (financeiros|contratuais|maximos)|parcelamento da fatura|"
        + "opcoes de (pagamento|parcelamento)|simulacao|parcele (sua|a) fatura|"
        + "programa de pontos|seus pontos)");
    private static final Pattern CREDIT_SECTION = Pattern.compile("^(pagamentos? e (demais )?creditos|creditos e estornos|estornos e creditos|creditos)\\b");
    private static final Pattern RESUME_SECTION = Pattern.compile(
        "(lancamentos|despesas|compras|transacoes|detalhamento|movimentac|cartao (final|virtual|adicional|titular)|"
        + "historico|extrato|nacionais|internacionais|produtos e servicos|^parcelamentos?$|^parcelas$)");

    private static final Pattern PAYMENT_DESC = Pattern.compile("^(pagamento|pagto|pgto)\\b");
    private static final Pattern PAYMENT_CONTEXT = Pattern.compile("(fatura|efetuad|recebid|obrigad|debito automatico|\\bem \\d|deb aut|conta)");
    private static final Pattern REFUND_DESC = Pattern.compile("(estorno|credito|reembolso|cashback|devolucao|desconto|ajuste a cred|cancelamento)");
    private static final Pattern FEE_DESC = Pattern.compile("(\\biof\\b|anuidade|juros|encargo|multa|tarifa|\\bmora\\b)");

    private static final Pattern BALANCE_DESC = Pattern.compile("^(saldo|s a l d o|sdo\\b|saldo do dia|saldo final|saldo anterior|saldo inicial)");
    private static final Pattern GROUP_CREDIT = Pattern.compile("^total de entradas\\b");
    private static final Pattern GROUP_DEBIT = Pattern.compile("^total de saidas\\b");
    private static final Pattern CREDIT_WORDS = Pattern.compile(
        "(recebid|recebimento|\\bcred\\b|credito|deposito|salario|proventos|rendimento|estorno|devolucao|"
        + "resgate|reembolso|\\bted rec|\\bdoc rec|pix rec|transf(erencia)? rec|entrada)");
    private static final Pattern INVESTMENT_WORDS = Pattern.compile(
        "(aplicacao|aplic\\b|aplic\\.|resgate|\\bcdb\\b|\\blci\\b|\\blca\\b|poupanca|rende facil|"
        + "bb rf|rf curto prazo|investimento|caixinha|porquinho|cofrinho|guardad|tesouro direto)");

    private static final Pattern MASKED_CARD = Pattern.compile("[•*xX.]{3,}\\s*\\d{4}");
    private static final Pattern LEADING_DOC = Pattern.compile("^\\d{4,}\\s+");
    private static final Pattern TRAILING_DOC = Pattern.compile("\\s+\\d{5,}$");
    private static final Pattern TRAILING_JUNK = Pattern.compile("(\\s*(R\\$|US\\$|U\\$|USD|EUR|€|[-:|]))+\\s*$");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");

    public ParseResult parse(String rawText) {
        String text = rawText == null ? "" : rawText.replace("\\n", "\n");
        List<Row> rows = rows(text);
        String normalized = Text.normalize(text);
        Bank bank = Bank.detect(normalized);
        DocumentType type = DocumentType.detect(normalized);
        LocalDate anchor = anchor(rows, type);

        Draft draft = switch (type) {
            case FATURA -> bestFatura(rows);
            case EXTRATO -> parseExtrato(rows);
            case UNKNOWN -> bestOfBoth(rows);
        };
        DocumentType effectiveType = type;
        if (type == DocumentType.UNKNOWN) draft.warnings.add("DOCUMENT_TYPE_UNKNOWN");
        if (bank == Bank.UNKNOWN) draft.warnings.add("BANK_UNKNOWN");
        if (anchor == null && draft.hasYearlessDates) draft.warnings.add("YEAR_NOT_FOUND");

        // A reconciled document proves every guess (converted foreign value, column choice, unsigned
        // credit) right: the rows add up to the bank's own figure to the cent.
        if (draft.reconciliation.status() == Status.MATCH) draft.spending.forEach(tx -> tx.reviewReasons.clear());
        List<ParsedTransaction> transactions = new ArrayList<>();
        for (Tx tx : draft.spending) {
            transactions.add(new ParsedTransaction(formatDate(tx.date, anchor), tx.description, tx.spendingAmount(),
                tx.kind, List.copyOf(tx.reviewReasons)));
        }
        int score = score(bank, effectiveType, draft.reconciliation, transactions);
        ParseResult.Confidence level = level(score, draft.reconciliation, transactions);
        return new ParseResult(bank, effectiveType, List.copyOf(transactions), draft.reconciliation, score, level,
            List.copyOf(draft.warnings), draft.ignoredIncome, draft.ignoredPayments);
    }

    // =====================================================================================
    // Rows
    // =====================================================================================

    private record Row(String raw, String norm, LeadDate date, List<Amount> amounts, String desc, String descNorm) {
        List<Amount> brl() {
            return amounts.stream().filter(a -> !a.foreign()).toList();
        }

        boolean hasForeign() {
            return amounts.stream().anyMatch(Amount::foreign);
        }

        boolean hasLetters() {
            return LETTER.matcher(desc).find();
        }
    }

    private static List<Row> rows(String text) {
        List<Row> rows = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String cleaned = Text.clean(line);
            if (cleaned.isEmpty()) continue;
            for (String part : splitMultiTransactionLine(cleaned)) rows.add(row(part));
        }
        return rows;
    }

    /** Two-column layouts put two transactions on one line: "10/01 LOJA 12,00 11/01 OUTRA 20,00". */
    private static List<String> splitMultiTransactionLine(String line) {
        if (Lexer.leadingDate(line) == null) return List.of(line);
        for (Amount amount : Lexer.amounts(line)) {
            String tail = line.substring(amount.end());
            if (!tail.isEmpty() && Character.isWhitespace(tail.charAt(0)) && Lexer.dateThenWordAt(tail) >= 0) {
                List<String> parts = new ArrayList<>();
                parts.add(line.substring(0, amount.end()).strip());
                parts.addAll(splitMultiTransactionLine(tail.strip()));
                return parts;
            }
        }
        return List.of(line);
    }

    private static Row row(String line) {
        LeadDate date = Lexer.leadingDate(line);
        List<Amount> amounts = Lexer.amounts(line);
        int start = date == null ? 0 : Math.min(date.end(), line.length());
        int end = line.length();
        for (Amount amount : amounts) {
            if (amount.start() >= start) {
                end = amount.start();
                break;
            }
        }
        String desc = cleanDescription(line.substring(start, Math.max(start, end)));
        return new Row(line, Text.normalize(line), date, amounts, desc, Text.normalize(desc));
    }

    private static String cleanDescription(String value) {
        String desc = MASKED_CARD.matcher(value).replaceAll(" ");
        desc = Text.clean(desc);
        desc = LEADING_DOC.matcher(desc).replaceFirst("");
        desc = TRAILING_JUNK.matcher(desc).replaceFirst("");
        desc = TRAILING_DOC.matcher(desc).replaceFirst("");
        while (desc.startsWith("-") || desc.startsWith("|") || desc.startsWith(":")) desc = desc.substring(1).strip();
        return Text.clean(desc);
    }

    // =====================================================================================
    // Fatura (credit card bill)
    // =====================================================================================

    private enum Column { LAST, FIRST }

    private Draft bestFatura(List<Row> rows) {
        Draft last = parseFatura(rows, Column.LAST);
        if (!last.hadMultiAmountRows || last.reconciliation.status() == Status.MATCH) return last;
        Draft first = parseFatura(rows, Column.FIRST);
        if (first.reconciliation.status() == Status.MATCH) return first;
        for (Tx tx : last.spending) if (tx.multiAmount) tx.review("AMBIGUOUS_AMOUNT_COLUMN");
        return last;
    }

    private Draft parseFatura(List<Row> rows, Column column) {
        Draft draft = new Draft();
        List<BigDecimal> totals = new ArrayList<>();
        List<BigDecimal> previousBalances = new ArrayList<>();
        List<BigDecimal> summaryPayments = new ArrayList<>();
        BigDecimal datedPayments = BigDecimal.ZERO;
        boolean skipping = false;
        boolean creditSection = false;

        Tx foreignAbove = null;

        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (row.date == null) {
                String n = row.norm;
                if (!skipping && foreignAbove != null && IOF_LINE.matcher(n).find() && row.brl().size() == 1) {
                    // The bill's total includes this IOF, so it is spending: a fee on the purchase's date.
                    Amount iof = row.brl().getFirst();
                    if (iof.value().signum() != 0 && iof.sign() != Sign.NEGATIVE) {
                        draft.add(new Tx(foreignAbove.date, Text.clean(row.desc + " - " + foreignAbove.description),
                            iof.value(), false, Kind.FEE));
                    }
                    foreignAbove = null;
                    continue;
                }
                if (!RATE_LINE.matcher(n).find()) foreignAbove = null;
                boolean bareHeader = row.brl().isEmpty() && n.length() < 70;
                if ((bareHeader && SKIP_SECTION.matcher(n).find()) || (n.length() < 70 && FUTURE_SECTION.matcher(n).find())) {
                    if (!skipping) draft.warnings.add("FUTURE_INSTALLMENTS_SKIPPED");
                    skipping = true;
                    continue;
                }
                if (bareHeader && CREDIT_SECTION.matcher(n).find()) {
                    skipping = false;
                    creditSection = true;
                    continue;
                }
                if (bareHeader && RESUME_SECTION.matcher(n).find()) {
                    skipping = false;
                    creditSection = false;
                    continue;
                }
                if (bareHeader) creditSection = false;
                if (!skipping) harvestFaturaSummary(row, totals, previousBalances, summaryPayments);
                continue;
            }
            foreignAbove = null;
            if (skipping) continue;
            if (row.descNorm.isEmpty() && row.amounts.isEmpty()) continue;
            if (SUMMARY_START.matcher(row.descNorm).find()) {
                harvestFaturaSummary(row, totals, previousBalances, summaryPayments);
                continue;
            }

            String description = row.desc;
            List<Amount> brl = row.brl();
            Amount chosen = null;
            List<String> reasons = new ArrayList<>();
            boolean multi = false;
            boolean foreignRow = row.hasForeign();

            if (brl.isEmpty()) {
                if (row.hasForeign()) {
                    // International purchase whose BRL value sits on a following "conversão" line.
                    for (int j = i + 1; j <= Math.min(i + 2, rows.size() - 1); j++) {
                        Row next = rows.get(j);
                        if (next.date != null) break;
                        if (RATE_LINE.matcher(next.norm).find()) continue;
                        List<Amount> nextBrl = next.brl();
                        if (!nextBrl.isEmpty()) {
                            chosen = nextBrl.getLast();
                            reasons.add("FOREIGN_AMOUNT_CONVERTED");
                            i = j;
                            break;
                        }
                    }
                    if (chosen == null) {
                        draft.warnings.add("FOREIGN_WITHOUT_BRL_VALUE");
                        continue;
                    }
                } else if (i + 1 < rows.size() && isContinuation(rows.get(i + 1))) {
                    Row next = rows.get(++i);
                    description = Text.clean(description + " " + next.desc);
                    brl = next.brl();
                    if (brl.isEmpty()) continue;
                } else {
                    continue;
                }
            }
            if (chosen == null) {
                List<Amount> nonZero = brl.stream().filter(a -> a.value().signum() != 0).toList();
                if (nonZero.isEmpty()) continue;
                Amount converted = nonZero.size() == 2 ? convertedByRate(nonZero, rows, i) : null;
                if (nonZero.size() == 1) {
                    chosen = nonZero.getFirst();
                } else if (converted != null) {
                    // "22,24  4,04" with "COTAÇÃO DOLAR R$ 5,5058" below: the BRL column is the one
                    // that equals the other times the rate, whichever side it is printed on.
                    chosen = converted;
                    foreignRow = true;
                } else {
                    multi = true;
                    draft.hadMultiAmountRows = true;
                    chosen = column == Column.LAST ? nonZero.getLast() : nonZero.getFirst();
                }
            }
            if (!LETTER.matcher(description).find()) continue;

            String descNorm = Text.normalize(description);
            boolean credit = chosen.dcMarker() ? chosen.sign() == Sign.POSITIVE : chosen.sign() == Sign.NEGATIVE;
            credit = credit || creditSection;
            boolean payment = PAYMENT_DESC.matcher(descNorm).find() && (credit || PAYMENT_CONTEXT.matcher(descNorm).find());
            payment = payment || (credit && (descNorm.contains("fatura") || descNorm.contains("pagamento")));
            if (payment) {
                datedPayments = datedPayments.add(chosen.value());
                draft.ignoredPayments++;
                continue;
            }
            Kind kind;
            if (credit) {
                kind = Kind.REFUND;
            } else if (REFUND_DESC.matcher(descNorm).find() && !FEE_DESC.matcher(descNorm).find()) {
                kind = Kind.REFUND;
                reasons.add("CREDIT_WITHOUT_SIGN");
            } else if (FEE_DESC.matcher(descNorm).find()) {
                kind = Kind.FEE;
            } else {
                kind = Kind.PURCHASE;
            }
            Tx tx = new Tx(row.date, description, chosen.value(), kind == Kind.REFUND, kind);
            tx.reviewReasons.addAll(reasons);
            tx.multiAmount = multi;
            draft.add(tx);
            if (foreignRow && kind == Kind.PURCHASE) foreignAbove = tx;
        }

        BigDecimal net = draft.spending.stream().map(Tx::spendingAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        draft.reconciliation = reconcileFatura(net, totals, previousBalances, summaryPayments, datedPayments);
        if (draft.reconciliation.status() == Status.MISMATCH) draft.warnings.add("TOTAL_MISMATCH");
        if (draft.reconciliation.status() == Status.UNAVAILABLE) draft.warnings.add("TOTAL_NOT_FOUND");
        return draft;
    }

    /**
     * For a row with a BRL and a USD column and no currency marks, the exchange-rate line printed just
     * below it says which is which. Returns the BRL amount, or null when no rate line proves it.
     */
    private static Amount convertedByRate(List<Amount> pair, List<Row> rows, int i) {
        for (int j = i + 1; j <= Math.min(i + 2, rows.size() - 1); j++) {
            Row next = rows.get(j);
            if (next.date != null) break;
            if (!RATE_LINE.matcher(next.norm).find()) continue;
            java.util.regex.Matcher m = RATE_VALUE.matcher(next.raw);
            BigDecimal rate = null;
            while (m.find()) rate = new BigDecimal(m.group(1) + "." + m.group(2));
            if (rate == null || rate.signum() == 0) return null;
            Amount a = pair.get(0);
            Amount b = pair.get(1);
            if (b.value().multiply(rate).subtract(a.value()).abs().compareTo(RATE_TOLERANCE) <= 0) return a;
            if (a.value().multiply(rate).subtract(b.value()).abs().compareTo(RATE_TOLERANCE) <= 0) return b;
            return null;
        }
        return null;
    }

    private static boolean isContinuation(Row next) {
        return next.date == null && !next.brl().isEmpty() && next.hasLetters()
            && !SUMMARY_START.matcher(next.descNorm).find() && !TOTAL_LABEL.matcher(next.norm).find();
    }

    private static void harvestFaturaSummary(Row row, List<BigDecimal> totals, List<BigDecimal> previous, List<BigDecimal> payments) {
        List<Amount> brl = row.brl();
        if (brl.isEmpty()) return;
        String n = row.date == null ? row.norm : row.descNorm;
        BigDecimal value = brl.getLast().value();
        if (PREVIOUS_BALANCE.matcher(n).find()) {
            previous.add(value);
        } else if (SUMMARY_PAYMENT.matcher(n).find()) {
            payments.add(value);
        } else if (TOTAL_LABEL.matcher(n).find() && !OFFER_NOISE.matcher(n).find() && !SUMMARY_PART.matcher(n).find()) {
            // "VALOR TOTAL 5.679,22 34,04": bills with a USD column print both totals on one line.
            for (Amount amount : brl) if (!totals.contains(amount.value())) totals.add(amount.value());
        }
    }

    private static Reconciliation reconcileFatura(BigDecimal net, List<BigDecimal> totals, List<BigDecimal> previous,
                                                  List<BigDecimal> summaryPayments, BigDecimal datedPayments) {
        if (totals.isEmpty()) return Reconciliation.unavailable();
        Set<BigDecimal> explained = new LinkedHashSet<>();
        explained.add(net);
        for (BigDecimal prev : previous) {
            explained.add(net.add(prev));
            explained.add(net.add(prev).subtract(datedPayments));
            for (BigDecimal pay : summaryPayments) explained.add(net.add(prev).subtract(pay));
        }
        for (BigDecimal total : totals) {
            for (BigDecimal candidate : explained) {
                if (total.subtract(candidate).abs().compareTo(CENT) < 0) {
                    return new Reconciliation(Status.MATCH, total, candidate);
                }
            }
        }
        // Report against the figure closest to what we extracted: the most useful hint for a reviewer.
        BigDecimal expected = totals.stream().min(Comparator.comparing(t -> t.subtract(net).abs())).orElseThrow();
        return new Reconciliation(Status.MISMATCH, expected, net);
    }

    // =====================================================================================
    // Extrato (account statement)
    // =====================================================================================

    private static final Pattern OPENING_BALANCE = Pattern.compile("^(saldo anterior|saldo inicial|saldo em conta anterior)");
    private static final Pattern CLOSING_BALANCE = Pattern.compile("^(saldo final|s a l d o\\b|saldo em conta final|saldo ao final)");

    private Draft parseExtrato(List<Row> rows) {
        Draft draft = new Draft();
        boolean perLineBalances = hasPerLineBalances(rows);
        LeadDate current = null;
        Boolean groupCredit = null;
        boolean skipping = false;
        Row pendingText = null;

        Chain chain = new Chain(draft);
        List<Tx> all = new ArrayList<>();

        for (Row row : rows) {
            List<Amount> brl = row.brl();
            if (brl.isEmpty() && !all.isEmpty()) {
                String complement = null;
                if (row.date == null && COMPLEMENT_LINE.matcher(row.norm).find()) complement = row.desc;
                if (row.date != null && TIME_PREFIX.matcher(row.desc).find()) {
                    complement = TIME_PREFIX.matcher(row.desc).replaceFirst("");
                }
                if (complement != null) {
                    Tx last = all.getLast();
                    if (!complement.isBlank()) last.description = Text.clean(last.description + " " + complement);
                    continue;
                }
            }
            if (row.date != null && brl.isEmpty() && !Lexer.allDates(row.desc).isEmpty() && row.desc.length() < 40) {
                continue; // period line: "01/01/2025 a 31/01/2025"
            }
            if (row.date != null) {
                if (current == null || !sameDay(current, row.date)) groupCredit = null;
                current = row.date;
            }
            String d = row.date == null ? row.norm : row.descNorm;

            if (row.date == null && brl.isEmpty() && row.norm.length() < 70) {
                if (FUTURE_SECTION.matcher(row.norm).find()) {
                    skipping = true;
                    draft.warnings.add("FUTURE_ENTRIES_SKIPPED");
                    pendingText = null;
                    continue;
                }
                if (RESUME_SECTION.matcher(row.norm).find()) {
                    skipping = false;
                    pendingText = null;
                    continue;
                }
            }
            if (skipping) continue;
            if (GROUP_CREDIT.matcher(d).find()) { groupCredit = true; pendingText = null; continue; }
            if (GROUP_DEBIT.matcher(d).find()) { groupCredit = false; pendingText = null; continue; }
            if (BALANCE_DESC.matcher(d).find() || d.contains("saldo do dia")) {
                pendingText = null;
                if (brl.isEmpty()) continue;
                BigDecimal balance = balanceValue(brl.getLast());
                if (OPENING_BALANCE.matcher(d).find() && all.isEmpty()) {
                    chain.checkpoint(balance);
                } else if (CLOSING_BALANCE.matcher(d).find()) {
                    chain.statedClosing = balance;
                    if (!all.isEmpty()) chain.checkpoint(balance);
                } else if (!perLineBalances) {
                    chain.checkpoint(balance);
                }
                continue;
            }
            if (brl.isEmpty()) {
                pendingText = row.date != null && row.hasLetters() ? row : null;
                continue;
            }
            if (current == null) continue;
            if (d.startsWith("total") || d.startsWith("limite")) { pendingText = null; continue; }

            String description = row.desc;
            if (pendingText != null) description = Text.clean(pendingText.desc + " " + description);
            pendingText = null;
            if (!LETTER.matcher(description).find()) continue;

            Amount value = brl.getFirst();
            Amount balance = brl.size() >= 2 ? brl.getLast() : null;
            if (value.value().signum() == 0) continue;
            String descNorm = Text.normalize(description);

            boolean credit;
            boolean ambiguous = false;
            if (value.sign() != Sign.NONE) {
                credit = value.sign() == Sign.POSITIVE;
            } else if (groupCredit != null) {
                credit = groupCredit;
            } else {
                credit = CREDIT_WORDS.matcher(descNorm).find();
                ambiguous = true;
            }
            Tx tx = new Tx(current, description, value.value(), credit, Kind.DEBIT);
            tx.ambiguous = ambiguous;
            tx.investment = INVESTMENT_WORDS.matcher(descNorm).find();
            all.add(tx);
            chain.add(tx);
            if (balance != null) chain.checkpoint(balanceValue(balance));
        }
        chain.finish();

        BigDecimal signedSum = BigDecimal.ZERO;
        boolean anyInvestment = false;
        boolean anyGuess = false;
        for (Tx tx : all) {
            signedSum = signedSum.add(tx.signed());
            if (tx.ambiguous) {
                tx.review("DIRECTION_GUESSED");
                anyGuess = true;
            }
            if (tx.reviewReasons.contains("DIRECTION_UNVERIFIED")) anyGuess = true;
            if (tx.investment) {
                anyInvestment = true;
            } else if (tx.credit) {
                draft.ignoredIncome = draft.ignoredIncome.add(tx.amount);
            } else {
                draft.add(tx);
            }
        }
        if (anyInvestment) draft.warnings.add("INVESTMENT_MOVES_IGNORED");
        if (draft.ignoredIncome.signum() > 0) draft.warnings.add("CREDITS_IGNORED");

        BigDecimal closing = chain.statedClosing != null ? chain.statedClosing : chain.closing;
        BigDecimal computed = chain.opening == null ? null : chain.opening.add(signedSum);
        boolean endpointsDisagree = computed != null && closing != null
            && computed.subtract(closing).abs().compareTo(CENT) >= 0;
        if (chain.mismatches > 0 || endpointsDisagree) {
            draft.warnings.add("BALANCE_MISMATCH");
            draft.reconciliation = new Reconciliation(Status.MISMATCH, closing, computed);
        } else if (!all.isEmpty() && !anyGuess && (chain.verified > 0 || (computed != null && closing != null))) {
            draft.reconciliation = new Reconciliation(Status.MATCH, closing, computed == null ? closing : computed);
            if (chain.verified < all.size() && (computed == null || closing == null)) draft.warnings.add("BALANCE_PARTIALLY_CHECKED");
        } else {
            draft.reconciliation = Reconciliation.unavailable();
            draft.warnings.add(chain.verified > 0 ? "BALANCE_PARTIALLY_CHECKED" : "BALANCE_NOT_FOUND");
        }
        return draft;
    }

    /** Layouts with a running-balance column (Inter, Caixa, Bradesco) make daily "saldo" headers redundant. */
    private static boolean hasPerLineBalances(List<Row> rows) {
        int dated = 0;
        int withBalance = 0;
        for (Row row : rows) {
            if (row.brl().isEmpty() || !row.hasLetters() || BALANCE_DESC.matcher(row.date == null ? row.norm : row.descNorm).find()) continue;
            dated++;
            if (row.brl().size() >= 2) withBalance++;
        }
        return dated > 0 && withBalance * 2 >= dated;
    }

    private static boolean sameDay(LeadDate a, LeadDate b) {
        return a.day() == b.day() && a.month() == b.month() && Objects.equals(a.year(), b.year());
    }

    /** Balance column: "1.234,56 C" / "1.234,56" are positive, "1.234,56 D" / "-1.234,56" negative. */
    private static BigDecimal balanceValue(Amount amount) {
        return amount.sign() == Sign.NEGATIVE ? amount.value().negate() : amount.value();
    }

    /**
     * Walks the running balance. Between two known balances the signed rows must add up exactly; rows
     * whose direction was guessed are re-solved so that they do. This is what makes unsigned layouts
     * (separate Crédito/Débito columns flattened by the PDF text layer) trustworthy.
     */
    private static final class Chain {
        private final Draft draft;
        private final List<Tx> pending = new ArrayList<>();
        BigDecimal last;
        BigDecimal opening;
        BigDecimal closing;
        BigDecimal statedClosing;
        int mismatches;
        int verified;

        Chain(Draft draft) {
            this.draft = draft;
        }

        void add(Tx tx) {
            pending.add(tx);
        }

        void checkpoint(BigDecimal balance) {
            if (last == null) {
                // First balance seen. Rows before it can only give us the opening balance, and only
                // when their direction is printed.
                if (pending.isEmpty()) {
                    opening = balance;
                } else if (pending.stream().noneMatch(tx -> tx.ambiguous)) {
                    opening = balance.subtract(pending.stream().map(Tx::signed).reduce(BigDecimal.ZERO, BigDecimal::add));
                }
                pending.clear();
            } else {
                resolve(balance.subtract(last));
            }
            last = balance;
            closing = balance;
        }

        void finish() {
            if (!pending.isEmpty() && last != null && statedClosing != null) {
                resolve(statedClosing.subtract(last));
                last = statedClosing;
            }
            pending.clear();
        }

        private void resolve(BigDecimal delta) {
            if (pending.isEmpty()) {
                if (delta.abs().compareTo(CENT) >= 0) mismatches++;
                return;
            }
            BigDecimal certain = BigDecimal.ZERO;
            List<Tx> ambiguous = new ArrayList<>();
            for (Tx tx : pending) {
                if (tx.ambiguous) ambiguous.add(tx);
                else certain = certain.add(tx.credit ? tx.amount : tx.amount.negate());
            }
            BigDecimal target = delta.subtract(certain);
            if (ambiguous.isEmpty()) {
                if (target.abs().compareTo(CENT) >= 0) {
                    mismatches++;
                    pending.forEach(tx -> tx.review("BALANCE_MISMATCH"));
                } else {
                    verified += pending.size();
                }
            } else if (ambiguous.size() > MAX_AMBIGUOUS_FOR_SEARCH) {
                ambiguous.forEach(tx -> tx.review("DIRECTION_UNVERIFIED"));
            } else {
                solve(ambiguous, target);
            }
            pending.clear();
        }

        /** Smallest set of direction flips (vs. keyword guess) that makes the balance add up; must be unique. */
        private void solve(List<Tx> ambiguous, BigDecimal target) {
            int n = ambiguous.size();
            int bestFlips = Integer.MAX_VALUE;
            int bestMask = -1;
            boolean unique = false;
            for (int mask = 0; mask < (1 << n); mask++) {
                BigDecimal sum = BigDecimal.ZERO;
                int flips = 0;
                for (int k = 0; k < n; k++) {
                    Tx tx = ambiguous.get(k);
                    boolean credit = (mask & (1 << k)) != 0;
                    if (credit != tx.credit) flips++;
                    sum = sum.add(credit ? tx.amount : tx.amount.negate());
                }
                if (sum.subtract(target).abs().compareTo(CENT) < 0) {
                    if (flips < bestFlips) {
                        bestFlips = flips;
                        bestMask = mask;
                        unique = true;
                    } else if (flips == bestFlips) {
                        unique = false;
                    }
                }
            }
            if (bestMask < 0) {
                mismatches++;
                pending.forEach(tx -> tx.review("BALANCE_MISMATCH"));
                ambiguous.forEach(tx -> tx.ambiguous = false);
                return;
            }
            if (!unique) {
                ambiguous.forEach(tx -> tx.review("DIRECTION_UNVERIFIED"));
                ambiguous.forEach(tx -> tx.ambiguous = false);
                return;
            }
            for (int k = 0; k < n; k++) {
                Tx tx = ambiguous.get(k);
                tx.credit = (bestMask & (1 << k)) != 0;
                tx.ambiguous = false;
            }
            if (bestFlips > 0) draft.warnings.add("DIRECTION_FIXED_BY_BALANCE");
            verified += pending.size();
        }
    }

    // =====================================================================================
    // Unknown layout: try both readings, keep the one that reconciles.
    // =====================================================================================

    private Draft bestOfBoth(List<Row> rows) {
        Draft extrato = parseExtrato(rows);
        if (extrato.reconciliation.status() == Status.MATCH && !extrato.spending.isEmpty()) return extrato;
        // Otherwise read it as a bill: the historical behaviour, and never HIGH confidence when unknown.
        return bestFatura(rows);
    }

    // =====================================================================================
    // Dates
    // =====================================================================================

    private static final Pattern DUE_LABEL = Pattern.compile("vencimento");
    private static final Pattern PERIOD_LABEL = Pattern.compile("(periodo|extrato de|\\bate\\b|\\ba\\b \\d|movimentacao)");

    /** The reference date used to give a year to "15/03"-style dates. */
    private static LocalDate anchor(List<Row> rows, DocumentType type) {
        if (type != DocumentType.EXTRATO) {
            for (int i = 0; i < rows.size(); i++) {
                Row row = rows.get(i);
                if (!DUE_LABEL.matcher(row.norm).find() || row.norm.contains("proximo vencimento")) continue;
                LocalDate due = firstFullDate(row.raw);
                if (due == null && i + 1 < rows.size()) due = firstFullDate(rows.get(i + 1).raw);
                if (due != null) return due;
            }
        }
        LocalDate periodEnd = null;
        for (Row row : rows) {
            if (!PERIOD_LABEL.matcher(row.norm).find()) continue;
            for (LeadDate date : Lexer.allDates(row.raw)) {
                LocalDate full = toLocalDate(date);
                if (full != null && (periodEnd == null || full.isAfter(periodEnd))) periodEnd = full;
            }
            if (periodEnd != null) return periodEnd;
        }
        return rows.stream().map(Row::date).filter(Objects::nonNull).map(StatementParser::toLocalDate)
            .filter(Objects::nonNull).max(LocalDate::compareTo).orElse(null);
    }

    private static LocalDate firstFullDate(String text) {
        for (LeadDate date : Lexer.allDates(text)) {
            LocalDate full = toLocalDate(date);
            if (full != null) return full;
        }
        return null;
    }

    private static LocalDate toLocalDate(LeadDate date) {
        if (date.year() == null) return null;
        try {
            return LocalDate.of(date.year(), date.month(), date.day());
        } catch (DateTimeException ex) {
            return null;
        }
    }

    private static String formatDate(LeadDate date, LocalDate anchor) {
        String dayMonth = String.format("%02d/%02d", date.day(), date.month());
        if (date.year() != null) return dayMonth + "/" + date.year();
        if (anchor == null) return dayMonth;
        int year = anchor.getYear();
        try {
            // Rows are never after the reference date (due date / period end); a few days of slack
            // covers bills whose closing date is after the printed transaction date.
            if (LocalDate.of(year, date.month(), Math.min(date.day(), 28)).isAfter(anchor.plusDays(5))) year--;
        } catch (DateTimeException ignored) {
            // fall through with the anchor year; validation rejects impossible dates
        }
        return dayMonth + "/" + year;
    }

    // =====================================================================================
    // Confidence
    // =====================================================================================

    private static int score(Bank bank, DocumentType type, Reconciliation reconciliation, List<ParsedTransaction> transactions) {
        if (transactions.isEmpty()) return 0;
        int score = 100;
        if (type == DocumentType.UNKNOWN) score -= 25;
        if (bank == Bank.UNKNOWN) score -= 10;
        switch (reconciliation.status()) {
            case MATCH -> score = Math.max(score, 85);
            case UNAVAILABLE -> score -= 20;
            case MISMATCH -> score -= 45;
        }
        long review = transactions.stream().filter(ParsedTransaction::needsReview).count();
        score -= (int) Math.min(30, review * 4);
        return Math.max(0, Math.min(100, score));
    }

    private static ParseResult.Confidence level(int score, Reconciliation reconciliation, List<ParsedTransaction> transactions) {
        if (transactions.isEmpty() || reconciliation.status() == Status.MISMATCH) return ParseResult.Confidence.LOW;
        // HIGH is reserved for documents whose own totals/balances confirm the rows.
        if (score >= 80 && reconciliation.status() == Status.MATCH) return ParseResult.Confidence.HIGH;
        if (score >= 50) return ParseResult.Confidence.MEDIUM;
        return ParseResult.Confidence.LOW;
    }

    // =====================================================================================
    // Working state
    // =====================================================================================

    private static final class Draft {
        final List<Tx> spending = new ArrayList<>();
        final Set<String> warningSet = new LinkedHashSet<>();
        final WarningList warnings = new WarningList(warningSet);
        Reconciliation reconciliation = Reconciliation.unavailable();
        BigDecimal ignoredIncome = BigDecimal.ZERO;
        int ignoredPayments;
        boolean hadMultiAmountRows;
        boolean hasYearlessDates;

        void add(Tx tx) {
            spending.add(tx);
            if (tx.date.year() == null) hasYearlessDates = true;
        }
    }

    /** De-duplicating, insertion-ordered list of warning codes. */
    private static final class WarningList extends java.util.AbstractList<String> {
        private final Set<String> set;

        WarningList(Set<String> set) {
            this.set = set;
        }

        @Override
        public boolean add(String code) {
            return set.add(code);
        }

        @Override
        public String get(int index) {
            return new ArrayList<>(set).get(index);
        }

        @Override
        public int size() {
            return set.size();
        }
    }

    private static final class Tx {
        final LeadDate date;
        String description;
        final BigDecimal amount;
        final Kind kind;
        final Set<String> reviewReasons = new LinkedHashSet<>();
        boolean credit;
        boolean ambiguous;
        boolean investment;
        boolean multiAmount;

        Tx(LeadDate date, String description, BigDecimal amount, boolean credit, Kind kind) {
            this.date = date;
            this.description = description;
            this.amount = amount;
            this.credit = credit;
            this.kind = kind;
        }

        void review(String reason) {
            reviewReasons.add(reason);
        }

        BigDecimal signed() {
            return credit ? amount : amount.negate();
        }

        /** Positive = money spent. Only refunds on a bill are negative; account credits never get here. */
        BigDecimal spendingAmount() {
            return kind == Kind.REFUND ? amount.negate() : amount;
        }
    }
}
