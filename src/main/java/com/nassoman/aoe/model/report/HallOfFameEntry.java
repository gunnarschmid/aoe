package com.nassoman.aoe.model.report;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.game.EndReason;
import com.nassoman.aoe.model.game.Game;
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

import java.math.BigDecimal;

/**
 * A player's final result in an ended game.
 */
@Entity
@Table(name = "hall_of_fame_entry")
public class HallOfFameEntry extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @Column(name = "final_rank", nullable = false)
    private int finalRank;

    @Column(name = "final_gnp", nullable = false, precision = 6, scale = 4)
    private BigDecimal finalGnp;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "victory_type", nullable = true, length = 20)
    private EndReason victoryType;

    public HallOfFameEntry() {
        // id is assigned by the database on persist
    }

    public AppUser getUser() {
        return user;
    }

    public void setUser(AppUser user) {
        this.user = user;
    }

    public Game getGame() {
        return game;
    }

    public void setGame(Game game) {
        this.game = game;
    }

    public int getFinalRank() {
        return finalRank;
    }

    public void setFinalRank(int finalRank) {
        this.finalRank = finalRank;
    }

    public BigDecimal getFinalGnp() {
        return finalGnp;
    }

    public void setFinalGnp(BigDecimal finalGnp) {
        this.finalGnp = finalGnp;
    }

    public EndReason getVictoryType() {
        return victoryType;
    }

    public void setVictoryType(EndReason victoryType) {
        this.victoryType = victoryType;
    }
}
