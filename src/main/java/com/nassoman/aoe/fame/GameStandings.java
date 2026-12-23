package com.nassoman.aoe.fame;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * The final standings of an ended game (UC-023 UI Surface).
 *
 * @param result  how it ended, e.g. "Turn limit reached. Winner: Ruler 3 (Charlie)"
 * @param turns   the last evaluated turn
 * @param entries by final rank; empty when the game master cancelled the game (UC-003)
 */
public record GameStandings(int gameNumber, String gameName, String result, int turns, Instant endedAt,
                            List<FameEntry> entries) implements Serializable {
}
