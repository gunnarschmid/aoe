package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Planet snapshots per turn.
 */
public interface PlanetTurnStateRepository extends JpaRepository<PlanetTurnState, Long> {

    List<PlanetTurnState> findByTurnOrderByPlanetNumber(GameTurn turn);

    Optional<PlanetTurnState> findByTurnAndPlanetNumber(GameTurn turn, int planetNumber);

    List<PlanetTurnState> findByTurnAndOwnerOrderByPlanetNumber(GameTurn turn, Empire owner);

    List<PlanetTurnState> findByTurnAndOwnerIsNullOrderByPlanetNumber(GameTurn turn);

    long countByTurnAndOwner(GameTurn turn, Empire owner);
}
