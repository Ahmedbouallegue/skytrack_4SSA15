package com.skytrack.forecast.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import com.skytrack.forecast.client.CityDto;
import com.skytrack.forecast.client.LocationGateway;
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
 * Communication avec le Location Service (OpenFeign, via {@link LocationGateway}) :
 * - création : le cityId doit exister (404 sinon, 503 si Location est indisponible) ;
 * - lecture enrichie : ajoute le nom de la ville (null si Location est indisponible).
 */
@Service
public class ForecastService {

    private final ForecastRepository repository;
    private final LocationGateway locationGateway;

    public ForecastService(ForecastRepository repository, LocationGateway locationGateway) {
        this.repository = repository;
        this.locationGateway = locationGateway;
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

    /** Prévision + nom de la ville. Mode dégradé : cityName = null si Location ne répond pas. */
    public ForecastDetailsResponse findDetailsById(String id) {
        Forecast forecast = findById(id);
        String cityName;
        try {
            cityName = locationGateway.findCity(forecast.getCityId()).map(CityDto::name).orElse(null);
        } catch (LocationUnavailableException e) {
            cityName = null;
        }
        return ForecastDetailsResponse.of(forecast, cityName);
    }

    public Forecast create(ForecastRequest request) {
        if (repository.existsByCityIdAndDate(request.cityId(), request.date())) {
            throw new ForecastAlreadyExistsException(request.cityId(), request.date());
        }
        // Appel synchrone au Location Service : on n'enregistre pas une prévision pour une ville inconnue
        if (locationGateway.findCity(request.cityId()).isEmpty()) {
            throw new CityNotFoundException(request.cityId());
        }
        Forecast forecast = new Forecast(request.cityId(), request.date(), request.summary(),
                toWeatherDetail(request.weatherDetail()));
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
        forecast.setDate(request.date());
        forecast.setSummary(request.summary());
        forecast.setWeatherDetail(toWeatherDetail(request.weatherDetail()));
        return save(forecast);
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
