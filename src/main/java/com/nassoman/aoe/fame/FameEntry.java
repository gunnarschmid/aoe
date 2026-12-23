package com.nassoman.aoe.fame;

import com.nassoman.aoe.model.game.EndReason;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * One player's result in one game (UC-023 AF-4), for the Hall of Fame and the final standings.
 *
 * @param victory how the game was won, for the winner only; null for everyone else
 */
public record FameEntry(int finalRank, String username, String rulerName, String empireName, int gameNumber,
                        String gameName, BigDecimal finalGnp, EndReason victory) implements Serializable {

    public boolean winner() {
        return victory != null;
    }
}
