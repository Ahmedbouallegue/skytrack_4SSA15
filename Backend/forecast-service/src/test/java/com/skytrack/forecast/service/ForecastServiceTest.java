package com.skytrack.forecast.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.skytrack.forecast.client.CityDto;
import com.skytrack.forecast.client.IotGateway;
import com.skytrack.forecast.client.LocationGateway;
import com.skytrack.forecast.client.MeasurementDto;
import com.skytrack.forecast.client.StationDto;
import com.skytrack.forecast.dto.ForecastDetailsResponse;
import com.skytrack.forecast.dto.ForecastRequest;
import com.skytrack.forecast.dto.WeatherDetailRequest;
import com.skytrack.forecast.entity.Forecast;
import com.skytrack.forecast.entity.WeatherDetail;
import com.skytrack.forecast.exception.CityNotFoundException;
import com.skytrack.forecast.exception.ForecastAlreadyExistsException;
import com.skytrack.forecast.exception.IotUnavailableException;
import com.skytrack.forecast.exception.StationNotFoundException;
import com.skytrack.forecast.exception.StationWithoutMeasurementException;
import com.skytrack.forecast.exception.ForecastNotFoundException;
import com.skytrack.forecast.exception.InvalidForecastException;
import com.skytrack.forecast.exception.LocationUnavailableException;
import com.skytrack.forecast.repository.ForecastRepository;

class ForecastServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 27);

    private ForecastRepository repository;
    private LocationGateway locationGateway;
    private IotGateway iotGateway;
    private ForecastService service;

    @BeforeEach
    void setUp() {
        repository = mock(ForecastRepository.class);
        locationGateway = mock(LocationGateway.class);
        iotGateway = mock(IotGateway.class);
        service = new ForecastService(repository, locationGateway, iotGateway);
        // Par défaut, la ville 1 existe dans le Location Service
        when(locationGateway.findCity(1L)).thenReturn(Optional.of(new CityDto(1L, "Tunis", "Tunisie")));
        when(repository.save(any(Forecast.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static ForecastRequest request(long cityId, LocalDate date) {
        return new ForecastRequest(cityId, date, "Ensoleillé", new WeatherDetailRequest(22.4, 58.0, 14.0, 1016.0));
    }

    @Test
    void createSavesForecastWithEmbeddedDetail() {
        when(repository.existsByCityIdAndDate(1L, DAY)).thenReturn(false);

        Forecast created = service.create(request(1, DAY));

        assertThat(created.getCityId()).isEqualTo(1L);
        assertThat(created.getWeatherDetail().getHumidity()).isEqualTo(58.0);
        verify(locationGateway).findCity(1L);
    }

    @Test
    void createRefusesSecondForecastForSameCityAndDate() {
        when(repository.existsByCityIdAndDate(1L, DAY)).thenReturn(true);

        assertThatThrownBy(() -> service.create(request(1, DAY)))
                .isInstanceOf(ForecastAlreadyExistsException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void findByIdThrowsWhenMissing() {
        when(repository.findById("x")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById("x")).isInstanceOf(ForecastNotFoundException.class);
    }

    @Test
    void updateRefusesCityChange() {
        Forecast existing = new Forecast(1L, DAY, "Nuageux", new WeatherDetail(18.0, 70.0, 10.0, 1010.0));
        when(repository.findById("f1")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.update("f1", request(2, DAY)))
                .isInstanceOf(InvalidForecastException.class);
    }

    @Test
    void updateChangesSummaryAndDetail() {
        Forecast existing = new Forecast(1L, DAY, "Nuageux", new WeatherDetail(18.0, 70.0, 10.0, 1010.0));
        when(repository.findById("f1")).thenReturn(Optional.of(existing));

        Forecast updated = service.update("f1", request(1, DAY));

        assertThat(updated.getSummary()).isEqualTo("Ensoleillé");
        assertThat(updated.getWeatherDetail().getTemperature()).isEqualTo(22.4);
        verify(locationGateway).findCity(1L);
    }

    @Test
    void missingCityOrUnavailableLocationCannotPersistAChange() {
        Forecast existing = new Forecast(1L, DAY, "Nuageux", new WeatherDetail(18.0, 70.0, 10.0, 1010.0));
        when(repository.findById("f1")).thenReturn(Optional.of(existing));
        when(locationGateway.findCity(1L)).thenReturn(Optional.empty())
                .thenThrow(new LocationUnavailableException());

        assertThatThrownBy(() -> service.create(request(1, DAY))).isInstanceOf(CityNotFoundException.class);
        assertThatThrownBy(() -> service.update("f1", request(1, DAY))).isInstanceOf(LocationUnavailableException.class);
        verify(repository, never()).save(any());
        assertThat(existing.getSummary()).isEqualTo("Nuageux");
    }

    @Test
    void deleteThrowsWhenMissing() {
        when(repository.existsById("x")).thenReturn(false);

        assertThatThrownBy(() -> service.delete("x")).isInstanceOf(ForecastNotFoundException.class);
    }

    // --- Communication avec le Location Service (OpenFeign) ---

    @Test
    void createRefusesUnknownCity() {
        when(locationGateway.findCity(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request(99, DAY)))
                .isInstanceOf(CityNotFoundException.class)
                .hasMessageContaining("99");
        verify(repository, never()).save(any());
    }

    @Test
    void createRefusesWhenLocationServiceIsDown() {
        when(locationGateway.findCity(1L)).thenThrow(new LocationUnavailableException());

        assertThatThrownBy(() -> service.create(request(1, DAY)))
                .isInstanceOf(LocationUnavailableException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void createDoesNotCallLocationWhenForecastAlreadyExists() {
        when(repository.existsByCityIdAndDate(1L, DAY)).thenReturn(true);

        assertThatThrownBy(() -> service.create(request(1, DAY)))
                .isInstanceOf(ForecastAlreadyExistsException.class);
        verify(locationGateway, never()).findCity(any());
    }

    @Test
    void detailsContainCityName() {
        Forecast forecast = new Forecast(1L, DAY, "Ensoleillé", new WeatherDetail(22.4, 58.0, 14.0, 1016.0));
        when(repository.findById("f1")).thenReturn(Optional.of(forecast));

        ForecastDetailsResponse details = service.findDetailsById("f1");

        assertThat(details.cityName()).isEqualTo("Tunis");
        assertThat(details.cityId()).isEqualTo(1L);
    }

    @Test
    void detailsDegradeToNullCityNameWhenLocationServiceIsDown() {
        Forecast forecast = new Forecast(1L, DAY, "Ensoleillé", new WeatherDetail(22.4, 58.0, 14.0, 1016.0));
        when(repository.findById("f1")).thenReturn(Optional.of(forecast));
        when(locationGateway.findCity(1L)).thenThrow(new LocationUnavailableException());

        ForecastDetailsResponse details = service.findDetailsById("f1");

        assertThat(details.cityName()).isNull();
        assertThat(details.summary()).isEqualTo("Ensoleillé");
    }

    // ---- Station IoT (second client OpenFeign) ----

    private static ForecastRequest withStation(String stationId) {
        return new ForecastRequest(1L, DAY, "Ensoleillé", new WeatherDetailRequest(22.4, 58.0, 14.0, 1016.0), stationId);
    }

    private static final MeasurementDto MEASURE = new MeasurementDto(Instant.parse("2026-11-27T08:00:00Z"), "st-1",
            21.0, 60.0, 0.0);

    @Test
    void create_avecStationActive_enregistreLaStation() {
        when(iotGateway.findStation("st-1")).thenReturn(Optional.of(new StationDto("st-1", "Tunis-Carthage")));
        when(iotGateway.latestMeasurement("st-1")).thenReturn(Optional.of(MEASURE));

        Forecast created = service.create(withStation("st-1"));

        assertThat(created.getStationId()).isEqualTo("st-1");
    }

    @Test
    void create_stationInconnue_404() {
        when(iotGateway.findStation("st-9")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(withStation("st-9"))).isInstanceOf(StationNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void create_stationSansMesure_409() {
        when(iotGateway.findStation("st-1")).thenReturn(Optional.of(new StationDto("st-1", "Tunis-Carthage")));
        when(iotGateway.latestMeasurement("st-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(withStation("st-1")))
                .isInstanceOf(StationWithoutMeasurementException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void create_iotIndisponible_503() {
        when(iotGateway.findStation("st-1")).thenThrow(new IotUnavailableException());

        assertThatThrownBy(() -> service.create(withStation("st-1"))).isInstanceOf(IotUnavailableException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void create_sansStation_nAppellePasIot() {
        service.create(request(1, DAY));

        verify(iotGateway, never()).findStation(any());
    }

    @Test
    void details_enrichiParLocationEtIot() {
        Forecast f = new Forecast(1L, DAY, "Ensoleillé", new WeatherDetail(22.4, 58.0, 14.0, 1016.0));
        f.setStationId("st-1");
        when(repository.findById("f1")).thenReturn(Optional.of(f));
        when(iotGateway.findStation("st-1")).thenReturn(Optional.of(new StationDto("st-1", "Tunis-Carthage")));
        when(iotGateway.latestMeasurement("st-1")).thenReturn(Optional.of(MEASURE));

        ForecastDetailsResponse details = service.findDetailsById("f1");

        assertThat(details.cityName()).isEqualTo("Tunis");
        assertThat(details.station().name()).isEqualTo("Tunis-Carthage");
        assertThat(details.latestMeasurement().temperature()).isEqualTo(21.0);
    }

    @Test
    void details_iotIndisponible_modeDegrade() {
        Forecast f = new Forecast(1L, DAY, "Ensoleillé", new WeatherDetail(22.4, 58.0, 14.0, 1016.0));
        f.setStationId("st-1");
        when(repository.findById("f1")).thenReturn(Optional.of(f));
        when(iotGateway.findStation("st-1")).thenThrow(new IotUnavailableException());

        ForecastDetailsResponse details = service.findDetailsById("f1");

        assertThat(details.stationId()).isEqualTo("st-1");
        assertThat(details.station()).isNull();
        assertThat(details.cityName()).isEqualTo("Tunis");
    }
}
