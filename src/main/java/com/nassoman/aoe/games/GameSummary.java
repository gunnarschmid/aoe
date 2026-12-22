package com.nassoman.aoe.games;

import com.nassoman.aoe.model.game.GameStatus;

import java.io.Serializable;

/**
 * One row of the admin's list of games (UC-031 UI Surface).
 */
public record GameSummary(int gameNumber, String name, GameStatus status, String gameMaster) implements Serializable {
}
