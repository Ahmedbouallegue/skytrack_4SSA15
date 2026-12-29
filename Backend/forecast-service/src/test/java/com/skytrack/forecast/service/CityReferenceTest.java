package com.skytrack.forecast.service;

import com.skytrack.forecast.client.LocationClient;
import feign.FeignException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class CityReferenceTest {
    @Test
    void resolvesLocationAndDistinguishesNotFoundUnavailableAndInvalidResponses() {
        var client = mock(LocationClient.class);
        var reference = new CityReference(client);
        var city = new LocationClient.City(1L, "Tunis", 36.8, 10.2, 3L, "Tunis", "Tunisia");
        when(client.get(1L)).thenReturn(city);
        assertThat(reference.require(1L)).isEqualTo(city);
        when(client.get(2L)).thenThrow(mock(FeignException.NotFound.class));
        assertStatus(reference, 2L, HttpStatus.NOT_FOUND);
        var unavailable = mock(FeignException.class);
        when(unavailable.status()).thenReturn(503);
        when(client.get(3L)).thenThrow(unavailable);
        assertStatus(reference, 3L, HttpStatus.SERVICE_UNAVAILABLE);
        when(client.get(4L)).thenReturn(city);
        assertStatus(reference, 4L, HttpStatus.BAD_GATEWAY);
    }

    private void assertStatus(CityReference reference, long id, HttpStatus status) {
        assertThatThrownBy(() -> reference.require(id)).isInstanceOfSatisfying(
                ResponseStatusException.class, error -> assertThat(error.getStatusCode()).isEqualTo(status));
    }
}
