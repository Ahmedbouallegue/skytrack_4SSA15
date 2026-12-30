package com.skytrack.forecast.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.skytrack.forecast.controller.ForecastController;
import com.skytrack.forecast.entity.Forecast;
import com.skytrack.forecast.entity.WeatherDetail;
import com.skytrack.forecast.service.ForecastService;

/**
 * Règles d'accès SkyTrack (realm skytrack) : sans token 401, lecture pour USER et ADMIN,
 * écriture réservée à ADMIN. Les rôles sont lus par le vrai {@link SkyTrackAuthorities}.
 */
@WebMvcTest(ForecastController.class)
@Import(SecurityConfig.class)
class ForecastSecurityTest {

    private static final String BODY = """
            {"cityId":1,"date":"2026-12-20","summary":"Ensoleillé",
             "weatherDetail":{"temperature":20.0,"humidity":50.0,"windSpeed":10.0,"pressure":1015.0}}""";

    @Autowired
    private MockMvc mvc;

    @MockBean
    private ForecastService service;

    /** Token simulé émis pour un client donné (azp), avec les rôles SkyTrack de l'utilisateur. */
    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, String client,
                                                    String... roles) {
        return request.with(jwt()
                .jwt(j -> j.claim("azp", client)
                        .claim("resource_access",
                                Map.of("analytics-preferences-service", Map.of("roles", List.of(roles)))))
                .authorities(new SkyTrackAuthorities()));
    }

    @Test
    void sansToken_401() throws Exception {
        mvc.perform(get("/api/forecasts")).andExpect(status().isUnauthorized());
    }

    @Test
    void lecture_autoriseeAvecRoleUser() throws Exception {
        when(service.findAll(any(), any())).thenReturn(List.of());
        mvc.perform(as(get("/api/forecasts"), "skytrack-web", "user")).andExpect(status().isOk());
    }

    @Test
    void creation_refuseeAvecRoleUser() throws Exception {
        mvc.perform(as(post("/api/forecasts"), "skytrack-web", "user")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        verify(service, never()).create(any());
    }

    @Test
    void creation_autoriseeAvecRoleAdmin() throws Exception {
        Forecast created = new Forecast(1L, LocalDate.parse("2026-12-20"), "Ensoleillé",
                new WeatherDetail(20.0, 50.0, 10.0, 1015.0));
        created.setId("abc");
        when(service.create(any())).thenReturn(created);
        mvc.perform(as(post("/api/forecasts"), "skytrack-web", "admin")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());
    }

    @Test
    void tokenDUnAutreClient_sansRole() throws Exception {
        // Un token d'un client inconnu n'obtient aucun rôle SkyTrack, même avec "admin" dans le token
        mvc.perform(as(delete("/api/forecasts/abc"), "client-inconnu", "admin")).andExpect(status().isForbidden());
        verify(service, never()).delete(any());
    }

    @Test
    void healthPublic() throws Exception {
        // L'endpoint n'existe pas dans ce test « slice » (404), mais la sécurité ne le bloque pas (pas 401)
        mvc.perform(get("/actuator/health")).andExpect(status().isNotFound());
    }
}
