package io.github.renatoxico.extract.repo;

import io.github.renatoxico.extract.model.ReportParseSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReportParseSummaryRepository extends JpaRepository<ReportParseSummary, Long> {
    @Query("SELECT s FROM ReportParseSummary s WHERE s.report.id = :reportId ORDER BY s.id")
    List<ReportParseSummary> findByReportId(@Param("reportId") String reportId);

    @Query("SELECT e.id FROM Expense e WHERE e.report.id = :reportId AND e.needsReview = true AND e.reviewAckAt IS NULL ORDER BY e.id")
    List<Long> findReviewExpenseIds(@Param("reportId") String reportId);

    @Query("SELECT s FROM ReportParseSummary s WHERE s.report.owner.id = :ownerId ORDER BY s.id")
    List<ReportParseSummary> findByOwnerId(@Param("ownerId") Long ownerId);
}
