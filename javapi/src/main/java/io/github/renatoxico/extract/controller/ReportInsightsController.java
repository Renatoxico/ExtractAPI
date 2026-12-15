package io.github.renatoxico.extract.controller;

import io.github.renatoxico.extract.api.v2.ReportInsightsResponse;
import io.github.renatoxico.extract.exception.ProcessingException;
import io.github.renatoxico.extract.model.AuthenticatedUserPrincipal;
import io.github.renatoxico.extract.service.ExpenseReportAccessService;
import io.github.renatoxico.extract.service.ReportInsightsService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v2/extract")
public class ReportInsightsController {
    private final ExpenseReportAccessService accessService;
    private final ReportInsightsService insightsService;

    public ReportInsightsController(ExpenseReportAccessService accessService, ReportInsightsService insightsService) {
        this.accessService = accessService;
        this.insightsService = insightsService;
    }

    @GetMapping("/summary/{reportId}/insights")
    public ReportInsightsResponse insights(
        @PathVariable String reportId,
        @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        if (reportId == null || !reportId.matches("[A-Za-z0-9_-]{1,32}")) {
            throw new ProcessingException("Invalid report ID", HttpStatus.BAD_REQUEST, "INVALID_REPORT_ID");
        }
        accessService.requireOwnership(reportId, principal.localUserId());
        return insightsService.insights(reportId);
    }
}
