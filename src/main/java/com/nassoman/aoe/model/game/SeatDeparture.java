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
 * A player who gave up or lost a seat in a game (UC-024 step 3, AF-1). They are never offered
 * a seat in that game again.
 */
@Entity
@Table(name = "seat_departure")
public class SeatDeparture extends AbstractEntity {

    public enum Reason { LEFT, REMOVED }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empire_id", nullable = false)
    private Empire empire;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "reason", nullable = false, length = 10)
    private Reason reason;

    @Column(name = "departed_at", nullable = false)
    private Instant departedAt;

    public SeatDeparture() {
        // id is assigned by the database on persist
    }

    public SeatDeparture(Empire empire, AppUser user, Reason reason, Instant departedAt) {
        this.empire = empire;
        this.user = user;
        this.reason = reason;
        this.departedAt = departedAt;
    }

    public Empire getEmpire() {
        return empire;
    }

    public AppUser getUser() {
        return user;
    }

    public Reason getReason() {
        return reason;
    }

    public Instant getDepartedAt() {
        return departedAt;
    }
}
