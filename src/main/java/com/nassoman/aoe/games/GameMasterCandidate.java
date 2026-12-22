package com.nassoman.aoe.games;

import java.io.Serializable;

/**
 * A user who can be made game master of a new game (UC-031 BR-02), as the create-game
 * dialog lists them.
 */
public record GameMasterCandidate(long userId, String username, String email) implements Serializable {

    /** "username (email)", as shown in the selection. */
    public String label() {
        return username + " (" + email + ")";
    }
}
