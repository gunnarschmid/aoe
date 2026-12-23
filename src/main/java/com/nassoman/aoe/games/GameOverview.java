package com.nassoman.aoe.games;

import com.nassoman.aoe.model.game.GameStatus;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * The game administration page (UC-011 UI Surface).
 *
 * @param deadline the deadline of the open turn, or null
 */
public record GameOverview(int gameNumber, String name, GameStatus status, int currentTurn, String gameMaster,
                           String neutralStrategy, Instant deadline, int turnIntervalDays, boolean earlyEvaluation,
                           String result, List<EmpireSummary> empires)
        implements Serializable {
}
