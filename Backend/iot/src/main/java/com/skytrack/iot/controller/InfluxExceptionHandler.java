package com.skytrack.iot.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.influxdb.exceptions.BadRequestException;
import com.influxdb.exceptions.InfluxException;
import com.influxdb.exceptions.UnprocessableEntityException;

@RestControllerAdvice
public class InfluxExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(InfluxExceptionHandler.class);

    // InfluxDB rejects timestamps outside 1677-2262
    @ExceptionHandler({BadRequestException.class, UnprocessableEntityException.class})
    public ProblemDetail rejected(InfluxException e) {
        log.warn("InfluxDB a refusé la requête", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Requête refusée par InfluxDB");
    }

    @ExceptionHandler(InfluxException.class)
    public ProblemDetail unavailable(InfluxException e) {
        log.error("InfluxDB indisponible", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "InfluxDB indisponible");
    }
}
