package com.nassoman.aoe.games;

import com.nassoman.aoe.model.orders.OrderSheetStatus;

import java.io.Serializable;
import java.time.Instant;

/**
 * What only the game's own game master sees of a seat (UC-007 Main Flow step 2, BR-01).
 *
 * @param email       the player's address; null while the seat is vacant
 * @param sheetStatus the order sheet of the current turn; null when the player has entered nothing
 *                    or no turn is open any more
 * @param submittedAt when the sheet was last submitted or changed after submitting
 * @param planets     planets at the end of the latest evaluated turn
 * @param gnpPosition the place in that turn's GNP table, or null
 */
public record EmpireStanding(int playerNumber, String empireName, String email, OrderSheetStatus sheetStatus,
                             Instant submittedAt, int planets, Integer gnpPosition) implements Serializable {
}
