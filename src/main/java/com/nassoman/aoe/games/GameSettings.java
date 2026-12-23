package com.nassoman.aoe.games;

import java.io.Serializable;

/**
 * The game settings the game master decides at the start (UC-011 Main Flow step 3, BR-13).
 *
 * @param turnIntervalDays days from the end of an evaluation to the next deadline, 1–28
 * @param earlyEvaluation  evaluate one hour after the last change once all orders are in (UC-020 AF-2)
 */
public record GameSettings(int turnIntervalDays, boolean earlyEvaluation) implements Serializable {

    public static final int MIN_DAYS = 1;
    public static final int MAX_DAYS = 28;

    /** Main Flow step 3: the proposal when none of the chosen players has a wish. */
    public static final int DEFAULT_DAYS = 7;

    public static final GameSettings DEFAULT = new GameSettings(DEFAULT_DAYS, false);

    public boolean validDays() {
        return turnIntervalDays >= MIN_DAYS && turnIntervalDays <= MAX_DAYS;
    }
}
