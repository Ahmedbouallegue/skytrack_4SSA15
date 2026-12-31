package com.skytrack.forecast.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import com.skytrack.forecast.client.CityDto;
import com.skytrack.forecast.client.LocationGateway;
import com.skytrack.forecast.client.IotGateway;
import com.skytrack.forecast.client.MeasurementDto;
import com.skytrack.forecast.client.StationDto;
import com.skytrack.forecast.exception.InvalidRemoteResponseException;
import com.skytrack.forecast.exception.IotUnavailableException;
import com.skytrack.forecast.exception.StationNotFoundException;
import com.skytrack.forecast.exception.StationWithoutMeasurementException;
import com.skytrack.forecast.dto.ForecastDetailsResponse;
import com.skytrack.forecast.dto.ForecastRequest;
import com.skytrack.forecast.dto.WeatherDetailRequest;
import com.skytrack.forecast.entity.Forecast;
import com.skytrack.forecast.entity.WeatherDetail;
import com.skytrack.forecast.exception.CityNotFoundException;
import com.skytrack.forecast.exception.ForecastAlreadyExistsException;
import com.skytrack.forecast.exception.ForecastNotFoundException;
import com.skytrack.forecast.exception.InvalidForecastException;
import com.skytrack.forecast.exception.LocationUnavailableException;
import com.skytrack.forecast.repository.ForecastRepository;

/**
 * Règles métier des prévisions.
 *
 * Communication synchrone (OpenFeign) avec deux services, via {@link LocationGateway} et {@link IotGateway} :
 * - création / modification : la ville doit exister (404 sinon, 503 si Location est indisponible) ;
 *   la station éventuelle doit exister et avoir mesuré depuis 24 h (404 / 409, 503 si l'IoT est indisponible) ;
 * - lecture enrichie : nom de la ville + station et dernière mesure (null si le service est indisponible).
 */
@Service
public class ForecastService {

    private final ForecastRepository repository;
    private final LocationGateway locationGateway;
    private final IotGateway iotGateway;

    public ForecastService(ForecastRepository repository, LocationGateway locationGateway, IotGateway iotGateway) {
        this.repository = repository;
        this.locationGateway = locationGateway;
        this.iotGateway = iotGateway;
    }

    /** Liste, avec filtres optionnels par ville et/ou par date. */
    public List<Forecast> findAll(Long cityId, LocalDate date) {
        if (cityId != null && date != null) {
            return repository.findByCityIdAndDate(cityId, date).map(List::of).orElse(List.of());
        }
        if (cityId != null) {
            return repository.findByCityIdOrderByDateAsc(cityId);
        }
        if (date != null) {
            return repository.findByDateOrderByCityIdAsc(date);
        }
        return repository.findAll();
    }

    public Forecast findById(String id) {
        return repository.findById(id).orElseThrow(() -> new ForecastNotFoundException(id));
    }

    /**
     * Prévision enrichie par deux appels Feign : nom de la ville (Location) et station + dernière mesure (IoT).
     * Mode dégradé : les champs distants valent null si le service correspondant ne répond pas.
     */
    public ForecastDetailsResponse findDetailsById(String id) {
        Forecast forecast = findById(id);
        String cityName;
        try {
            cityName = locationGateway.findCity(forecast.getCityId()).map(CityDto::name).orElse(null);
        } catch (LocationUnavailableException | InvalidRemoteResponseException e) {
            cityName = null;
        }
        StationDto station = null;
        MeasurementDto latest = null;
        if (forecast.getStationId() != null) {
            try {
                station = iotGateway.findStation(forecast.getStationId()).orElse(null);
                latest = station == null ? null : iotGateway.latestMeasurement(forecast.getStationId()).orElse(null);
            } catch (IotUnavailableException | InvalidRemoteResponseException e) {
                station = null;
                latest = null;
            }
        }
        return ForecastDetailsResponse.of(forecast, cityName, station, latest);
    }

    /**
     * Règles de création :
     * 1. une seule prévision par ville et par date (409) ;
     * 2. la ville doit exister dans le Location Service (404, 503 s'il ne répond pas) ;
     * 3. si une station est indiquée, elle doit exister dans l'IoT Sensor Service (404) ;
     * 4. et avoir envoyé au moins une mesure depuis 24 h (409, 503 si l'IoT ne répond pas).
     */
    public Forecast create(ForecastRequest request) {
        if (repository.existsByCityIdAndDate(request.cityId(), request.date())) {
            throw new ForecastAlreadyExistsException(request.cityId(), request.date());
        }
        requireCity(request.cityId());
        requireActiveStation(request.stationId());
        Forecast forecast = new Forecast(request.cityId(), request.date(), request.summary(),
                toWeatherDetail(request.weatherDetail()));
        forecast.setStationId(request.stationId());
        return save(forecast);
    }

    /** Le cityId n'est pas modifiable : pour une autre ville, on crée une nouvelle prévision. */
    public Forecast update(String id, ForecastRequest request) {
        Forecast forecast = findById(id);
        if (!Objects.equals(forecast.getCityId(), request.cityId())) {
            throw new InvalidForecastException("cityId n'est pas modifiable (actuel : " + forecast.getCityId() + ")");
        }
        if (!Objects.equals(forecast.getDate(), request.date())
                && repository.existsByCityIdAndDate(request.cityId(), request.date())) {
            throw new ForecastAlreadyExistsException(request.cityId(), request.date());
        }
        // La ville a pu être supprimée depuis la création : on revérifie avant d'enregistrer
        requireCity(request.cityId());
        forecast.setDate(request.date());
        forecast.setSummary(request.summary());
        forecast.setWeatherDetail(toWeatherDetail(request.weatherDetail()));
        if (!Objects.equals(forecast.getStationId(), request.stationId())) {
            requireActiveStation(request.stationId());
            forecast.setStationId(request.stationId());
        }
        return save(forecast);
    }

    /** Appel synchrone au Location Service : pas de prévision pour une ville inconnue (404, 503 s'il ne répond pas). */
    private void requireCity(Long cityId) {
        if (locationGateway.findCity(cityId).isEmpty()) {
            throw new CityNotFoundException(cityId);
        }
    }

    /** Appel synchrone à l'IoT Sensor Service : station existante et active (mesure depuis 24 h). */
    private void requireActiveStation(String stationId) {
        if (stationId == null) {
            return;
        }
        if (iotGateway.findStation(stationId).isEmpty()) {
            throw new StationNotFoundException(stationId);
        }
        if (iotGateway.latestMeasurement(stationId).isEmpty()) {
            throw new StationWithoutMeasurementException(stationId);
        }
    }

    public void delete(String id) {
        if (!repository.existsById(id)) {
            throw new ForecastNotFoundException(id);
        }
        repository.deleteById(id);
    }

    /** L'index unique (cityId, date) protège aussi contre deux créations simultanées. */
    private Forecast save(Forecast forecast) {
        try {
            return repository.save(forecast);
        } catch (DuplicateKeyException e) {
            throw new ForecastAlreadyExistsException(forecast.getCityId(), forecast.getDate());
        }
    }

    private static WeatherDetail toWeatherDetail(WeatherDetailRequest w) {
        return new WeatherDetail(w.temperature(), w.humidity(), w.windSpeed(), w.pressure());
    }
}
