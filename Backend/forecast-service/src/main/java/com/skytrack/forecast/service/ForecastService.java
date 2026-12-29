package com.skytrack.forecast.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import com.skytrack.forecast.dto.ForecastRequest;
import com.skytrack.forecast.dto.WeatherDetailRequest;
import com.skytrack.forecast.entity.Forecast;
import com.skytrack.forecast.entity.WeatherDetail;
import com.skytrack.forecast.exception.ForecastAlreadyExistsException;
import com.skytrack.forecast.exception.ForecastNotFoundException;
import com.skytrack.forecast.exception.InvalidForecastException;
import com.skytrack.forecast.repository.ForecastRepository;

/** R?gles m?tier des pr?visions. */
@Service
public class ForecastService {

    private final ForecastRepository repository;

    private final CityReference cities;

    public ForecastService(ForecastRepository repository, CityReference cities) {
        this.repository = repository;
        this.cities = cities;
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

    public Details details(String id) {
        Forecast forecast = findById(id);
        return new Details(forecast, cities.require(forecast.getCityId()));
    }

    public record Details(Forecast forecast, com.skytrack.forecast.client.LocationClient.City city) { }

    public Forecast create(ForecastRequest request) {
        if (repository.existsByCityIdAndDate(request.cityId(), request.date())) {
            throw new ForecastAlreadyExistsException(request.cityId(), request.date());
        }
        cities.require(request.cityId());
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
        cities.require(request.cityId());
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
