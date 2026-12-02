package com.skytrack.location.service;

import com.skytrack.location.dto.RegionRequest;
import com.skytrack.location.dto.RegionResponse;
import com.skytrack.location.exception.ConflictException;
import com.skytrack.location.exception.ResourceNotFoundException;
import com.skytrack.location.model.Region;
import com.skytrack.location.repository.CityRepository;
import com.skytrack.location.repository.RegionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Business logic for managing geographical regions.
 */
@Service
public class RegionService {

    private final RegionRepository regionRepository;
    private final CityRepository cityRepository;

    public RegionService(RegionRepository regionRepository, CityRepository cityRepository) {
        this.regionRepository = regionRepository;
        this.cityRepository = cityRepository;
    }

    @Transactional
    public RegionResponse create(RegionRequest request) {
        String name = request.name().trim();
        String country = request.country().trim();

        if (regionRepository.existsByNameIgnoreCaseAndCountryIgnoreCase(name, country)) {
            throw new ConflictException("Region '%s' already exists in '%s'".formatted(name, country));
        }

        Region saved = regionRepository.save(new Region(name, country));
        return RegionResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<RegionResponse> findAll(String country) {
        List<Region> regions = (country != null && !country.isBlank())
                ? regionRepository.findByCountryIgnoreCaseOrderByNameAsc(country.trim())
                : regionRepository.findAllByOrderByNameAsc();
        return regions.stream().map(RegionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public RegionResponse findById(Long id) {
        return RegionResponse.from(getEntityById(id));
    }

    @Transactional(readOnly = true)
    public Region getEntityById(Long id) {
        return regionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Region not found with id: " + id));
    }

    @Transactional
    public RegionResponse update(Long id, RegionRequest request) {
        Region region = getEntityById(id);
        String name = request.name().trim();
        String country = request.country().trim();

        if (regionRepository.existsByNameIgnoreCaseAndCountryIgnoreCaseAndIdNot(name, country, id)) {
            throw new ConflictException("Region '%s' already exists in '%s'".formatted(name, country));
        }

        region.setName(name);
        region.setCountry(country);
        return RegionResponse.from(regionRepository.save(region));
    }

    @Transactional
    public void delete(Long id) {
        if (!regionRepository.existsById(id)) {
            throw new ResourceNotFoundException("Region not found with id: " + id);
        }
        if (cityRepository.existsByRegionId(id)) {
            throw new ConflictException("Cannot delete region " + id + " while cities are still assigned to it");
        }
        regionRepository.deleteById(id);
    }
}
