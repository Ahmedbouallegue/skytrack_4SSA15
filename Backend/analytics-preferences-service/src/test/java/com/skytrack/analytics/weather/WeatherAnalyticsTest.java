package com.skytrack.analytics.weather;

import com.skytrack.analytics.client.IotClient;
import com.skytrack.analytics.preference.model.UserPreference;
import com.skytrack.analytics.preference.repository.UserPreferenceRepository;
import feign.FeignException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class WeatherAnalyticsTest {
    private final Instant from = Instant.parse("2026-12-01T00:00:00Z");
    private final Instant to = from.plusSeconds(3600);
    private final IotClient iot = mock(IotClient.class);
    private final UserPreferenceRepository preferences = mock(UserPreferenceRepository.class);
    private final WeatherAnalytics analytics = new WeatherAnalytics(iot, preferences);
    private final IotClient.Station station = new IotClient.Station("s-1", "Test station");

    @Test
    void readsStationAndHistoryAndConvertsTheAuthenticatedUsersPreference() {
        when(iot.stations()).thenReturn(List.of(station));
        when(iot.station("s-1")).thenReturn(station);
        when(iot.measurements("s-1", from.toString(), to.toString())).thenReturn(List.of(
                new IotClient.Measurement(from.plusSeconds(10), "s-1", 30d, 60d, 2d),
                new IotClient.Measurement(from, "s-1", 10d, 40d, 5d)));
        when(preferences.findByUserId("owner")).thenReturn(Optional.of(
                UserPreference.builder().temperatureUnit("FAHRENHEIT").build()));

        assertThat(analytics.stations()).containsExactly(station);
        var imperial = analytics.summarize("s-1", from, to, "owner");
        assertThat(imperial.temperatureUnit()).isEqualTo("FAHRENHEIT");
        assertThat(imperial.averageTemperature()).isEqualTo(68d);
        assertThat(imperial.minimumTemperature()).isEqualTo(50d);
        assertThat(imperial.maximumTemperature()).isEqualTo(86d);
        assertThat(imperial.averageHumidity()).isEqualTo(50d);
        assertThat(imperial.totalRainfall()).isNull();
        assertThat(imperial.measurementCount()).isEqualTo(2);
        assertThat(imperial.points()).extracting(WeatherAnalytics.Point::timestamp).containsExactly(from, from.plusSeconds(10));
        assertThat(analytics.summarize("s-1", from, to, "other").averageTemperature()).isEqualTo(20d);
    }

    @Test
    void distinguishesEmptyHistoryFromMissingStationsAndUnavailableProviders() {
        when(iot.station("s-1")).thenReturn(station);
        when(iot.measurements("s-1", from.toString(), to.toString())).thenReturn(List.of());
        var empty = analytics.summarize("s-1", from, to, "owner");
        assertThat(empty.measurementCount()).isZero();
        assertThat(empty.averageTemperature()).isNull();
        assertThat(empty.points()).isEmpty();

        when(iot.station("missing")).thenThrow(mock(FeignException.NotFound.class));
        assertThatThrownBy(() -> analytics.station("missing"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        var unavailable = mock(FeignException.class);
        when(unavailable.status()).thenReturn(503);
        when(iot.station("s-1")).thenThrow(unavailable);
        assertThatThrownBy(() -> analytics.station("s-1"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    }

    @Test
    void rejectsInvalidRangeBeforeCallingIotAndRejectsInvalidRemoteMeasurements() {
        assertThatThrownBy(() -> analytics.summarize("s-1", to, from, "owner"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(iot);
        when(iot.station("s-1")).thenReturn(station);
        when(iot.measurements("s-1", from.toString(), to.toString())).thenReturn(List.of(
                new IotClient.Measurement(to, "s-1", 10d, 40d, 0d)));
        assertThatThrownBy(() -> analytics.summarize("s-1", from, to, "owner"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }
}
