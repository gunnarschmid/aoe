package com.nassoman.aoe.games;

import com.nassoman.aoe.model.game.EmpireStatus;

import java.io.Serializable;
import java.time.Instant;

/**
 * One seat of a running game as the game master sees it (UC-011 BR-06, UC-024 UI Surface).
 *
 * @param username        empty while the seat is vacant
 * @param rulerName       the ruler's name at the end of the latest evaluated turn
 * @param missedTurns     turns in a row without orders (UC-024 step 1)
 * @param accountDisabled the admin disabled the player's account (UC-024 BR-07)
 * @param offeredTo       the stand-by player the vacant seat is offered to, or null
 * @param bot             the key of the bot type playing the seat (UC-034 BR-05), or null for a person
 */
public record EmpireSummary(int playerNumber, String homePlanet, String username, String rulerName, EmpireStatus status,
                            int missedTurns, boolean accountDisabled, String offeredTo, Instant offeredAt, String bot)
        implements Serializable {

    /** UC-034: "Bot · Balanced" where a person's user name would be. */
    public static String botLabel(String bot) {
        return "Bot · " + bot;
    }

    /** UC-034: a seat played by a bot. */
    public boolean botSeat() {
        return bot != null;
    }

    /** UC-034 AF-2: a player the GM may remove can be replaced by a bot instead. */
    public boolean replaceableByBot() {
        return removable();
    }

    /** UC-034 AF-1: a vacant seat can go to a bot, with or without an open offer. */
    public boolean givableToBot() {
        return status == EmpireStatus.VACANT;
    }

    /** UC-024 BR-01 */
    public static final int MISSED_TURNS_FOR_REMOVAL = 2;

    /** UC-024 step 2, BR-07: the GM may take the seat away from its player. */
    public boolean removable() {
        return status == EmpireStatus.ACTIVE && (missedTurns >= MISSED_TURNS_FOR_REMOVAL || accountDisabled);
    }

    /** UC-024 step 4: a vacant seat that waits for an offer (after AF-2 or AF-3). */
    public boolean offerable() {
        return status == EmpireStatus.VACANT && offeredTo == null;
    }
}
