package com.nassoman.aoe.model.game;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A voted deviation from the official rules (UC-019 BR-05).
 */
@Entity
@Table(name = "rule_variant")
public class RuleVariant extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @Column(name = "variant_key", nullable = false, length = 50)
    private String variantKey;

    @Column(name = "variant_value", nullable = false, length = 255)
    private String variantValue;

    @Column(name = "decided_in_turn", nullable = false)
    private int decidedInTurn;

    public RuleVariant() {
        // id is assigned by the database on persist
    }

    public Game getGame() {
        return game;
    }

    public void setGame(Game game) {
        this.game = game;
    }

    public String getVariantKey() {
        return variantKey;
    }

    public void setVariantKey(String variantKey) {
        this.variantKey = variantKey;
    }

    public String getVariantValue() {
        return variantValue;
    }

    public void setVariantValue(String variantValue) {
        this.variantValue = variantValue;
    }

    public int getDecidedInTurn() {
        return decidedInTurn;
    }

    public void setDecidedInTurn(int decidedInTurn) {
        this.decidedInTurn = decidedInTurn;
    }
}
