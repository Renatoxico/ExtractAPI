package io.github.renatoxico.extract.service;

import io.github.renatoxico.extract.exception.ProcessingException;
import io.github.renatoxico.extract.model.Expense;
import io.github.renatoxico.extract.model.ExpenseReport;
import io.github.renatoxico.extract.model.ReportParseSummary;
import io.github.renatoxico.extract.parser.ParseResult;
import io.github.renatoxico.extract.parser.ParsedTransaction;
import io.github.renatoxico.extract.parser.StatementParser;
import io.github.renatoxico.extract.repo.ExpenseRepository;
import io.github.renatoxico.extract.repo.ReportParseSummaryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns one document's text into stored expenses plus a {@link ReportParseSummary} that says how far
 * the result can be trusted. Parsing itself lives in {@link StatementParser}.
 *
 * <p>Logs carry only counts and codes: never descriptions, amounts or raw text.
 */
@Service
public class ObjectifierService {
    private static final Logger LOG = LoggerFactory.getLogger(ObjectifierService.class);
    private final ExpenseRepository expenseRepo;
    private final ReportParseSummaryRepository summaryRepo;
    private final ValidationService validationService;
    private final StatementParser parser = new StatementParser();

    public ObjectifierService(ExpenseRepository expenseRepo, ReportParseSummaryRepository summaryRepo,
                              ValidationService validationService) {
        this.expenseRepo = expenseRepo;
        this.summaryRepo = summaryRepo;
        this.validationService = validationService;
    }

    public ParseResult process(ExpenseReport report, String inputText) {
        String reportId = report.getId();
        if (inputText == null || inputText.isBlank()) {
            LOG.warn("Empty input text provided for report: {}", reportId);
            throw new ProcessingException("No expenses could be extracted from the provided files",
                HttpStatus.UNPROCESSABLE_ENTITY, "NO_EXPENSES_EXTRACTED");
        }

        ParseResult result = parser.parse(inputText);
        LOG.info("Parsed document for report {}: bank={}, type={}, rows={}, reconciliation={}, confidence={}({}), review={}, warnings={}",
            reportId, result.bank(), result.documentType(), result.transactions().size(),
            result.reconciliation().status(), result.confidence(), result.confidenceScore(),
            result.reviewCount(), result.warnings());

        if (result.transactions().isEmpty()) {
            throw new ProcessingException("No expenses could be extracted from the provided files",
                HttpStatus.UNPROCESSABLE_ENTITY, "NO_EXPENSES_EXTRACTED");
        }

        List<Expense> expenses = toExpenses(report, result.transactions());
        expenses = validationService.validateExpenses(expenses);
        if (expenses.isEmpty()) {
            throw new ProcessingException("All candidate transactions were rejected by validation",
                HttpStatus.UNPROCESSABLE_ENTITY, "NO_VALID_EXPENSES");
        }

        expenseRepo.saveAll(expenses);
        int dropped = result.transactions().size() - expenses.size();
        List<String> warnings = new ArrayList<>(result.warnings());
        if (dropped > 0) warnings.add("ROWS_REJECTED_BY_VALIDATION");
        summaryRepo.save(new ReportParseSummary(report, result.bank().name(), result.documentType().name(),
            dropped > 0 && result.confidence() == ParseResult.Confidence.HIGH ? ParseResult.Confidence.MEDIUM.name() : result.confidence().name(),
            result.confidenceScore(), result.reconciliation().status().name(), result.reconciliation().expected(),
            result.extractedTotal(), expenses.size(), (int) expenses.stream().filter(Expense::isNeedsReview).count(),
            String.join(",", warnings)));
        LOG.info("Saved {} expenses for report {} ({} rejected by validation)", expenses.size(), reportId, dropped);
        return result;
    }

    private static List<Expense> toExpenses(ExpenseReport report, List<ParsedTransaction> transactions) {
        List<Expense> expenses = new ArrayList<>(transactions.size());
        for (ParsedTransaction tx : transactions) {
            Expense expense = new Expense(report, tx.amount(), tx.description(), tx.date(), null);
            expense.setNeedsReview(tx.needsReview());
            expenses.add(expense);
        }
        return expenses;
    }
}
