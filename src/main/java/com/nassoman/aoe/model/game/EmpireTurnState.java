package com.nassoman.aoe.model.game;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Snapshot of an empire's state at the end of a turn.
 */
@Entity
@Table(name = "empire_turn_state")
public class EmpireTurnState extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empire_id", nullable = false)
    private Empire empire;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turn_id", nullable = false)
    private GameTurn turn;

    @Column(name = "ruler_name", nullable = false, length = 15)
    private String rulerName;

    @Column(name = "empire_name", nullable = false, length = 15)
    private String empireName;

    @Column(name = "home_planet_number", nullable = false)
    private int homePlanetNumber;

    @Column(name = "political_points", nullable = false)
    private int politicalPoints;

    @Column(name = "fighter_morale", nullable = false)
    private int fighterMorale;

    @Column(name = "transporter_morale", nullable = false)
    private int transporterMorale;

    public EmpireTurnState() {
        // id is assigned by the database on persist
    }

    public Empire getEmpire() {
        return empire;
    }

    public void setEmpire(Empire empire) {
        this.empire = empire;
    }

    public GameTurn getTurn() {
        return turn;
    }

    public void setTurn(GameTurn turn) {
        this.turn = turn;
    }

    public String getRulerName() {
        return rulerName;
    }

    public void setRulerName(String rulerName) {
        this.rulerName = rulerName;
    }

    public String getEmpireName() {
        return empireName;
    }

    public void setEmpireName(String empireName) {
        this.empireName = empireName;
    }

    public int getHomePlanetNumber() {
        return homePlanetNumber;
    }

    public void setHomePlanetNumber(int homePlanetNumber) {
        this.homePlanetNumber = homePlanetNumber;
    }

    public int getPoliticalPoints() {
        return politicalPoints;
    }

    public void setPoliticalPoints(int politicalPoints) {
        this.politicalPoints = politicalPoints;
    }

    public int getFighterMorale() {
        return fighterMorale;
    }

    public void setFighterMorale(int fighterMorale) {
        this.fighterMorale = fighterMorale;
    }

    public int getTransporterMorale() {
        return transporterMorale;
    }

    public void setTransporterMorale(int transporterMorale) {
        this.transporterMorale = transporterMorale;
    }
}
