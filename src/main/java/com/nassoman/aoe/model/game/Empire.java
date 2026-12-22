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
 * A player's seat (1-8) in a game. user is null while the seat is vacant.
 */
@Entity
@Table(name = "empire")
public class Empire extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @Column(name = "player_number", nullable = false)
    private int playerNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "user_id", nullable = true)
    private AppUser user;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 10)
    private EmpireStatus status;

    @Column(name = "consecutive_nmr", nullable = false)
    private int consecutiveNmr = 0;

    @Column(name = "joined_at", nullable = true)
    private Instant joinedAt;

    public Empire() {
        // id is assigned by the database on persist
    }

    public Game getGame() {
        return game;
    }

    public void setGame(Game game) {
        this.game = game;
    }

    public int getPlayerNumber() {
        return playerNumber;
    }

    public void setPlayerNumber(int playerNumber) {
        this.playerNumber = playerNumber;
    }

    public AppUser getUser() {
        return user;
    }

    public void setUser(AppUser user) {
        this.user = user;
    }

    public EmpireStatus getStatus() {
        return status;
    }

    public void setStatus(EmpireStatus status) {
        this.status = status;
    }

    public int getConsecutiveNmr() {
        return consecutiveNmr;
    }

    public void setConsecutiveNmr(int consecutiveNmr) {
        this.consecutiveNmr = consecutiveNmr;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }

    public void setJoinedAt(Instant joinedAt) {
        this.joinedAt = joinedAt;
    }
}
