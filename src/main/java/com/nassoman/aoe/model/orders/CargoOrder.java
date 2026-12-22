package com.nassoman.aoe.model.orders;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.galaxy.CargoType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A cargo flight, notation origin/Ctype/count/destination (UC-015).
 */
@Entity
@Table(name = "cargo_order")
public class CargoOrder extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_sheet_id", nullable = false)
    private OrderSheet orderSheet;

    @Column(name = "origin_planet", nullable = false)
    private int originPlanet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cargo_type", nullable = false)
    private CargoType cargoType;

    @Column(name = "ship_count", nullable = false)
    private int shipCount;

    @Column(name = "destination_planet", nullable = false)
    private int destinationPlanet;

    public CargoOrder() {
        // id is assigned by the database on persist
    }

    public OrderSheet getOrderSheet() {
        return orderSheet;
    }

    public void setOrderSheet(OrderSheet orderSheet) {
        this.orderSheet = orderSheet;
    }

    public int getOriginPlanet() {
        return originPlanet;
    }

    public void setOriginPlanet(int originPlanet) {
        this.originPlanet = originPlanet;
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

    public int getDestinationPlanet() {
        return destinationPlanet;
    }

    public void setDestinationPlanet(int destinationPlanet) {
        this.destinationPlanet = destinationPlanet;
    }
}
