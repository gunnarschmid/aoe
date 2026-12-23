package com.nassoman.aoe.model.game;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * One turn (Runde) of a game; turn 0 is the starting position. Table game_turn to avoid the keyword TURN.
 */
@Entity
@Table(name = "game_turn")
public class GameTurn extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @Column(name = "turn_number", nullable = false)
    private int turnNumber;

    @Column(name = "deadline", nullable = true)
    private Instant deadline;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 10)
    private TurnStatus status;

    @Column(name = "opened_at", nullable = false)
    private Instant openedAt;

    @Column(name = "evaluated_at", nullable = true)
    private Instant evaluatedAt;

    @Column(name = "random_seed", nullable = false)
    private long randomSeed;

    /** UC-021 AF-1 */
    @Column(name = "evaluation_failed_at", nullable = true)
    private Instant evaluationFailedAt;

    @Column(name = "evaluation_error", nullable = true, length = 500)
    private String evaluationError;

    /** UC-027: for the GM only: neutral fleet launches and plan warnings, one per line. */
    @Column(name = "neutral_notes", nullable = true, columnDefinition = "TEXT")
    private String neutralNotes;

    public Instant getEvaluationFailedAt() {
        return evaluationFailedAt;
    }

    public void setEvaluationFailedAt(Instant evaluationFailedAt) {
        this.evaluationFailedAt = evaluationFailedAt;
    }

    public String getEvaluationError() {
        return evaluationError;
    }

    public void setEvaluationError(String evaluationError) {
        this.evaluationError = evaluationError;
    }

    public String getNeutralNotes() {
        return neutralNotes;
    }

    public void setNeutralNotes(String neutralNotes) {
        this.neutralNotes = neutralNotes;
    }

    public GameTurn() {
        // id is assigned by the database on persist
    }

    public Game getGame() {
        return game;
    }

    public void setGame(Game game) {
        this.game = game;
    }

    public int getTurnNumber() {
        return turnNumber;
    }

    public void setTurnNumber(int turnNumber) {
        this.turnNumber = turnNumber;
    }

    public Instant getDeadline() {
        return deadline;
    }

    public void setDeadline(Instant deadline) {
        this.deadline = deadline;
    }

    public TurnStatus getStatus() {
        return status;
    }

    public void setStatus(TurnStatus status) {
        this.status = status;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public void setOpenedAt(Instant openedAt) {
        this.openedAt = openedAt;
    }

    public Instant getEvaluatedAt() {
        return evaluatedAt;
    }

    public void setEvaluatedAt(Instant evaluatedAt) {
        this.evaluatedAt = evaluatedAt;
    }

    public long getRandomSeed() {
        return randomSeed;
    }

    public void setRandomSeed(long randomSeed) {
        this.randomSeed = randomSeed;
    }
}
