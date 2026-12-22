package com.nassoman.aoe.model.orders;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

/**
 * Change of home planet (UC-017). At most one per order sheet.
 */
@Entity
@Table(name = "home_planet_order")
public class HomePlanetOrder extends AbstractEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_sheet_id", nullable = false, unique = true)
    private OrderSheet orderSheet;

    @Column(name = "planet_number", nullable = false)
    private int planetNumber;

    public HomePlanetOrder() {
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
}
