package com.nassoman.aoe.model.game;

public enum TurnStatus {
    OPEN,
    EVALUATING,
    EVALUATED,
    /** UC-003 Main Flow step 4: the game master ended the game; the turn is never evaluated. */
    CLOSED
}
