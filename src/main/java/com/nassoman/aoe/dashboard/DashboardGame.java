package com.nassoman.aoe.dashboard;

import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.orders.OrderSheetStatus;

import java.io.Serializable;
import java.time.Instant;

/**
 * One row of the player dashboard (UC-005 Main Flow step 2). The planned game length is
 * deliberately not part of it (BR-04).
 *
 * @param deadline    deadline of the current turn while it is open, otherwise null
 * @param earlyStart  planned early evaluation (UC-020 AF-2), otherwise null
 * @param orders      the player's order sheet of the open turn; null when there is none yet
 * @param gnpPosition position in the GNP table of the last turn the player took part in; null if none
 */
public record DashboardGame(int gameNumber, String name, String rulerName, int playerNumber, GameStatus gameStatus,
                            EmpireStatus empireStatus, int currentTurn, boolean turnOpen, Instant deadline, Instant earlyStart,
                            OrderSheetStatus orders, Integer gnpPosition) implements Serializable {

    /** The player still rules the empire in a running game (BR-02: otherwise read-only). */
    public boolean playing() {
        return gameStatus == GameStatus.ACTIVE && empireStatus == EmpireStatus.ACTIVE;
    }

    /** BR-03: the current turn is open and the player has not submitted orders for it. */
    public boolean ordersDue() {
        return playing() && turnOpen && orders != OrderSheetStatus.SUBMITTED;
    }
}
