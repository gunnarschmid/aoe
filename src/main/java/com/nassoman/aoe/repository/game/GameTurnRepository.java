package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Turns of a game.
 */
public interface GameTurnRepository extends JpaRepository<GameTurn, Long> {

    Optional<GameTurn> findByGameAndTurnNumber(Game game, int turnNumber);

    Optional<GameTurn> findTopByGameOrderByTurnNumberDesc(Game game);

    Optional<GameTurn> findTopByGameAndStatusOrderByTurnNumberDesc(Game game, TurnStatus status);

    List<GameTurn> findByGameOrderByTurnNumber(Game game);
}
