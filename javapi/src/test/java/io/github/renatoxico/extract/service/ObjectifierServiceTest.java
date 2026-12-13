package io.github.renatoxico.extract.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.renatoxico.extract.exception.ProcessingException;
import io.github.renatoxico.extract.model.Expense;
import io.github.renatoxico.extract.model.ExpenseReport;
import io.github.renatoxico.extract.model.ReportParseSummary;
import io.github.renatoxico.extract.repo.ExpenseRepository;
import io.github.renatoxico.extract.repo.ReportParseSummaryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ObjectifierServiceTest {
    private final ExpenseRepository repo = mock(ExpenseRepository.class);
    private final ReportParseSummaryRepository summaries = mock(ReportParseSummaryRepository.class);
    private final ObjectifierService parser = new ObjectifierService(repo, summaries,
        new ValidationService(Clock.fixed(Instant.parse("2025-03-20T12:00:00Z"), ZoneOffset.UTC), 1048576));
    private final ExpenseReport report = new ExpenseReport("syntheticreport000000000000000000", null);

    @ParameterizedTest
    @ValueSource(strings = {"nubank-fatura", "itau-fatura", "santander-fatura", "c6-fatura", "bb-extrato"})
    @SuppressWarnings({"unchecked", "rawtypes"})
    void storesFixtureRowsAndQualitySummary(String fixture) throws Exception {
        String text = read("/fixtures/" + fixture + "/statement.txt");
        JsonNode golden = new ObjectMapper().readTree(read("/fixtures/" + fixture + "/expected.json"));

        parser.process(report, text);

        ArgumentCaptor<Iterable<Expense>> saved = ArgumentCaptor.forClass((Class) Iterable.class);
        verify(repo).saveAll(saved.capture());
        List<Expense> expenses = (List<Expense>) saved.getValue();
        assertThat(expenses).hasSize(golden.get("transactions").size());
        for (int i = 0; i < expenses.size(); i++) {
            JsonNode expected = golden.get("transactions").get(i);
            assertThat(expenses.get(i).getDate()).isEqualTo(expected.get("date").asText());
            assertThat(expenses.get(i).getExpenseName()).isEqualTo(expected.get("description").asText());
            assertThat(expenses.get(i).getAmount()).isEqualByComparingTo(expected.get("amount").asText());
            assertThat(expenses.get(i).isNeedsReview()).isFalse();
        }
        ArgumentCaptor<ReportParseSummary> summary = ArgumentCaptor.forClass(ReportParseSummary.class);
        verify(summaries).save(summary.capture());
        assertThat(summary.getValue().getConfidence()).isEqualTo("HIGH");
        assertThat(summary.getValue().getReconciliationStatus()).isEqualTo("MATCH");
        assertThat(summary.getValue().getBank()).isEqualTo(golden.get("bank").asText());
    }

    @Test
    void unverifiableRowsAreStoredButFlagged() {
        parser.process(report, """
            Fatura do cartão
            Vencimento 10/02/2025
            Total desta fatura 999,99
            05/01 LOJA EXEMPLO 50,00
            06/01 OUTRA LOJA 20,00
            """);
        ArgumentCaptor<ReportParseSummary> summary = ArgumentCaptor.forClass(ReportParseSummary.class);
        verify(summaries).save(summary.capture());
        assertThat(summary.getValue().getConfidence()).isEqualTo("LOW");
        assertThat(summary.getValue().getReconciliationStatus()).isEqualTo("MISMATCH");
        assertThat(summary.getValue().getStatedTotal()).isEqualByComparingTo("999.99");
        assertThat(summary.getValue().getExtractedTotal()).isEqualByComparingTo("70.00");
        assertThat(summary.getValue().getWarnings()).contains("TOTAL_MISMATCH");
    }

    @ParameterizedTest
    @ValueSource(strings = {"31/02/2024 LOJA 10,00", "29/02/2023 LOJA 10,00"})
    void allDiscardedHasSpecific422(String text) {
        assertThatThrownBy(() -> parser.process(report, text)).isInstanceOfSatisfying(ProcessingException.class, ex -> {
            assertThat(ex.getHttpStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
            assertThat(ex.getErrorCode()).isEqualTo("NO_VALID_EXPENSES");
        });
        verifyNoInteractions(repo, summaries);
    }

    @ParameterizedTest
    @ValueSource(strings = {"unrelated text", "15/13 LOJA 10,00", "10/01 LOJA 0,00", "10/01 123 10,00", " "})
    void nothingRecognizableHasSeparateCode(String text) {
        assertThatThrownBy(() -> parser.process(report, text)).hasFieldOrPropertyWithValue("errorCode", "NO_EXPENSES_EXTRACTED");
        verifyNoInteractions(repo, summaries);
    }

    private String read(String resource) throws Exception {
        try (var in = getClass().getResourceAsStream(resource)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
