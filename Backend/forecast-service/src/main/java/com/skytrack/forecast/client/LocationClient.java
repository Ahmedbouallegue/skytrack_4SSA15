package com.skytrack.forecast.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "location-service", configuration = CallerBearer.class)
public interface LocationClient {
    @GetMapping("/api/cities/{id}")
    City get(@PathVariable("id") Long id);

    @JsonIgnoreProperties(ignoreUnknown = true)
    record City(Long id, String name, Double latitude, Double longitude, Long regionId,
                String regionName, String country) { }
}
