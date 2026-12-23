package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/**
 * Turns of a game.
 */
public interface GameTurnRepository extends JpaRepository<GameTurn, Long> {

    Optional<GameTurn> findByGameAndTurnNumber(Game game, int turnNumber);

    Optional<GameTurn> findTopByGameOrderByTurnNumberDesc(Game game);

    Optional<GameTurn> findTopByGameAndStatusOrderByTurnNumberDesc(Game game, TurnStatus status);

    List<GameTurn> findByGameAndStatusOrderByTurnNumberDesc(Game game, TurnStatus status);

    List<GameTurn> findByGameOrderByTurnNumber(Game game);

    /**
     * UC-021 Main Flow step 1, UC-020 BR-07: moves an open turn to EVALUATING, at most once.
     * A turn whose last evaluation failed is claimed only when {@code retry} is set.
     *
     * @return 1 if this call claimed the turn, 0 if it was not open (or failed and no retry)
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update GameTurn t set t.status = com.nassoman.aoe.model.game.TurnStatus.EVALUATING, "
            + "t.evaluationFailedAt = null, t.evaluationError = null "
            + "where t.id = :id and t.status = com.nassoman.aoe.model.game.TurnStatus.OPEN "
            + "and (t.evaluationFailedAt is null or :retry = true)")
    int claim(long id, boolean retry);

    /**
     * UC-003 Main Flow step 4: closes an open turn without evaluating it, unless an evaluation
     * has claimed it meanwhile.
     *
     * @return 1 if the turn was closed, 0 if it was no longer open
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update GameTurn t set t.status = com.nassoman.aoe.model.game.TurnStatus.CLOSED "
            + "where t.id = :id and t.status = com.nassoman.aoe.model.game.TurnStatus.OPEN")
    int close(long id);
}
