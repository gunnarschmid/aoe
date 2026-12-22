package com.nassoman.aoe.model.report;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Result of spying on a planet: points to the planet snapshot of the previous turn (UC-017 BR-04).
 */
@Entity
@Table(name = "spy_report")
public class SpyReport extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turn_id", nullable = false)
    private GameTurn turn;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empire_id", nullable = false)
    private Empire empire;

    @Column(name = "planet_number", nullable = false)
    private int planetNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "snapshot_planet_turn_state_id", nullable = false)
    private PlanetTurnState snapshot;

    public SpyReport() {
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

    public int getPlanetNumber() {
        return planetNumber;
    }

    public void setPlanetNumber(int planetNumber) {
        this.planetNumber = planetNumber;
    }

    public PlanetTurnState getSnapshot() {
        return snapshot;
    }

    public void setSnapshot(PlanetTurnState snapshot) {
        this.snapshot = snapshot;
    }
}
