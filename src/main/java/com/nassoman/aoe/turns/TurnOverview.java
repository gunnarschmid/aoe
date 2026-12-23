package com.nassoman.aoe.turns;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * The turn management page (UC-020 Main Flow step 1).
 *
 * @param earlyStart null unless an early evaluation is planned (AF-2)
 */
public record TurnOverview(int gameNumber, String gameName, int turnNumber, Instant deadline, Instant earlyStart,
                           int turnIntervalDays, boolean earlyEvaluation, List<EmpireOrders> empires,
                           boolean canChange) implements Serializable {

    /** BR-05 */
    public Instant evaluationStart() {
        return earlyStart != null ? earlyStart : deadline;
    }

    public long submitted() {
        return empires.stream().filter(e -> e.status() == EmpireOrders.Status.SUBMITTED).count();
    }

    public long active() {
        return empires.stream().filter(EmpireOrders::active).count();
    }

    /** One empire and its order sheet for the turn. */
    public record EmpireOrders(int playerNumber, String rulerName, String username, boolean active, Status status,
                               Instant submittedAt) implements Serializable {

        public enum Status { NONE, DRAFT, SUBMITTED }
    }
}
