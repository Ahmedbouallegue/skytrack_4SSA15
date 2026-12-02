package com.skytrack.location.service;

import com.skytrack.location.dto.CityRequest;
import com.skytrack.location.dto.CityResponse;
import com.skytrack.location.exception.ConflictException;
import com.skytrack.location.exception.ResourceNotFoundException;
import com.skytrack.location.model.City;
import com.skytrack.location.model.Region;
import com.skytrack.location.repository.CityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Business logic for managing cities and their parent region association.
 */
@Service
public class CityService {

    private final CityRepository cityRepository;
    private final RegionService regionService;

    public CityService(CityRepository cityRepository, RegionService regionService) {
        this.cityRepository = cityRepository;
        this.regionService = regionService;
    }

    @Transactional
    public CityResponse create(CityRequest request) {
        Region region = regionService.getEntityById(request.regionId());
        String name = request.name().trim();

        if (cityRepository.existsByNameIgnoreCaseAndRegionId(name, region.getId())) {
            throw new ConflictException("City '%s' already exists in region %d".formatted(name, region.getId()));
        }

        City city = new City(name, request.latitude(), request.longitude(), region);
        return CityResponse.from(cityRepository.save(city));
    }

    @Transactional(readOnly = true)
    public List<CityResponse> findAll(Long regionId, String name) {
        boolean hasRegion = regionId != null;
        boolean hasName = name != null && !name.isBlank();

        List<City> cities;
        if (hasRegion && hasName) {
            cities = cityRepository.findByRegionIdAndNameContainingIgnoreCaseOrderByNameAsc(regionId, name.trim());
        } else if (hasRegion) {
            cities = cityRepository.findByRegionIdOrderByNameAsc(regionId);
        } else if (hasName) {
            cities = cityRepository.findByNameContainingIgnoreCaseOrderByNameAsc(name.trim());
        } else {
            cities = cityRepository.findAllByOrderByNameAsc();
        }
        return cities.stream().map(CityResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<CityResponse> findByRegionId(Long regionId) {
        regionService.getEntityById(regionId);
        return cityRepository.findByRegionIdOrderByNameAsc(regionId)
                .stream()
                .map(CityResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CityResponse findById(Long id) {
        City city = cityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("City not found with id: " + id));
        return CityResponse.from(city);
    }

    @Transactional
    public CityResponse update(Long id, CityRequest request) {
        City city = cityRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("City not found with id: " + id));
        Region region = regionService.getEntityById(request.regionId());
        String name = request.name().trim();

        if (cityRepository.existsByNameIgnoreCaseAndRegionIdAndIdNot(name, region.getId(), id)) {
            throw new ConflictException("City '%s' already exists in region %d".formatted(name, region.getId()));
        }

        city.setName(name);
        city.setLatitude(request.latitude());
        city.setLongitude(request.longitude());
        city.setRegion(region);
        return CityResponse.from(cityRepository.save(city));
    }

    @Transactional
    public void delete(Long id) {
        if (!cityRepository.existsById(id)) {
            throw new ResourceNotFoundException("City not found with id: " + id);
        }
        cityRepository.deleteById(id);
    }
}
