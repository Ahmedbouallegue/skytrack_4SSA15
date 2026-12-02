package com.skytrack.forecast.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.skytrack.forecast.entity.Forecast;

/** Accès à la collection MongoDB "forecasts". */
public interface ForecastRepository extends MongoRepository<Forecast, String> {

    List<Forecast> findByCityIdOrderByDateAsc(Long cityId);

    List<Forecast> findByDateOrderByCityIdAsc(LocalDate date);

    Optional<Forecast> findByCityIdAndDate(Long cityId, LocalDate date);

    boolean existsByCityIdAndDate(Long cityId, LocalDate date);
}
