package com.skytrack.analytics.client;

import java.time.Instant;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "iot-sensor-service", configuration = CallerBearer.class)
public interface IotClient {
    @GetMapping("/api/stations")
    List<Station> stations();

    @GetMapping("/api/stations/{id}")
    Station station(@PathVariable("id") String id);

    @GetMapping("/api/stations/{id}/measurements")
    List<Measurement> measurements(@PathVariable("id") String id,
                                   @RequestParam("from") String from, @RequestParam("to") String to);

    record Station(String id, String name) { }

    record Measurement(Instant timestamp, String stationId, Double temperature, Double humidity, Double rainfall) { }
}
