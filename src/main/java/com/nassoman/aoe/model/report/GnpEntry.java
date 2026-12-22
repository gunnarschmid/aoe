package com.nassoman.aoe.model.report;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * One empire's line in the GNP table of a turn: 12 values, 12 ranks and the GNP (UC-023).
 */
@Entity
@Table(name = "gnp_entry")
public class GnpEntry extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turn_id", nullable = false)
    private GameTurn turn;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empire_id", nullable = false)
    private Empire empire;

    @Column(name = "planets", nullable = false)
    private int planets;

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

    @Column(name = "pdu", nullable = false)
    private int pdu;

    @Column(name = "stock_piles", nullable = false)
    private int stockPiles;

    @Column(name = "fighters", nullable = false)
    private int fighters;

    @Column(name = "transporters", nullable = false)
    private int transporters;

    @Column(name = "gip", nullable = false)
    private int gip;

    @Column(name = "political_points", nullable = false)
    private int politicalPoints;

    @Column(name = "rank_planets", nullable = false)
    private int rankPlanets;

    @Column(name = "rank_fuel_plants", nullable = false)
    private int rankFuelPlants;

    @Column(name = "rank_ore_plants", nullable = false)
    private int rankOrePlants;

    @Column(name = "rank_rare_plants", nullable = false)
    private int rankRarePlants;

    @Column(name = "rank_fighter_yards", nullable = false)
    private int rankFighterYards;

    @Column(name = "rank_transporter_yards", nullable = false)
    private int rankTransporterYards;

    @Column(name = "rank_pdu", nullable = false)
    private int rankPdu;

    @Column(name = "rank_stock_piles", nullable = false)
    private int rankStockPiles;

    @Column(name = "rank_fighters", nullable = false)
    private int rankFighters;

    @Column(name = "rank_transporters", nullable = false)
    private int rankTransporters;

    @Column(name = "rank_gip", nullable = false)
    private int rankGip;

    @Column(name = "rank_political_points", nullable = false)
    private int rankPoliticalPoints;

    @Column(name = "gnp", nullable = false, precision = 6, scale = 4)
    private BigDecimal gnp;

    @Column(name = "gnp_position", nullable = false)
    private int gnpPosition;

    public GnpEntry() {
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

    public Empire getEmpire() {
        return empire;
    }

    public void setEmpire(Empire empire) {
        this.empire = empire;
    }

    public int getPlanets() {
        return planets;
    }

    public void setPlanets(int planets) {
        this.planets = planets;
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

    public int getPdu() {
        return pdu;
    }

    public void setPdu(int pdu) {
        this.pdu = pdu;
    }

    public int getStockPiles() {
        return stockPiles;
    }

    public void setStockPiles(int stockPiles) {
        this.stockPiles = stockPiles;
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

    public int getGip() {
        return gip;
    }

    public void setGip(int gip) {
        this.gip = gip;
    }

    public int getPoliticalPoints() {
        return politicalPoints;
    }

    public void setPoliticalPoints(int politicalPoints) {
        this.politicalPoints = politicalPoints;
    }

    public int getRankPlanets() {
        return rankPlanets;
    }

    public void setRankPlanets(int rankPlanets) {
        this.rankPlanets = rankPlanets;
    }

    public int getRankFuelPlants() {
        return rankFuelPlants;
    }

    public void setRankFuelPlants(int rankFuelPlants) {
        this.rankFuelPlants = rankFuelPlants;
    }

    public int getRankOrePlants() {
        return rankOrePlants;
    }

    public void setRankOrePlants(int rankOrePlants) {
        this.rankOrePlants = rankOrePlants;
    }

    public int getRankRarePlants() {
        return rankRarePlants;
    }

    public void setRankRarePlants(int rankRarePlants) {
        this.rankRarePlants = rankRarePlants;
    }

    public int getRankFighterYards() {
        return rankFighterYards;
    }

    public void setRankFighterYards(int rankFighterYards) {
        this.rankFighterYards = rankFighterYards;
    }

    public int getRankTransporterYards() {
        return rankTransporterYards;
    }

    public void setRankTransporterYards(int rankTransporterYards) {
        this.rankTransporterYards = rankTransporterYards;
    }

    public int getRankPdu() {
        return rankPdu;
    }

    public void setRankPdu(int rankPdu) {
        this.rankPdu = rankPdu;
    }

    public int getRankStockPiles() {
        return rankStockPiles;
    }

    public void setRankStockPiles(int rankStockPiles) {
        this.rankStockPiles = rankStockPiles;
    }

    public int getRankFighters() {
        return rankFighters;
    }

    public void setRankFighters(int rankFighters) {
        this.rankFighters = rankFighters;
    }

    public int getRankTransporters() {
        return rankTransporters;
    }

    public void setRankTransporters(int rankTransporters) {
        this.rankTransporters = rankTransporters;
    }

    public int getRankGip() {
        return rankGip;
    }

    public void setRankGip(int rankGip) {
        this.rankGip = rankGip;
    }

    public int getRankPoliticalPoints() {
        return rankPoliticalPoints;
    }

    public void setRankPoliticalPoints(int rankPoliticalPoints) {
        this.rankPoliticalPoints = rankPoliticalPoints;
    }

    public BigDecimal getGnp() {
        return gnp;
    }

    public void setGnp(BigDecimal gnp) {
        this.gnp = gnp;
    }

    public int getGnpPosition() {
        return gnpPosition;
    }

    public void setGnpPosition(int gnpPosition) {
        this.gnpPosition = gnpPosition;
    }
}
