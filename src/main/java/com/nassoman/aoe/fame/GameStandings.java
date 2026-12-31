package com.nassoman.aoe.fame;

import com.nassoman.aoe.i18n.Texts;
import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * The final standings of an ended game (UC-023 UI Surface).
 *
 * @param result  how it ended, e.g. "Turn limit reached. Winner: Ruler 3 (Charlie)"
 * @param turns   the last evaluated turn
 * @param entries    by final rank; empty when the game master cancelled the game (UC-003)
 * @param gmMessage  the game master's reason when they ended the game (UC-003), else null
 */
public record GameStandings(int gameNumber, String gameName, String result, int turns, Instant endedAt,
                            List<FameEntry> entries, String gmMessage) implements Serializable {

    /** UC-003 UI Surface, e.g. "The game master ended the game on Wed 23 Dec 2026, 23:38: Too many players left." */
    public static String notice(String endedAt, String gmMessage) {
        return Texts.t("fame.gmEndNotice", endedAt, gmMessage);
    }
}
