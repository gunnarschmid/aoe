package com.nassoman.aoe.model.orders;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Ships sent from an orbit to a destination planet (UC-014).
 */
@Entity
@Table(name = "flight_order")
public class FlightOrder extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_sheet_id", nullable = false)
    private OrderSheet orderSheet;

    @Column(name = "origin_planet", nullable = false)
    private int originPlanet;

    @Column(name = "destination_planet", nullable = false)
    private int destinationPlanet;

    @Column(name = "fighters", nullable = false)
    private int fighters = 0;

    @Column(name = "transporters", nullable = false)
    private int transporters = 0;

    public FlightOrder() {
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

    public int getDestinationPlanet() {
        return destinationPlanet;
    }

    public void setDestinationPlanet(int destinationPlanet) {
        this.destinationPlanet = destinationPlanet;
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
