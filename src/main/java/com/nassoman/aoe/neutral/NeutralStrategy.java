package com.nassoman.aoe.neutral;

/**
 * How neutral planets play (UC-026, UC-027). Each strategy is a Spring component
 * identified by its key; Game.neutral_strategy and PlanetTurnState.neutral_strategy
 * store the key. The behaviour itself follows with UC-027.
 */
public interface NeutralStrategy {

    /** Stored key, at most 30 characters, e.g. CLASSIC. */
    String key();

    /** Name shown to the game master. */
    String label();

    /** One sentence for the game master. */
    String description();
}
