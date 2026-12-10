package com.skytrack.forecast.controller;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.skytrack.forecast.exception.CityNotFoundException;
import com.skytrack.forecast.exception.ForecastAlreadyExistsException;
import com.skytrack.forecast.exception.InvalidRemoteResponseException;
import com.skytrack.forecast.exception.IotUnavailableException;
import com.skytrack.forecast.exception.StationNotFoundException;
import com.skytrack.forecast.exception.StationWithoutMeasurementException;
import com.skytrack.forecast.exception.ForecastNotFoundException;
import com.skytrack.forecast.exception.InvalidForecastException;
import com.skytrack.forecast.exception.LocationUnavailableException;

import jakarta.servlet.http.HttpServletRequest;

/** Traduit les exceptions en codes HTTP et en corps JSON {@link ApiError}. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ForecastNotFoundException.class)
    public ResponseEntity<ApiError> notFound(ForecastNotFoundException e, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, e.getMessage(), req, List.of());
    }

    @ExceptionHandler(CityNotFoundException.class)
    public ResponseEntity<ApiError> cityNotFound(CityNotFoundException e, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, e.getMessage(), req, List.of());
    }

    @ExceptionHandler(LocationUnavailableException.class)
    public ResponseEntity<ApiError> locationUnavailable(LocationUnavailableException e, HttpServletRequest req) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), req, List.of());
    }

    @ExceptionHandler(StationNotFoundException.class)
    public ResponseEntity<ApiError> stationNotFound(StationNotFoundException e, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, e.getMessage(), req, List.of());
    }

    @ExceptionHandler(StationWithoutMeasurementException.class)
    public ResponseEntity<ApiError> stationWithoutMeasurement(StationWithoutMeasurementException e,
                                                              HttpServletRequest req) {
        return build(HttpStatus.CONFLICT, e.getMessage(), req, List.of());
    }

    @ExceptionHandler(IotUnavailableException.class)
    public ResponseEntity<ApiError> iotUnavailable(IotUnavailableException e, HttpServletRequest req) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), req, List.of());
    }

    @ExceptionHandler(InvalidRemoteResponseException.class)
    public ResponseEntity<ApiError> badGateway(InvalidRemoteResponseException e, HttpServletRequest req) {
        return build(HttpStatus.BAD_GATEWAY, e.getMessage(), req, List.of());
    }

    @ExceptionHandler(ForecastAlreadyExistsException.class)
    public ResponseEntity<ApiError> conflict(ForecastAlreadyExistsException e, HttpServletRequest req) {
        return build(HttpStatus.CONFLICT, e.getMessage(), req, List.of());
    }

    @ExceptionHandler(InvalidForecastException.class)
    public ResponseEntity<ApiError> invalid(InvalidForecastException e, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, e.getMessage(), req, List.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> validation(MethodArgumentNotValidException e, HttpServletRequest req) {
        List<String> details = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " : " + f.getDefaultMessage())
                .sorted()
                .toList();
        return build(HttpStatus.BAD_REQUEST, "Données invalides", req, details);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> unreadable(Exception e, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, "Requête mal formée (JSON, date ou nombre invalide)", req, List.of());
    }

    private static ResponseEntity<ApiError> build(HttpStatus status, String message, HttpServletRequest req,
                                                  List<String> details) {
        ApiError body = new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), message,
                req.getRequestURI(), details);
        return ResponseEntity.status(status).body(body);
    }
}
