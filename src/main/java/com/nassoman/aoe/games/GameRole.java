package com.nassoman.aoe.games;

/**
 * What a user may do with one game (UC-011 BR-08, BR-09). Anyone else gets "not found".
 */
public enum GameRole {
    /** The game's own game master. */
    GAME_MASTER,
    /** The admin: sees everything, changes nothing. */
    ADMIN_READ_ONLY;

    public boolean canChange() {
        return this == GAME_MASTER;
    }
}
