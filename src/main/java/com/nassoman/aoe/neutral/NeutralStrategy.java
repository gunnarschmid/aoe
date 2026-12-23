package com.nassoman.aoe.neutral;

import com.nassoman.aoe.orders.Production;

import java.util.List;

/**
 * How neutral planets play (UC-026, UC-027). Each strategy is a Spring component
 * identified by its key; Game.neutral_strategy and PlanetTurnState.neutral_strategy
 * store the key (UC-027 BR-07). Each neutral planet decides on its own (BR-05).
 */
public interface NeutralStrategy {

    /** Stored key, at most 30 characters, e.g. CLASSIC. */
    String key();

    /** Name shown to the game master. */
    String label();

    /** One sentence for the game master. */
    String description();

    /** UC-027 Main Flow step 3: what the planet builds; the evaluation cuts it to what is possible (AF-1). */
    Production production(NeutralContext context);

    /** UC-027 Main Flow step 1: which of the ships in orbit fly where; empty to stay. */
    List<NeutralFlight> flights(NeutralContext context);
}
