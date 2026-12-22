package com.nassoman.aoe.report;

import com.nassoman.aoe.model.game.GameStatus;

import java.io.Serializable;

/**
 * A game the user plays in, for the way into its turn report (UC-012 trigger).
 */
public record PlayerGame(int gameNumber, String name, GameStatus status, int playerNumber) implements Serializable {
}
