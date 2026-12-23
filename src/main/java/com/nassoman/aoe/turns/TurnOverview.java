package com.nassoman.aoe.turns;

import com.nassoman.aoe.model.game.TurnStatus;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * The turn management page (UC-020 Main Flow step 1).
 *
 * @param earlyStart      null unless an early evaluation is planned (AF-2)
 * @param evaluationError the last evaluation failed with this message (UC-021 AF-1), otherwise null
 * @param allOrdersIn     every ACTIVE empire has submitted (UC-020 AF-2 step 4)
 * @param lastEvaluation  the result of the latest evaluated turn, null before the first one
 * @param ties            tied rule questions waiting for the GM (UC-019 BR-05)
 */
public record TurnOverview(int gameNumber, String gameName, int turnNumber, TurnStatus status, Instant deadline,
                           Instant earlyStart, int turnIntervalDays, boolean earlyEvaluation, List<EmpireOrders> empires,
                           boolean canChange, String evaluationError, boolean allOrdersIn,
                           LastEvaluation lastEvaluation, List<Tie> ties) implements Serializable {

    /** UC-019 BR-05: a tied rule question for the GM to decide. */
    public record Tie(long voteId, String question) implements Serializable {
    }

    public boolean evaluating() {
        return status == TurnStatus.EVALUATING;
    }

    public boolean failed() {
        return evaluationError != null;
    }

    /** UC-020 AF-2 step 4: "Evaluate now". */
    public boolean canEvaluateNow() {
        return canChange && status == TurnStatus.OPEN && !failed() && allOrdersIn;
    }

    /** UC-021 AF-1: "Evaluate turn". */
    public boolean canRetry() {
        return canChange && status == TurnStatus.OPEN && failed();
    }

    /** Empires that would count as NMR if the turn were evaluated now (UC-024). */
    public List<EmpireOrders> missing() {
        return empires.stream().filter(e -> e.active() && e.status() != EmpireOrders.Status.SUBMITTED).toList();
    }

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

    /**
     * UC-021 UI: the summary of the latest evaluation, from its Galactic Media and combats.
     *
     * @param news the system's Galactic Media items of that turn
     */
    public record LastEvaluation(int turnNumber, Instant evaluatedAt, int combats, int conquests, int revolts,
                                 int shortages, int nmr, List<String> news, List<String> neutral) implements Serializable {
    }

    /** One empire and its order sheet for the turn. */
    public record EmpireOrders(int playerNumber, String rulerName, String username, boolean active, Status status,
                               Instant submittedAt) implements Serializable {

        public enum Status { NONE, DRAFT, SUBMITTED }
    }
}
