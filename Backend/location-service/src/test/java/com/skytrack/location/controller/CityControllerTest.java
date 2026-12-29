package com.skytrack.location.controller;

import com.skytrack.location.security.SecurityConfig;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import com.skytrack.location.dto.CityRequest;
import com.skytrack.location.dto.CityResponse;
import com.skytrack.location.exception.ResourceNotFoundException;
import com.skytrack.location.service.CityService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CityController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles = "ADMIN")
class CityControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CityService cityService;

    @Test
    void create_returns201WithLocation() throws Exception {
        when(cityService.create(any(CityRequest.class)))
                .thenReturn(new CityResponse(5L, "Tunis", 36.8065, 10.1815, 1L, "Grand Tunis", "Tunisia"));

        mvc.perform(post("/api/cities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Tunis", "latitude": 36.8065, "longitude": 10.1815, "regionId": 1}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/cities/5"))
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.regionId").value(1));
    }

    @Test
    void create_invalidCoordinates_returns400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/cities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "", "latitude": 120.0, "longitude": -200.0, "regionId": -1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.latitude").exists())
                .andExpect(jsonPath("$.errors.longitude").exists())
                .andExpect(jsonPath("$.errors.regionId").exists());

        verifyNoInteractions(cityService);
    }

    @Test
    void findAll_returns200() throws Exception {
        when(cityService.findAll(1L, "Tun"))
                .thenReturn(List.of(new CityResponse(5L, "Tunis", 36.8065, 10.1815, 1L, "Grand Tunis", "Tunisia")));

        mvc.perform(get("/api/cities").param("regionId", "1").param("name", "Tun"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Tunis"));
    }

    @Test
    void findById_returnsCityContractFields() throws Exception {
        when(cityService.findById(5L))
                .thenReturn(new CityResponse(5L, "Tunis", 36.8065, 10.1815, 1L, "Grand Tunis", "Tunisia"));

        mvc.perform(get("/api/cities/5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.name").value("Tunis"))
                .andExpect(jsonPath("$.latitude").value(36.8065))
                .andExpect(jsonPath("$.longitude").value(10.1815))
                .andExpect(jsonPath("$.regionId").value(1));
    }

    @Test
    void findById_notFound_returns404() throws Exception {
        when(cityService.findById(99L))
                .thenThrow(new ResourceNotFoundException("City not found with id: 99"));

        mvc.perform(get("/api/cities/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"));
    }

    @Test
    void update_returns200() throws Exception {
        when(cityService.update(eq(5L), any(CityRequest.class)))
                .thenReturn(new CityResponse(5L, "La Marsa", 36.8782, 10.3247, 1L, "Grand Tunis", "Tunisia"));

        mvc.perform(put("/api/cities/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "La Marsa", "latitude": 36.8782, "longitude": 10.3247, "regionId": 1}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("La Marsa"));
    }

    @Test
    void delete_returns204() throws Exception {
        doNothing().when(cityService).delete(5L);

        mvc.perform(delete("/api/cities/5"))
                .andExpect(status().isNoContent());
    }
}
