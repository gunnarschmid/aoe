package com.nassoman.aoe.games;

import java.util.Map;

/**
 * Outcome of creating a game (UC-031 Main Flow steps 5–6).
 */
public sealed interface CreateGameResult {

    enum Field { NAME, GAME_MASTER }

    /** AF-2, AF-3 or no game master chosen: no game was created and no number used up. */
    record Invalid(Map<Field, String> errors) implements CreateGameResult {
    }

    /** The game exists; {@code mailSent} is false when the email to the game master failed (AF-4). */
    record Created(int gameNumber, String name, boolean mailSent) implements CreateGameResult {
    }
}
