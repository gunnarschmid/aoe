package com.nassoman.aoe.model.game;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.galaxy.CargoType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Cargo ships in flight. They have no owner (rulebook 6.35); 0 turns remaining = waiting (D+0).
 */
@Entity
@Table(name = "cargo_shipment")
public class CargoShipment extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turn_id", nullable = false)
    private GameTurn turn;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cargo_type", nullable = false)
    private CargoType cargoType;

    @Column(name = "ship_count", nullable = false)
    private int shipCount;

    @Column(name = "origin_planet", nullable = false)
    private int originPlanet;

    @Column(name = "destination_planet", nullable = false)
    private int destinationPlanet;

    @Column(name = "turns_remaining", nullable = false)
    private int turnsRemaining;

    public CargoShipment() {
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

    public CargoType getCargoType() {
        return cargoType;
    }

    public void setCargoType(CargoType cargoType) {
        this.cargoType = cargoType;
    }

    public int getShipCount() {
        return shipCount;
    }

    public void setShipCount(int shipCount) {
        this.shipCount = shipCount;
    }

    public int getOriginPlanet() {
        return originPlanet;
    }

    public void setOriginPlanet(int originPlanet) {
        this.originPlanet = originPlanet;
    }

    public int getDestinationPlanet() {
        return destinationPlanet;
    }

    public void setDestinationPlanet(int destinationPlanet) {
        this.destinationPlanet = destinationPlanet;
    }

    public int getTurnsRemaining() {
        return turnsRemaining;
    }

    public void setTurnsRemaining(int turnsRemaining) {
        this.turnsRemaining = turnsRemaining;
    }
}
