package com.nassoman.aoe.repository.galaxy;

import com.nassoman.aoe.model.galaxy.PlanetTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * The 40 planets (reference data).
 */
public interface PlanetTemplateRepository extends JpaRepository<PlanetTemplate, Integer> {

    List<PlanetTemplate> findAllByOrderByPlanetNumber();
}
