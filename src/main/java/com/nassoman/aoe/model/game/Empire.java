package com.nassoman.aoe.model.game;

import com.nassoman.aoe.model.waitinglist.WaitingListEntry;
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

    /** UC-024 step 4: the stand-by entry this VACANT seat is offered to; null without an offer. */
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "offered_entry_id", nullable = true)
    private WaitingListEntry offeredEntry;

    @Column(name = "offered_at", nullable = true)
    private Instant offeredAt;

    /** UC-034: the key of the bot type playing this seat; null for a human seat. */
    @Column(name = "bot_type", nullable = true, length = 40)
    private String botType;

    public WaitingListEntry getOfferedEntry() {
        return offeredEntry;
    }

    public void setOfferedEntry(WaitingListEntry offeredEntry) {
        this.offeredEntry = offeredEntry;
    }

    public Instant getOfferedAt() {
        return offeredAt;
    }

    public void setOfferedAt(Instant offeredAt) {
        this.offeredAt = offeredAt;
    }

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

    public String getBotType() {
        return botType;
    }

    public void setBotType(String botType) {
        this.botType = botType;
    }

    /** UC-034: a seat played by a bot. */
    public boolean isBot() {
        return botType != null;
    }
}
