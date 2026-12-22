package com.nassoman.aoe.model.orders;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * What one planet should build this turn (UC-013).
 */
@Entity
@Table(name = "production_order")
public class ProductionOrder extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_sheet_id", nullable = false)
    private OrderSheet orderSheet;

    @Column(name = "planet_number", nullable = false)
    private int planetNumber;

    @Column(name = "pdu", nullable = false)
    private int pdu = 0;

    @Column(name = "fuel_plants", nullable = false)
    private int fuelPlants = 0;

    @Column(name = "ore_plants", nullable = false)
    private int orePlants = 0;

    @Column(name = "rare_plants", nullable = false)
    private int rarePlants = 0;

    @Column(name = "fighter_yards", nullable = false)
    private int fighterYards = 0;

    @Column(name = "transporter_yards", nullable = false)
    private int transporterYards = 0;

    @Column(name = "fighters", nullable = false)
    private int fighters = 0;

    @Column(name = "transporters", nullable = false)
    private int transporters = 0;

    public ProductionOrder() {
        // id is assigned by the database on persist
    }

    public OrderSheet getOrderSheet() {
        return orderSheet;
    }

    public void setOrderSheet(OrderSheet orderSheet) {
        this.orderSheet = orderSheet;
    }

    public int getPlanetNumber() {
        return planetNumber;
    }

    public void setPlanetNumber(int planetNumber) {
        this.planetNumber = planetNumber;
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
}
