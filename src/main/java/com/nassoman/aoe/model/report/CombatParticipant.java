package com.nassoman.aoe.model.report;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.game.Empire;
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

/**
 * One empire's fleet in a combat report. empire null = Neutral.
 */
@Entity
@Table(name = "combat_participant")
public class CombatParticipant extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "combat_report_id", nullable = false)
    private CombatReport combatReport;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "empire_id", nullable = true)
    private Empire empire;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "stance", nullable = false, length = 10)
    private CombatStance stance;

    @Column(name = "fighters", nullable = false)
    private int fighters;

    @Column(name = "transporters", nullable = false)
    private int transporters;

    @Column(name = "fighters_lost", nullable = false)
    private int fightersLost = 0;

    @Column(name = "transporters_lost", nullable = false)
    private int transportersLost = 0;

    @Column(name = "fled_to_home_planet", nullable = false)
    private int fledToHomePlanet = 0;

    public CombatParticipant() {
        // id is assigned by the database on persist
    }

    public CombatReport getCombatReport() {
        return combatReport;
    }

    public void setCombatReport(CombatReport combatReport) {
        this.combatReport = combatReport;
    }

    public Empire getEmpire() {
        return empire;
    }

    public void setEmpire(Empire empire) {
        this.empire = empire;
    }

    public CombatStance getStance() {
        return stance;
    }

    public void setStance(CombatStance stance) {
        this.stance = stance;
    }

    public int getFighters() {
        return fighters;
    }

    public void setFighters(int fighters) {
        this.fighters = fighters;
    }

    public int getTransporters() {
        return transporters;
    }

    public void setTransporters(int transporters) {
        this.transporters = transporters;
    }

    public int getFightersLost() {
        return fightersLost;
    }

    public void setFightersLost(int fightersLost) {
        this.fightersLost = fightersLost;
    }

    public int getTransportersLost() {
        return transportersLost;
    }

    public void setTransportersLost(int transportersLost) {
        this.transportersLost = transportersLost;
    }

    public int getFledToHomePlanet() {
        return fledToHomePlanet;
    }

    public void setFledToHomePlanet(int fledToHomePlanet) {
        this.fledToHomePlanet = fledToHomePlanet;
    }
}
