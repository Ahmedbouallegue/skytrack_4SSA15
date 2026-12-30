package com.skytrack.iot.controller;

import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import com.skytrack.iot.security.SecurityConfig;
import org.springframework.security.test.context.support.WithMockUser;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.influxdb.exceptions.InfluxException;
import com.skytrack.iot.entity.Station;
import com.skytrack.iot.producer.SensorProducer;
import com.skytrack.iot.repository.SensorRepository;
import com.skytrack.iot.service.StationService;

@WebMvcTest(StationController.class)
@Import({SecurityConfig.class, SensorProducer.class, StationService.class})
@WithMockUser(roles = "ADMIN")
class StationControllerTest {

    private static final String VALID = "{\"temperature\":21.5,\"humidity\":60,\"rainfall\":0}";

    @Autowired
    private MockMvc mvc;

    @MockBean
    private SensorRepository repository;

    @MockBean
    private RabbitTemplate rabbitTemplate;

    @BeforeEach
    void station() {
        when(repository.findStation("1")).thenReturn(Optional.of(new Station("1", "Tunis")));
    }

    private int postJson(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn().getResponse().getStatus();
    }

    private void expect(int expected, int actual) {
        org.junit.jupiter.api.Assertions.assertEquals(expected, actual);
    }

    @Test
    void storesMeasurementUnderPathStationWithTimestamp() throws Exception {
        expect(201, postJson("/api/stations/1/measurements", VALID.replace("{", "{\"stationId\":\"2\",")));
        verify(repository).saveMeasurement(argThat(m -> m.getStationId().equals("1") && m.getTimestamp() != null));
    }

    @Test
    void rejectsInvalidMeasurements() throws Exception {
        expect(400, postJson("/api/stations/1/measurements", "{}"));
        expect(400, postJson("/api/stations/1/measurements", VALID.replace("60", "101")));
        expect(400, postJson("/api/stations/1/measurements", VALID.replace("21.5", "\"NaN\"")));
        expect(404, postJson("/api/stations/9/measurements", VALID));
        verify(repository, never()).saveMeasurement(any());
        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void publishesMeasurement() throws Exception {
        expect(201, postJson("/api/stations/1/measurements", VALID));
        verify(rabbitTemplate).convertAndSend(eq("sensorQueue"), (Object) argThat(m -> m.toString().contains("\"stationId\":\"1\"") && m.toString().contains("\"temperature\":21.5")), any(MessagePostProcessor.class), any(CorrelationData.class));
    }

    @Test
    void keepsMeasurementWhenRabbitIsDown() throws Exception {
        doThrow(new AmqpConnectException(new java.net.ConnectException()))
                .when(rabbitTemplate).convertAndSend(any(String.class), any(Object.class), any(MessagePostProcessor.class), any(CorrelationData.class));
        expect(201, postJson("/api/stations/1/measurements", VALID));
        verify(repository).saveMeasurement(any());
    }

    @Test
    void createsStationOnce() throws Exception {
        expect(201, postJson("/api/stations", "{\"id\":\"2\",\"name\":\"Sousse\"}"));
        expect(409, postJson("/api/stations", "{\"id\":\"1\",\"name\":\"Autre\"}"));
        expect(400, postJson("/api/stations", "{\"id\":\"a\\\"b\",\"name\":\"X\"}"));
    }

    @Test
    void rejectsFluxInjectionAndBadIntervals() throws Exception {
        mvc.perform(get("/api/stations/{id}", "1\" or true")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/stations/1/measurements?from=2026-01-02T00:00:00Z&to=2026-01-01T00:00:00Z"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/stations/1/measurements?from=hier")).andExpect(status().isBadRequest());
    }

    @Test
    void reports503WhenInfluxIsDown() throws Exception {
        when(repository.findStations()).thenThrow(new InfluxException("down"));
        mvc.perform(get("/api/stations")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void allowsAngularOriginOnly() throws Exception {
        mvc.perform(options("/api/stations").header("Origin", "http://localhost:4200")
                .header("Access-Control-Request-Method", "POST"))
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
        mvc.perform(options("/api/stations").header("Origin", "http://evil.test")
                .header("Access-Control-Request-Method", "POST")).andExpect(status().isForbidden());
    }
}
