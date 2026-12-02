package com.skytrack.location.repository;

import com.skytrack.location.model.City;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CityRepository extends JpaRepository<City, Long> {

    @Override
    @EntityGraph(attributePaths = "region")
    Optional<City> findById(Long id);

    @EntityGraph(attributePaths = "region")
    List<City> findAllByOrderByNameAsc();

    @EntityGraph(attributePaths = "region")
    List<City> findByRegionIdOrderByNameAsc(Long regionId);

    @EntityGraph(attributePaths = "region")
    List<City> findByNameContainingIgnoreCaseOrderByNameAsc(String name);

    @EntityGraph(attributePaths = "region")
    List<City> findByRegionIdAndNameContainingIgnoreCaseOrderByNameAsc(Long regionId, String name);

    boolean existsByRegionId(Long regionId);

    boolean existsByNameIgnoreCaseAndRegionId(String name, Long regionId);

    boolean existsByNameIgnoreCaseAndRegionIdAndIdNot(String name, Long regionId, Long id);
}
