package com.nassoman.aoe.model.waitinglist;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One ranked home-planet wish of a waiting-list entry.
 */
@Entity
@Table(name = "home_planet_preference")
public class HomePlanetPreference extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "waiting_list_entry_id", nullable = false)
    private WaitingListEntry waitingListEntry;

    @Column(name = "preference_rank", nullable = false)
    private int preferenceRank;

    @Column(name = "planet_number", nullable = false)
    private int planetNumber;

    public HomePlanetPreference() {
        // id is assigned by the database on persist
    }

    public WaitingListEntry getWaitingListEntry() {
        return waitingListEntry;
    }

    public void setWaitingListEntry(WaitingListEntry waitingListEntry) {
        this.waitingListEntry = waitingListEntry;
    }

    public int getPreferenceRank() {
        return preferenceRank;
    }

    public void setPreferenceRank(int preferenceRank) {
        this.preferenceRank = preferenceRank;
    }

    public int getPlanetNumber() {
        return planetNumber;
    }

    public void setPlanetNumber(int planetNumber) {
        this.planetNumber = planetNumber;
    }
}
