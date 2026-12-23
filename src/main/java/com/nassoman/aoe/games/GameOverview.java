package com.nassoman.aoe.games;

import com.nassoman.aoe.model.game.GameStatus;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * The game administration page (UC-011 UI Surface).
 *
 * @param lastEvaluatedTurn the turn of the latest report (0 = the start)
 * @param openTurn          the turn players give orders for, or that is being evaluated; null when none is
 * @param evaluating        the open turn is being evaluated right now
 * @param deadline          the deadline of the open turn, or null
 */
public record GameOverview(int gameNumber, String name, GameStatus status, int lastEvaluatedTurn, Integer openTurn,
                           boolean evaluating, String gameMaster,
                           String neutralStrategy, Instant deadline, int turnIntervalDays, boolean earlyEvaluation,
                           String result, List<EmpireSummary> empires)
        implements Serializable {
}
