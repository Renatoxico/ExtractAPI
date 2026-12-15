package io.github.renatoxico.extract.service;

import io.github.renatoxico.extract.api.v2.CategoryBatchCorrectionRequest;
import io.github.renatoxico.extract.api.v2.CategoryCorrectionRequest;
import io.github.renatoxico.extract.api.v2.ManualExpenseRequest;
import io.github.renatoxico.extract.exception.ProcessingException;
import io.github.renatoxico.extract.model.Expense;
import io.github.renatoxico.extract.model.ExpenseCategoryChange;
import io.github.renatoxico.extract.model.ReportData;
import io.github.renatoxico.extract.repo.ExpenseCategoryChangeRepository;
import io.github.renatoxico.extract.repo.ExpenseReportRepository;
import io.github.renatoxico.extract.repo.ExpenseRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

@Service
public class ExpenseEditingService {
    static final int MAX_NAME_LENGTH = 120;
    static final int MAX_BATCH_NAMES = 200;
    static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000");

    private final ExpenseReportAccessService accessService;
    private final ExpenseRepository expenses;
    private final ExpenseReportRepository reports;
    private final ExpenseCategoryChangeRepository changes;
    private final ExpenseReportingService reportingService;

    public ExpenseEditingService(ExpenseReportAccessService accessService, ExpenseRepository expenses,
                                 ExpenseReportRepository reports, ExpenseCategoryChangeRepository changes,
                                 ExpenseReportingService reportingService) {
        this.accessService = accessService;
        this.expenses = expenses;
        this.reports = reports;
        this.changes = changes;
        this.reportingService = reportingService;
    }

    @Transactional
    public ReportData correctCategory(String reportId, Long userId, CategoryCorrectionRequest request) {
        accessService.requireOwnership(reportId, userId);
        requireText(request.expenseName(), "expenseName");
        requireCategory(request.newCategory());
        // Exact merchant name within this report, as used by the report's grouped expenses.
        // Row locks serialize repeat edits so every audit entry has the actual previous value.
        var matches = expenses.lockByReportAndName(reportId, request.expenseName());
        if (matches.isEmpty()) throw expenseNotFound();
        for (Expense expense : matches) {
            changes.save(new ExpenseCategoryChange(expense, request.newCategory()));
            expense.setCategory(request.newCategory());
            expense.setCategorySource("USER");
        }
        expenses.flush();
        return reportingService.getReport(reportId);
    }

    /**
     * Same as {@link #correctCategory} for several merchant names at once (the web's bulk edit).
     * All names must exist in the report, otherwise nothing changes.
     */
    @Transactional
    public ReportData correctCategories(String reportId, Long userId, CategoryBatchCorrectionRequest request) {
        accessService.requireOwnership(reportId, userId);
        requireCategory(request.newCategory());
        List<String> names = request.expenseNames() == null ? List.of()
            : request.expenseNames().stream().distinct().toList();
        if (names.isEmpty()) throw invalid("expenseNames is required");
        if (names.size() > MAX_BATCH_NAMES) throw invalid("expenseNames must have at most " + MAX_BATCH_NAMES + " names");
        for (String name : names) requireText(name, "expenseNames");
        // Lock and check every name before changing any, so a bad name leaves the report as it was.
        List<Expense> matches = new ArrayList<>();
        for (String name : names) {
            var rows = expenses.lockByReportAndName(reportId, name);
            if (rows.isEmpty()) throw expenseNotFound();
            matches.addAll(rows);
        }
        for (Expense expense : matches) {
            changes.save(new ExpenseCategoryChange(expense, request.newCategory()));
            expense.setCategory(request.newCategory());
            expense.setCategorySource("USER");
        }
        expenses.flush();
        return reportingService.getReport(reportId);
    }

    /**
     * Records that the user checked a row the parser flagged and found it correct ("Está certo"),
     * or takes that back. The row leaves (or rejoins) the report's review list.
     */
    @Transactional
    public void setReviewAcknowledged(String reportId, Long userId, Long expenseId, boolean acknowledged) {
        accessService.requireOwnership(reportId, userId);
        if (expenseId == null || expenseId <= 0) throw invalid("expenseId must be positive");
        Expense expense = expenses.lockByReportAndId(reportId, expenseId).orElseThrow(this::expenseNotFound);
        if (acknowledged) {
            if (expense.getReviewAckAt() == null) expense.setReviewAckAt(Instant.now());
        } else {
            expense.setReviewAckAt(null);
        }
        expenses.flush();
    }

    @Transactional
    public ReportData removeExpense(String reportId, Long userId, Long expenseId) {
        accessService.requireOwnership(reportId, userId);
        if (expenseId <= 0) throw invalid("expenseId must be positive");
        expenses.lockByReportAndId(reportId, expenseId).orElseThrow(this::expenseNotFound);
        // Database cascades audit history; clear managed references to the deleted rows.
        expenses.deleteExpenseInReport(reportId, expenseId);
        return reportingService.getReport(reportId);
    }

    @Transactional
    public ReportData addExpense(String reportId, Long userId, ManualExpenseRequest request) {
        accessService.requireOwnership(reportId, userId);
        requireText(request.name(), "name");
        requireCategory(request.category());
        if (request.name().trim().length() > MAX_NAME_LENGTH) {
            throw invalid("name must have at most " + MAX_NAME_LENGTH + " characters");
        }
        if (request.amount() == null || request.amount().signum() <= 0) {
            throw invalid("amount must be greater than zero");
        }
        if (request.amount().compareTo(MAX_AMOUNT) > 0) {
            throw invalid("amount must be at most 1000000");
        }
        if (request.amount().stripTrailingZeros().scale() > 2) {
            throw invalid("amount must have at most 2 decimal places");
        }
        LocalDate date;
        try {
            if (request.date() == null || !request.date().matches("\\d{4}-\\d{2}-\\d{2}")) {
                throw invalid("date must be a real date in yyyy-MM-dd format");
            }
            date = LocalDate.parse(request.date(), DateTimeFormatter.ISO_LOCAL_DATE);
            if (date.getYear() < 1) throw invalid("date year must be positive");
        } catch (DateTimeParseException ex) {
            throw invalid("date must be a real date in yyyy-MM-dd format");
        }
        Expense expense = new Expense(reports.getReferenceById(reportId), request.amount(),
            request.name().trim(), date.format(DateTimeFormatter.ofPattern("dd/MM/uuuu")), request.category());
        expense.setSource("MANUAL");
        expense.setCategorySource("USER");
        expenses.saveAndFlush(expense);
        return reportingService.getReport(reportId);
    }

    private void requireText(String value, String field) {
        if (value == null || value.isBlank()) throw invalid(field + " is required");
    }

    private void requireCategory(String category) {
        if (!AiCategoryResponseParser.isValidCategory(category)) throw invalid("category must be an allowed category");
    }

    private ProcessingException invalid(String message) {
        return new ProcessingException(message, HttpStatus.BAD_REQUEST, "INVALID_EXPENSE");
    }

    private ProcessingException expenseNotFound() {
        return new ProcessingException("No expense found in the provided report", HttpStatus.NOT_FOUND, "EXPENSE_NOT_FOUND");
    }
}
