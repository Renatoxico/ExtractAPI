package io.github.renatoxico.extract.service;

import io.github.renatoxico.extract.api.v2.ParsingQualityResponse;
import io.github.renatoxico.extract.api.v2.ParsingQualityResponse.DocumentQuality;
import io.github.renatoxico.extract.model.ReportParseSummary;
import io.github.renatoxico.extract.repo.ReportParseSummaryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

@Service
public class ParsingQualityService {
    private static final List<String> ORDER = List.of("LOW", "MEDIUM", "HIGH");
    private final ReportParseSummaryRepository repository;

    public ParsingQualityService(ReportParseSummaryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ParsingQualityResponse quality(String reportId) {
        List<ReportParseSummary> summaries = repository.findByReportId(reportId);
        List<DocumentQuality> documents = summaries.stream().map(s -> new DocumentQuality(
            s.getBank(), s.getDocumentType(), s.getConfidence(), s.getConfidenceScore(), s.getReconciliationStatus(),
            s.getStatedTotal(), s.getExtractedTotal(), s.getTransactionCount(), s.getReviewCount(),
            s.getWarnings().isBlank() ? List.of() : Arrays.asList(s.getWarnings().split(",")))).toList();
        // Reports created before the parser recorded quality have no summary: say so instead of guessing.
        String overall = documents.stream().map(DocumentQuality::confidence)
            .min((a, b) -> Integer.compare(ORDER.indexOf(a), ORDER.indexOf(b))).orElse("UNKNOWN");
        return new ParsingQualityResponse(reportId, overall, documents, repository.findReviewExpenseIds(reportId));
    }
}
