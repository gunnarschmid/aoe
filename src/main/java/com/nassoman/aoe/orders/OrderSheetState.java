package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.orders.OrderSheetStatus;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * What the order sheet page shows (UC-006 UI Surface).
 *
 * @param status      null while the player has entered nothing for this turn
 * @param submittedAt server time of the last submission or change (BR-05)
 * @param editable    false after the deadline or once the evaluation started (BR-01, AF-4)
 */
public record OrderSheetState(int gameNumber, String gameName, String rulerName, int playerNumber, int turnNumber,
                              Instant deadline, Instant earlyStart, OrderSheetStatus status, Instant submittedAt, boolean editable,
                              List<ProductionPlanet> production, Flights flights, CargoPlan cargo, List<DiplomacyRow> diplomacy, SpecialOrders special, PressOrders press, List<BallotItem> ballots, VoteRequests requests,
                              List<OrderIssue> issues)
        implements Serializable {

    public boolean submitted() {
        return status == OrderSheetStatus.SUBMITTED;
    }

    public boolean blocked() {
        return issues.stream().anyMatch(OrderIssue::blocking);
    }
}
