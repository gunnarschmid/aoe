package com.nassoman.aoe.model.game;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Ships of one owner heading for (or in orbit of) a planet. turnsRemaining 0 = in orbit (I), 1 = D, ... owner null = Neutral.
 */
@Entity
@Table(name = "fleet")
public class Fleet extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turn_id", nullable = false)
    private GameTurn turn;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "owner_empire_id", nullable = true)
    private Empire owner;

    @Column(name = "fighters", nullable = false)
    private int fighters;

    @Column(name = "transporters", nullable = false)
    private int transporters;

    @Column(name = "origin_planet", nullable = false)
    private int originPlanet;

    @Column(name = "destination_planet", nullable = false)
    private int destinationPlanet;

    @Column(name = "turns_remaining", nullable = false)
    private int turnsRemaining;

    @Column(name = "is_retreat", nullable = false)
    private boolean retreat = false;

    public Fleet() {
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

    public Empire getOwner() {
        return owner;
    }

    public void setOwner(Empire owner) {
        this.owner = owner;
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

    public boolean isRetreat() {
        return retreat;
    }

    public void setRetreat(boolean retreat) {
        this.retreat = retreat;
    }
}
