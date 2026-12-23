package com.nassoman.aoe.model.waitinglist;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.user.AppUser;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A user's place on the new-game or stand-by waiting list (UC-010).
 */
@Entity
@Table(name = "waiting_list_entry")
public class WaitingListEntry extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "list_type", nullable = false, length = 10)
    private WaitingListType listType;

    @Column(name = "list_position", nullable = false)
    private int listPosition;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 10)
    private WaitingListStatus status;

    /** UC-010 BR-08: preferred days between turns, 1–28; null = no preference. */
    @Column(name = "turn_interval_wish")
    private Integer turnIntervalWish;

    /** UC-010 BR-08: opinion on early evaluation; null = no preference. */
    @Column(name = "early_evaluation_wish")
    private Boolean earlyEvaluationWish;

    @OneToMany(mappedBy = "waitingListEntry", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("preferenceRank")
    private List<HomePlanetPreference> preferences = new ArrayList<>();

    public WaitingListEntry() {
        // id is assigned by the database on persist
    }

    public Integer getTurnIntervalWish() {
        return turnIntervalWish;
    }

    public void setTurnIntervalWish(Integer turnIntervalWish) {
        this.turnIntervalWish = turnIntervalWish;
    }

    public Boolean getEarlyEvaluationWish() {
        return earlyEvaluationWish;
    }

    public void setEarlyEvaluationWish(Boolean earlyEvaluationWish) {
        this.earlyEvaluationWish = earlyEvaluationWish;
    }

    public AppUser getUser() {
        return user;
    }

    public void setUser(AppUser user) {
        this.user = user;
    }

    public WaitingListType getListType() {
        return listType;
    }

    public void setListType(WaitingListType listType) {
        this.listType = listType;
    }

    public int getListPosition() {
        return listPosition;
    }

    public void setListPosition(int listPosition) {
        this.listPosition = listPosition;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public WaitingListStatus getStatus() {
        return status;
    }

    public void setStatus(WaitingListStatus status) {
        this.status = status;
    }

    public List<HomePlanetPreference> getPreferences() {
        return Collections.unmodifiableList(preferences);
    }

    public void addHomePlanetPreference(HomePlanetPreference homePlanetPreference) {
        homePlanetPreference.setWaitingListEntry(this);
        preferences.add(homePlanetPreference);
    }

    public void removeHomePlanetPreference(HomePlanetPreference homePlanetPreference) {
        preferences.remove(homePlanetPreference);
        homePlanetPreference.setWaitingListEntry(null);
    }
}
