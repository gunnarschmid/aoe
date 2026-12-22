package com.nassoman.aoe.model.game;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * The PV one empire declares towards another in a turn (0 war, 1 neutral, 2 alliance). Effective PV = minimum of both directions.
 */
@Entity
@Table(name = "political_relation")
public class PoliticalRelation extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turn_id", nullable = false)
    private GameTurn turn;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "from_empire_id", nullable = false)
    private Empire fromEmpire;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_empire_id", nullable = false)
    private Empire toEmpire;

    @Column(name = "declared_value", nullable = false)
    private int declaredValue;

    public PoliticalRelation() {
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

    public Empire getFromEmpire() {
        return fromEmpire;
    }

    public void setFromEmpire(Empire fromEmpire) {
        this.fromEmpire = fromEmpire;
    }

    public Empire getToEmpire() {
        return toEmpire;
    }

    public void setToEmpire(Empire toEmpire) {
        this.toEmpire = toEmpire;
    }

    public int getDeclaredValue() {
        return declaredValue;
    }

    public void setDeclaredValue(int declaredValue) {
        this.declaredValue = declaredValue;
    }
}
