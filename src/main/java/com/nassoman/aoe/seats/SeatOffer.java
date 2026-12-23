package com.nassoman.aoe.seats;

import java.io.Serializable;
import java.time.Instant;

/**
 * A seat offered to a stand-by player, with the empire's situation at the end of the latest
 * evaluated turn (UC-024 Main Flow step 5).
 *
 * @param gnpPosition null before the first evaluation
 * @param deadline    the deadline of the open turn
 */
public record SeatOffer(int gameNumber, String gameName, int playerNumber, String rulerName, String empireName,
                        int turnNumber, Instant deadline, int planets, int fighters, int transporters,
                        int politicalPoints, Integer gnpPosition, Instant offeredAt) implements Serializable {
}
