package io.github.renatoxico.extract.service;

import io.github.renatoxico.extract.model.ReportParseSummary;
import io.github.renatoxico.extract.repo.ReportParseSummaryRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ParsingQualityServiceTest {
    private final ReportParseSummaryRepository repository = mock(ReportParseSummaryRepository.class);
    private final ParsingQualityService service = new ParsingQualityService(repository);

    @Test
    void overallConfidenceIsTheWeakestDocument() {
        when(repository.findByReportId("r1")).thenReturn(List.of(
            summary("HIGH", "MATCH", ""), summary("LOW", "MISMATCH", "TOTAL_MISMATCH,BANK_UNKNOWN")));
        when(repository.findReviewExpenseIds("r1")).thenReturn(List.of(7L));

        var response = service.quality("r1");

        assertThat(response.confidence()).isEqualTo("LOW");
        assertThat(response.documents()).hasSize(2);
        assertThat(response.documents().get(1).warnings()).containsExactly("TOTAL_MISMATCH", "BANK_UNKNOWN");
        assertThat(response.documents().get(0).warnings()).isEmpty();
        assertThat(response.reviewExpenseIds()).containsExactly(7L);
    }

    @Test
    void reportsFromBeforeTheNewParserSayUnknown() {
        when(repository.findByReportId("old")).thenReturn(List.of());
        assertThat(service.quality("old").confidence()).isEqualTo("UNKNOWN");
    }

    private static ReportParseSummary summary(String confidence, String reconciliation, String warnings) {
        return new ReportParseSummary(null, "ITAU", "FATURA", confidence, 90, reconciliation,
            BigDecimal.TEN, BigDecimal.TEN, 3, 0, warnings);
    }
}
