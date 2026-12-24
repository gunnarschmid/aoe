package com.nassoman.aoe.model.game;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.user.AppUser;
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
 * One game (Partie). plannedTurnCount is secret (UC-019).
 */
@Entity
@Table(name = "game")
public class Game extends AbstractEntity {

    @Column(name = "game_number", nullable = false)
    private int gameNumber;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 10)
    private GameStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_master_user_id", nullable = false)
    private AppUser gameMaster;

    @Column(name = "current_turn_number", nullable = false)
    private int currentTurnNumber;

    @Column(name = "planned_turn_count", nullable = true)
    private Integer plannedTurnCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "started_at", nullable = true)
    private Instant startedAt;

    @Column(name = "ended_at", nullable = true)
    private Instant endedAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "end_reason", nullable = true, length = 20)
    private EndReason endReason;

    /** The game master's reason when they ended the game (UC-003); shown beside the reports, never in them. */
    @Column(name = "end_message", length = 500)
    private String endMessage;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "winner_empire_id", nullable = true)
    private Empire winner;

    @Column(name = "neutral_strategy", nullable = false, length = 30)
    private String neutralStrategy = "CLASSIC";

    /** UC-011 BR-13: days from the end of an evaluation to the next deadline, 1–28. */
    @Column(name = "turn_interval_days", nullable = false)
    private int turnIntervalDays = 7;

    /** UC-020 AF-2: evaluate one hour after the last change once all orders are in. */
    @Column(name = "early_evaluation", nullable = false)
    private boolean earlyEvaluation;

    @Column(name = "random_seed", nullable = false)
    private long randomSeed;

    public Game() {
        // id is assigned by the database on persist
    }

    public int getGameNumber() {
        return gameNumber;
    }

    public void setGameNumber(int gameNumber) {
        this.gameNumber = gameNumber;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public GameStatus getStatus() {
        return status;
    }

    public void setStatus(GameStatus status) {
        this.status = status;
    }

    public AppUser getGameMaster() {
        return gameMaster;
    }

    public void setGameMaster(AppUser gameMaster) {
        this.gameMaster = gameMaster;
    }

    public int getCurrentTurnNumber() {
        return currentTurnNumber;
    }

    public void setCurrentTurnNumber(int currentTurnNumber) {
        this.currentTurnNumber = currentTurnNumber;
    }

    public Integer getPlannedTurnCount() {
        return plannedTurnCount;
    }

    public void setPlannedTurnCount(Integer plannedTurnCount) {
        this.plannedTurnCount = plannedTurnCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(Instant endedAt) {
        this.endedAt = endedAt;
    }

    public EndReason getEndReason() {
        return endReason;
    }

    public void setEndReason(EndReason endReason) {
        this.endReason = endReason;
    }

    public String getEndMessage() {
        return endMessage;
    }

    public void setEndMessage(String endMessage) {
        this.endMessage = endMessage;
    }

    public Empire getWinner() {
        return winner;
    }

    public void setWinner(Empire winner) {
        this.winner = winner;
    }

    public String getNeutralStrategy() {
        return neutralStrategy;
    }

    public int getTurnIntervalDays() {
        return turnIntervalDays;
    }

    public void setTurnIntervalDays(int turnIntervalDays) {
        this.turnIntervalDays = turnIntervalDays;
    }

    public boolean isEarlyEvaluation() {
        return earlyEvaluation;
    }

    public void setEarlyEvaluation(boolean earlyEvaluation) {
        this.earlyEvaluation = earlyEvaluation;
    }

    public void setNeutralStrategy(String neutralStrategy) {
        this.neutralStrategy = neutralStrategy;
    }

    public long getRandomSeed() {
        return randomSeed;
    }

    public void setRandomSeed(long randomSeed) {
        this.randomSeed = randomSeed;
    }
}
