package io.github.renatoxico.extract.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.math.BigDecimal;
import java.time.Instant;

/** How much the parser trusts one uploaded document. Structural data only, never statement text. */
@Entity
@Table(name = "report_parse_summary")
public class ReportParseSummary {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ExpenseReport report;

    @Column(name = "bank", nullable = false, length = 32)
    private String bank;

    @Column(name = "document_type", nullable = false, length = 16)
    private String documentType;

    @Column(name = "confidence", nullable = false, length = 8)
    private String confidence;

    @Column(name = "confidence_score", nullable = false)
    private int confidenceScore;

    @Column(name = "reconciliation_status", nullable = false, length = 16)
    private String reconciliationStatus;

    @Column(name = "stated_total", precision = 14, scale = 2)
    private BigDecimal statedTotal;

    @Column(name = "extracted_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal extractedTotal;

    @Column(name = "transaction_count", nullable = false)
    private int transactionCount;

    @Column(name = "review_count", nullable = false)
    private int reviewCount;

    @Column(name = "warnings", nullable = false, length = 512)
    private String warnings = "";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected ReportParseSummary() {
    }

    public ReportParseSummary(ExpenseReport report, String bank, String documentType, String confidence,
                              int confidenceScore, String reconciliationStatus, BigDecimal statedTotal,
                              BigDecimal extractedTotal, int transactionCount, int reviewCount, String warnings) {
        this.report = report;
        this.bank = bank;
        this.documentType = documentType;
        this.confidence = confidence;
        this.confidenceScore = confidenceScore;
        this.reconciliationStatus = reconciliationStatus;
        this.statedTotal = statedTotal;
        this.extractedTotal = extractedTotal;
        this.transactionCount = transactionCount;
        this.reviewCount = reviewCount;
        this.warnings = warnings.length() > 512 ? warnings.substring(0, 512) : warnings;
    }

    public Long getId() { return id; }
    public String getReportId() { return report == null ? null : report.getId(); }
    public String getBank() { return bank; }
    public String getDocumentType() { return documentType; }
    public String getConfidence() { return confidence; }
    public int getConfidenceScore() { return confidenceScore; }
    public String getReconciliationStatus() { return reconciliationStatus; }
    public BigDecimal getStatedTotal() { return statedTotal; }
    public BigDecimal getExtractedTotal() { return extractedTotal; }
    public int getTransactionCount() { return transactionCount; }
    public int getReviewCount() { return reviewCount; }
    public String getWarnings() { return warnings; }
    public Instant getCreatedAt() { return createdAt; }
}
