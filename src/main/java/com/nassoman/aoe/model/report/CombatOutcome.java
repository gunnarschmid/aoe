package com.nassoman.aoe.model.report;

/** What became of the planet in a combat (UC-022 BR-08). */
public enum CombatOutcome {
    /** The planet stays with its owner: no attack, a lost fight or a repelled landing. */
    HELD,
    /** The landing succeeded (step 9): the planet goes to the new owner, the neutrals included. */
    CONQUERED,
    /** The landing was repelled and the revolt destroyed the last PDU: the planet becomes neutral (step 10). */
    BROKE_AWAY
}
