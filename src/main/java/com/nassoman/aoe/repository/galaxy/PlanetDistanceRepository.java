package com.nassoman.aoe.repository.galaxy;

import com.nassoman.aoe.model.galaxy.PlanetDistance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Distances between planets (reference data). Look up one pair with {@code findById(new PlanetDistance.Key(from, to))}.
 */
public interface PlanetDistanceRepository extends JpaRepository<PlanetDistance, PlanetDistance.Key> {

    List<PlanetDistance> findByKeyFromPlanetOrderByKeyToPlanet(int fromPlanet);
}
