package io.github.renatoxico.extract.controller;

import io.github.renatoxico.extract.api.v2.ParsingQualityResponse;
import io.github.renatoxico.extract.api.v2.ReportInsightsResponse;
import io.github.renatoxico.extract.exception.ProcessingException;
import io.github.renatoxico.extract.model.AuthenticatedUserPrincipal;
import io.github.renatoxico.extract.service.ExpenseReportAccessService;
import io.github.renatoxico.extract.service.ParsingQualityService;
import io.github.renatoxico.extract.service.ReportInsightsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ReportInsightsController.class, ParsingQualityController.class})
@AutoConfigureMockMvc(addFilters = false)
class ReportInsightsControllerWebMvcTest {
    // Report ids are lower-cased base64url, so they can hold "-" and "_".
    private static final String REPORT_ID = "ab-cd_ef0123456789abcdefghijklmn";

    @Autowired MockMvc mockMvc;
    @MockitoBean ExpenseReportAccessService accessService;
    @MockitoBean ReportInsightsService insightsService;
    @MockitoBean ParsingQualityService qualityService;

    @BeforeEach
    void setUp() {
        var principal = new AuthenticatedUserPrincipal(42L, "uid", "user@example.com", "User", null, true);
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void insightsForAnOwnedReport() throws Exception {
        when(insightsService.insights(REPORT_ID)).thenReturn(new ReportInsightsResponse(
            REPORT_ID, new BigDecimal("12.50"), 1, null, List.of(), null, null, null, List.of(), null, null, null,
            new ReportInsightsResponse.Spending("DAY", List.of(), List.of())));

        mockMvc.perform(get("/v2/extract/summary/" + REPORT_ID + "/insights"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.reportId").value(REPORT_ID))
            .andExpect(jsonPath("$.total").value(12.5))
            .andExpect(jsonPath("$.spending.granularity").value("DAY"));
    }

    @Test
    void qualityAcceptsBase64UrlReportIds() throws Exception {
        when(qualityService.quality(REPORT_ID)).thenReturn(new ParsingQualityResponse(REPORT_ID, "UNKNOWN", List.of(), List.of()));

        mockMvc.perform(get("/v2/extract/summary/" + REPORT_ID + "/quality"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.confidence").value("UNKNOWN"));
    }

    @Test
    void insightsOfSomeoneElsesReportAreNotFound() throws Exception {
        doThrow(new ProcessingException("No report found", HttpStatus.NOT_FOUND, "REPORT_NOT_FOUND"))
            .when(accessService).requireOwnership("foreign", 42L);

        mockMvc.perform(get("/v2/extract/summary/foreign/insights"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("REPORT_NOT_FOUND"));
        verifyNoInteractions(insightsService);
    }

    @Test
    void insightsRejectMalformedIds() throws Exception {
        mockMvc.perform(get("/v2/extract/summary/a.b/insights"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_REPORT_ID"));
        verifyNoInteractions(accessService);
    }
}
