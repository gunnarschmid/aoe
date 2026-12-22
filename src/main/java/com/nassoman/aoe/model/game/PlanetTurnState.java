package com.nassoman.aoe.model.game;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * Snapshot of a planet at the end of a turn. owner null = neutral; neutralStrategy is only set for neutral planets.
 */
@Entity
@Table(name = "planet_turn_state")
public class PlanetTurnState extends AbstractEntity {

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

    @Column(name = "name", nullable = false, length = 15)
    private String name;

    @Column(name = "workforce", nullable = false)
    private int workforce;

    @Column(name = "production_rate", nullable = false, precision = 7, scale = 3)
    private BigDecimal productionRate;

    @Column(name = "morale", nullable = false)
    private int morale;

    @Column(name = "pdu", nullable = false)
    private int pdu;

    @Column(name = "fuel_plants", nullable = false)
    private int fuelPlants;

    @Column(name = "ore_plants", nullable = false)
    private int orePlants;

    @Column(name = "rare_plants", nullable = false)
    private int rarePlants;

    @Column(name = "fighter_yards", nullable = false)
    private int fighterYards;

    @Column(name = "transporter_yards", nullable = false)
    private int transporterYards;

    @Column(name = "fuel", nullable = false)
    private int fuel;

    @Column(name = "ore", nullable = false)
    private int ore;

    @Column(name = "rare", nullable = false)
    private int rare;

    @Column(name = "gip_high_water", nullable = false)
    private int gipHighWater;

    @Column(name = "neutral_strategy", nullable = true, length = 30)
    private String neutralStrategy;

    @Column(name = "gip", nullable = false)
    private int gip;

    @Column(name = "home_defense", nullable = false)
    private int homeDefense;

    public PlanetTurnState() {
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public int getWorkforce() {
        return workforce;
    }

    public void setWorkforce(int workforce) {
        this.workforce = workforce;
    }

    public BigDecimal getProductionRate() {
        return productionRate;
    }

    public void setProductionRate(BigDecimal productionRate) {
        this.productionRate = productionRate;
    }

    public int getMorale() {
        return morale;
    }

    public void setMorale(int morale) {
        this.morale = morale;
    }

    public int getPdu() {
        return pdu;
    }

    public void setPdu(int pdu) {
        this.pdu = pdu;
    }

    public int getFuelPlants() {
        return fuelPlants;
    }

    public void setFuelPlants(int fuelPlants) {
        this.fuelPlants = fuelPlants;
    }

    public int getOrePlants() {
        return orePlants;
    }

    public void setOrePlants(int orePlants) {
        this.orePlants = orePlants;
    }

    public int getRarePlants() {
        return rarePlants;
    }

    public void setRarePlants(int rarePlants) {
        this.rarePlants = rarePlants;
    }

    public int getFighterYards() {
        return fighterYards;
    }

    public void setFighterYards(int fighterYards) {
        this.fighterYards = fighterYards;
    }

    public int getTransporterYards() {
        return transporterYards;
    }

    public void setTransporterYards(int transporterYards) {
        this.transporterYards = transporterYards;
    }

    public int getFuel() {
        return fuel;
    }

    public void setFuel(int fuel) {
        this.fuel = fuel;
    }

    public int getOre() {
        return ore;
    }

    public void setOre(int ore) {
        this.ore = ore;
    }

    public int getRare() {
        return rare;
    }

    public void setRare(int rare) {
        this.rare = rare;
    }

    public int getGipHighWater() {
        return gipHighWater;
    }

    public void setGipHighWater(int gipHighWater) {
        this.gipHighWater = gipHighWater;
    }

    public String getNeutralStrategy() {
        return neutralStrategy;
    }

    public void setNeutralStrategy(String neutralStrategy) {
        this.neutralStrategy = neutralStrategy;
    }

    public int getGip() {
        return gip;
    }

    public void setGip(int gip) {
        this.gip = gip;
    }

    public int getHomeDefense() {
        return homeDefense;
    }

    public void setHomeDefense(int homeDefense) {
        this.homeDefense = homeDefense;
    }
}
