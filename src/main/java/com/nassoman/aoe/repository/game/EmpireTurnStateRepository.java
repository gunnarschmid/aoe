package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.GameTurn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Empire snapshots per turn.
 */
public interface EmpireTurnStateRepository extends JpaRepository<EmpireTurnState, Long> {

    Optional<EmpireTurnState> findByEmpireAndTurn(Empire empire, GameTurn turn);

    List<EmpireTurnState> findByTurn(GameTurn turn);
}
