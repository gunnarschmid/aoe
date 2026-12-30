package com.nassoman.aoe.model.report;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Report of space combat and landing at one planet in one turn (UC-022).
 */
@Entity
@Table(name = "combat_report")
public class CombatReport extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turn_id", nullable = false)
    private GameTurn turn;

    @Column(name = "planet_number", nullable = false)
    private int planetNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "owner_empire_id", nullable = true)
    private Empire owner;

    @Column(name = "pdu", nullable = false)
    private int pdu;

    @Column(name = "attack_strength", nullable = true, precision = 12, scale = 2)
    private BigDecimal attackStrength;

    @Column(name = "attacking_fighters", nullable = true)
    private Integer attackingFighters;

    @Column(name = "defense_strength", nullable = true, precision = 12, scale = 2)
    private BigDecimal defenseStrength;

    @Column(name = "defending_fighters", nullable = true)
    private Integer defendingFighters;

    @Column(name = "superiority", nullable = true, precision = 5, scale = 3)
    private BigDecimal superiority;

    @Column(name = "landing_attack_strength", nullable = true, precision = 12, scale = 2)
    private BigDecimal landingAttackStrength;

    @Column(name = "landing_defense_strength", nullable = true, precision = 12, scale = 2)
    private BigDecimal landingDefenseStrength;

    @Column(name = "pdu_lost", nullable = true)
    private Integer pduLost;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "new_owner_empire_id", nullable = true)
    private Empire newOwner;

    @Column(name = "new_planet_name", nullable = true, length = 30)
    private String newPlanetName;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "outcome", nullable = false, length = 10)
    private CombatOutcome outcome = CombatOutcome.HELD;

    @OneToMany(mappedBy = "combatReport", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CombatParticipant> participants = new ArrayList<>();

    public CombatReport() {
        // id is assigned by the database on persist
    }

    public Game getGame() {
        return game;
    }

    public void setGame(Game game) {
        this.game = game;
    }

    public GameTurn getTurn() {
        return turn;
    }

    public void setTurn(GameTurn turn) {
        this.turn = turn;
    }

    public int getPlanetNumber() {
        return planetNumber;
    }

    public void setPlanetNumber(int planetNumber) {
        this.planetNumber = planetNumber;
    }

    public Empire getOwner() {
        return owner;
    }

    public void setOwner(Empire owner) {
        this.owner = owner;
    }

    public int getPdu() {
        return pdu;
    }

    public void setPdu(int pdu) {
        this.pdu = pdu;
    }

    public BigDecimal getAttackStrength() {
        return attackStrength;
    }

    public void setAttackStrength(BigDecimal attackStrength) {
        this.attackStrength = attackStrength;
    }

    public Integer getAttackingFighters() {
        return attackingFighters;
    }

    public void setAttackingFighters(Integer attackingFighters) {
        this.attackingFighters = attackingFighters;
    }

    public BigDecimal getDefenseStrength() {
        return defenseStrength;
    }

    public void setDefenseStrength(BigDecimal defenseStrength) {
        this.defenseStrength = defenseStrength;
    }

    public Integer getDefendingFighters() {
        return defendingFighters;
    }

    public void setDefendingFighters(Integer defendingFighters) {
        this.defendingFighters = defendingFighters;
    }

    public BigDecimal getSuperiority() {
        return superiority;
    }

    public void setSuperiority(BigDecimal superiority) {
        this.superiority = superiority;
    }

    public BigDecimal getLandingAttackStrength() {
        return landingAttackStrength;
    }

    public void setLandingAttackStrength(BigDecimal landingAttackStrength) {
        this.landingAttackStrength = landingAttackStrength;
    }

    public BigDecimal getLandingDefenseStrength() {
        return landingDefenseStrength;
    }

    public void setLandingDefenseStrength(BigDecimal landingDefenseStrength) {
        this.landingDefenseStrength = landingDefenseStrength;
    }

    public Integer getPduLost() {
        return pduLost;
    }

    public void setPduLost(Integer pduLost) {
        this.pduLost = pduLost;
    }

    public Empire getNewOwner() {
        return newOwner;
    }

    public void setNewOwner(Empire newOwner) {
        this.newOwner = newOwner;
    }

    public String getNewPlanetName() {
        return newPlanetName;
    }

    public void setNewPlanetName(String newPlanetName) {
        this.newPlanetName = newPlanetName;
    }

    public CombatOutcome getOutcome() {
        return outcome;
    }

    public void setOutcome(CombatOutcome outcome) {
        this.outcome = outcome;
    }

    /** The planet's owner after the combat; null for the neutrals. */
    public Empire getOwnerAfter() {
        return switch (outcome) {
            case HELD -> owner;
            case CONQUERED -> newOwner;
            case BROKE_AWAY -> null;
        };
    }

    public List<CombatParticipant> getParticipants() {
        return Collections.unmodifiableList(participants);
    }

    public void addCombatParticipant(CombatParticipant combatParticipant) {
        combatParticipant.setCombatReport(this);
        participants.add(combatParticipant);
    }

    public void removeCombatParticipant(CombatParticipant combatParticipant) {
        participants.remove(combatParticipant);
        combatParticipant.setCombatReport(null);
    }
}
