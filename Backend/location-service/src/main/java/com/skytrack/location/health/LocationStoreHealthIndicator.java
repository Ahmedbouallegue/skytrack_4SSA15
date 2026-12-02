package com.skytrack.location.health;

import com.skytrack.location.repository.CityRepository;
import com.skytrack.location.repository.RegionRepository;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Reports PostgreSQL location store availability and record counts to Spring Boot Actuator.
 */
@Component("locationStore")
public class LocationStoreHealthIndicator implements HealthIndicator {

    private final RegionRepository regionRepository;
    private final CityRepository cityRepository;

    public LocationStoreHealthIndicator(RegionRepository regionRepository, CityRepository cityRepository) {
        this.regionRepository = regionRepository;
        this.cityRepository = cityRepository;
    }

    @Override
    public Health health() {
        try {
            long regionCount = regionRepository.count();
            long cityCount = cityRepository.count();
            return Health.up()
                    .withDetail("regionCount", regionCount)
                    .withDetail("cityCount", cityCount)
                    .build();
        } catch (Exception ex) {
            return Health.down(ex).build();
        }
    }
}
