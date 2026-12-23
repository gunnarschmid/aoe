package com.nassoman.aoe.games;

import java.util.Map;

/**
 * Outcome of "Start game" (UC-011 Main Flow step 3).
 */
public sealed interface StartGameResult {

    enum Field { PLAYERS, DEADLINE, TURN_INTERVAL, RULE_QUESTIONS }

    /** Validation failed (AF-1, AF-2); nothing changed. */
    record Invalid(Map<Field, String> errors) implements StartGameResult {
    }

    /** A chosen player left the waiting list meanwhile; nothing changed. */
    record ListChanged() implements StartGameResult {
    }

    /** The game is no longer in SETUP, e.g. started in another tab; nothing changed. */
    record AlreadyStarted() implements StartGameResult {
    }

    record Started(int gameNumber) implements StartGameResult {
    }
}
