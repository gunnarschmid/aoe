package com.nassoman.aoe.repository.galaxy;

import com.nassoman.aoe.model.galaxy.CargoType;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Cargo ship types C0-C9 (reference data).
 */
public interface CargoTypeRepository extends JpaRepository<CargoType, String> {
}
