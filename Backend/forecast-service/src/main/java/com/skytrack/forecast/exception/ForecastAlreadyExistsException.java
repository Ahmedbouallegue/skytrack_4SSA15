package com.skytrack.forecast.exception;

import java.time.LocalDate;

/** Une prévision existe déjà pour cette ville et cette date → 409. */
public class ForecastAlreadyExistsException extends RuntimeException {

    public ForecastAlreadyExistsException(Long cityId, LocalDate date) {
        super("Une prévision existe déjà pour la ville " + cityId + " à la date " + date);
    }
}
