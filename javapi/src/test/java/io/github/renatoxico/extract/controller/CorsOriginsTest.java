package io.github.renatoxico.extract.controller;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseToken;
import io.github.renatoxico.extract.config.FirebaseAuthenticationEntryPoint;
import io.github.renatoxico.extract.config.SecurityConfig;
import io.github.renatoxico.extract.model.AppUser;
import io.github.renatoxico.extract.model.ReportData;
import io.github.renatoxico.extract.model.ReportHighlights;
import io.github.renatoxico.extract.service.AppUserService;
import io.github.renatoxico.extract.service.ExpenseEditingService;
import io.github.renatoxico.extract.service.ParsingQualityService;
import io.github.renatoxico.extract.service.V2ReportMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * The web app calls the API on its own address through the frontend proxy. Behind a TLS proxy the
 * backend sees http, so the browser's https Origin counts as cross-origin and has to be listed.
 * CORS_ALLOWED_ORIGIN may list several addresses separated by commas (Spring splits the list), so
 * one backend can serve prod, the LAN preview and the tailnet preview.
 */
@WebMvcTest(value = ExpenseEditingController.class,
    properties = "cors.allowed-origin=http://192.168.15.6, https://preview.example.ts.net")
@Import({SecurityConfig.class, FirebaseAuthenticationEntryPoint.class, V2ReportMapper.class})
class CorsOriginsTest {
    @Autowired MockMvc mvc;
    @MockitoBean FirebaseAuth firebaseAuth;
    @MockitoBean AppUserService users;
    @MockitoBean ExpenseEditingService editing;
    @MockitoBean ParsingQualityService quality;

    @BeforeEach
    void signedIn() throws Exception {
        FirebaseToken token = mock(FirebaseToken.class);
        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(42L);
        when(token.getUid()).thenReturn("uid");
        when(firebaseAuth.verifyIdToken("valid", true)).thenReturn(token);
        when(users.synchronize(token)).thenReturn(user);
        ReportData report = new ReportData("own", Instant.now(), List.of(), List.of(), List.of(), new ReportHighlights(null, null, null));
        when(editing.removeExpense("own", 42L, 1L)).thenReturn(report);
    }

    @Test
    void everyListedOriginMayEdit() throws Exception {
        for (String origin : List.of("http://192.168.15.6", "https://preview.example.ts.net")) {
            mvc.perform(delete("/v2/reports/own/expenses/1")
                    .header("Authorization", "Bearer valid")
                    .header("Origin", origin))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", origin));
        }
    }

    @Test
    void anUnlistedOriginIsRefused() throws Exception {
        mvc.perform(delete("/v2/reports/own/expenses/1")
                .header("Authorization", "Bearer valid")
                .header("Origin", "https://elsewhere.example"))
            .andExpect(status().isForbidden())
            // Plain text, not JSON: the web app must not assume every failure has a JSON body.
            .andExpect(content().string("Invalid CORS request"));
        verify(editing, never()).removeExpense(anyString(), anyLong(), anyLong());
    }
}
