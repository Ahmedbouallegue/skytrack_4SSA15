package com.skytrack.forecast.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

/** Règles d'accès : sans token 401, lecture pour tout token valide, écriture réservée au rôle admin. */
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

    /** Token Keycloak simulé avec les rôles du client forecast-service, lus par le vrai KeycloakRolesConverter. */
    private static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request, String... roles) {
        return request.with(jwt()
                .jwt(j -> j.claim("preferred_username", "test")
                        .claim("resource_access", Map.of("forecast-service", Map.of("roles", List.of(roles)))))
                .authorities(new KeycloakRolesConverter("forecast-service")));
    }

    @Test
    void sansToken_401AuFormatApiError() throws Exception {
        mvc.perform(get("/api/forecasts"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/forecasts"));
    }

    @Test
    void lecture_autoriseeAvecRoleUser() throws Exception {
        when(service.findAll(any(), any())).thenReturn(List.of());
        mvc.perform(as(get("/api/forecasts"), "user")).andExpect(status().isOk());
    }

    @Test
    void creation_refuseeAvecRoleUser() throws Exception {
        mvc.perform(as(post("/api/forecasts"), "user").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        verify(service, never()).create(any());
    }

    @Test
    void creation_autoriseeAvecRoleAdmin() throws Exception {
        Forecast created = new Forecast(1L, LocalDate.parse("2026-12-20"), "Ensoleillé",
                new WeatherDetail(20.0, 50.0, 10.0, 1015.0));
        created.setId("abc");
        when(service.create(any())).thenReturn(created);
        mvc.perform(as(post("/api/forecasts"), "admin").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());
    }

    @Test
    void suppression_refuseeSansRole() throws Exception {
        mvc.perform(as(delete("/api/forecasts/abc"))).andExpect(status().isForbidden());
        verify(service, never()).delete(any());
    }

    @Test
    void actuatorPublic() throws Exception {
        // L'endpoint n'existe pas dans ce test « slice » (404), mais il n'est pas bloqué par la sécurité (pas 401)
        mvc.perform(get("/actuator/health")).andExpect(status().isNotFound());
    }
}
