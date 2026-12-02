package com.skytrack.location;

import com.skytrack.location.dto.CityRequest;
import com.skytrack.location.dto.CityResponse;
import com.skytrack.location.dto.RegionRequest;
import com.skytrack.location.dto.RegionResponse;
import com.skytrack.location.exception.ConflictException;
import com.skytrack.location.exception.ResourceNotFoundException;
import com.skytrack.location.health.LocationStoreHealthIndicator;
import com.skytrack.location.service.CityService;
import com.skytrack.location.service.RegionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class LocationServiceIntegrationTest {

    @Autowired
    private RegionService regionService;

    @Autowired
    private CityService cityService;

    @Autowired
    private LocationStoreHealthIndicator healthIndicator;

    @Test
    void crudFlowAndHealthIndicator() {
        RegionResponse region = regionService.create(new RegionRequest("Grand Tunis", "Tunisia"));
        assertThat(region.id()).isNotNull();

        CityResponse tunis = cityService.create(new CityRequest("Tunis", 36.8065, 10.1815, region.id()));
        CityResponse ariana = cityService.create(new CityRequest("Ariana", 36.8665, 10.1647, region.id()));

        List<CityResponse> regionCities = cityService.findByRegionId(region.id());
        assertThat(regionCities).extracting(CityResponse::name).containsExactly("Ariana", "Tunis");

        CityResponse loaded = cityService.findById(tunis.id());
        assertThat(loaded.regionId()).isEqualTo(region.id());
        assertThat(loaded.regionName()).isEqualTo("Grand Tunis");
        assertThat(loaded.country()).isEqualTo("Tunisia");

        var health = healthIndicator.health();
        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails()).containsEntry("regionCount", 1L);
        assertThat(health.getDetails()).containsEntry("cityCount", 2L);

        assertThatThrownBy(() -> regionService.delete(region.id()))
                .isInstanceOf(ConflictException.class);

        cityService.delete(tunis.id());
        cityService.delete(ariana.id());
        regionService.delete(region.id());

        assertThatThrownBy(() -> cityService.findById(tunis.id()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void duplicateRegionAndCityThrowConflict() {
        RegionResponse region = regionService.create(new RegionRequest("Sousse", "Tunisia"));

        assertThatThrownBy(() -> regionService.create(new RegionRequest("sousse", "tunisia")))
                .isInstanceOf(ConflictException.class);

        cityService.create(new CityRequest("Sousse", 35.8256, 10.6369, region.id()));

        assertThatThrownBy(() -> cityService.create(new CityRequest("sousse", 35.82, 10.63, region.id())))
                .isInstanceOf(ConflictException.class);
    }
}
