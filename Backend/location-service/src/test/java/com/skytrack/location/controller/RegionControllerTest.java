package com.skytrack.location.controller;

import com.skytrack.location.security.SecurityConfig;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import com.skytrack.location.dto.CityResponse;
import com.skytrack.location.dto.RegionRequest;
import com.skytrack.location.dto.RegionResponse;
import com.skytrack.location.exception.ConflictException;
import com.skytrack.location.exception.ResourceNotFoundException;
import com.skytrack.location.service.CityService;
import com.skytrack.location.service.RegionService;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RegionController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles = "ADMIN")
class RegionControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RegionService regionService;

    @MockitoBean
    private CityService cityService;

    @Test
    void create_returns201WithLocation() throws Exception {
        when(regionService.create(any(RegionRequest.class)))
                .thenReturn(new RegionResponse(1L, "Grand Tunis", "Tunisia"));

        mvc.perform(post("/api/regions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Grand Tunis", "country": "Tunisia"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/regions/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Grand Tunis"))
                .andExpect(jsonPath("$.country").value("Tunisia"));
    }

    @Test
    void create_invalidBody_returns400WithFieldErrors() throws Exception {
        mvc.perform(post("/api/regions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "", "country": ""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.country").exists());

        verifyNoInteractions(regionService);
    }

    @Test
    void findAll_returns200List() throws Exception {
        when(regionService.findAll("Tunisia"))
                .thenReturn(List.of(new RegionResponse(1L, "Grand Tunis", "Tunisia")));

        mvc.perform(get("/api/regions").param("country", "Tunisia"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("Grand Tunis"));
    }

    @Test
    void findById_notFound_returns404() throws Exception {
        when(regionService.findById(99L))
                .thenThrow(new ResourceNotFoundException("Region not found with id: 99"));

        mvc.perform(get("/api/regions/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource not found"));
    }

    @Test
    void findCitiesByRegion_returns200() throws Exception {
        when(cityService.findByRegionId(1L)).thenReturn(List.of(
                new CityResponse(10L, "Tunis", 36.8065, 10.1815, 1L, "Grand Tunis", "Tunisia")
        ));

        mvc.perform(get("/api/regions/1/cities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].regionId").value(1));
    }

    @Test
    void update_returns200() throws Exception {
        when(regionService.update(eq(1L), any(RegionRequest.class)))
                .thenReturn(new RegionResponse(1L, "Tunis", "Tunisia"));

        mvc.perform(put("/api/regions/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Tunis", "country": "Tunisia"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tunis"));
    }

    @Test
    void delete_withCities_returns409() throws Exception {
        doThrow(new ConflictException("Cannot delete region 1 while cities are still assigned to it"))
                .when(regionService).delete(1L);

        mvc.perform(delete("/api/regions/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Resource conflict"));
    }

    @Test
    void delete_emptyRegion_returns204() throws Exception {
        doNothing().when(regionService).delete(1L);

        mvc.perform(delete("/api/regions/1"))
                .andExpect(status().isNoContent());
    }
}
