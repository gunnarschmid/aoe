package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.GameTurn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Fleets per turn.
 */
public interface FleetRepository extends JpaRepository<Fleet, Long> {

    List<Fleet> findByTurn(GameTurn turn);

    List<Fleet> findByTurnAndOwner(GameTurn turn, Empire owner);

    List<Fleet> findByTurnAndDestinationPlanet(GameTurn turn, int destinationPlanet);

    List<Fleet> findByTurnAndDestinationPlanetAndTurnsRemaining(GameTurn turn, int destinationPlanet, int turnsRemaining);
}
