package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.CargoShipment;
import com.nassoman.aoe.model.game.GameTurn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Cargo shipments per turn.
 */
public interface CargoShipmentRepository extends JpaRepository<CargoShipment, Long> {

    List<CargoShipment> findByTurn(GameTurn turn);

    List<CargoShipment> findByTurnAndDestinationPlanet(GameTurn turn, int destinationPlanet);
}
