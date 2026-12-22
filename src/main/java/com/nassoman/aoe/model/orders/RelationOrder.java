package com.nassoman.aoe.model.orders;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.game.Empire;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A new declared PV towards another empire (UC-016).
 */
@Entity
@Table(name = "relation_order")
public class RelationOrder extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_sheet_id", nullable = false)
    private OrderSheet orderSheet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_empire_id", nullable = false)
    private Empire targetEmpire;

    @Column(name = "new_value", nullable = false)
    private int newValue;

    public RelationOrder() {
        // id is assigned by the database on persist
    }

    public OrderSheet getOrderSheet() {
        return orderSheet;
    }

    public void setOrderSheet(OrderSheet orderSheet) {
        this.orderSheet = orderSheet;
    }

    public Empire getTargetEmpire() {
        return targetEmpire;
    }

    public void setTargetEmpire(Empire targetEmpire) {
        this.targetEmpire = targetEmpire;
    }

    public int getNewValue() {
        return newValue;
    }

    public void setNewValue(int newValue) {
        this.newValue = newValue;
    }
}
