package com.skytrack.forecast.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** Client OpenFeign de l'IoT Sensor Service : nom Eureka, aucune URL ni port en dur. */
@FeignClient(name = "iot-sensor-service")
public interface IotClient {

    @GetMapping("/api/stations/{id}")
    StationDto getStation(@PathVariable("id") String id);

    /** Mesures des dernières 24 h, triées par date (comportement par défaut de l'IoT Sensor Service). */
    @GetMapping("/api/stations/{id}/measurements")
    List<MeasurementDto> getMeasurements(@PathVariable("id") String id);
}
