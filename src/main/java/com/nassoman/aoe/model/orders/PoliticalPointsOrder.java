package com.nassoman.aoe.model.orders;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Spending of political points on spying or research (UC-017).
 */
@Entity
@Table(name = "political_points_order")
public class PoliticalPointsOrder extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_sheet_id", nullable = false)
    private OrderSheet orderSheet;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "action", nullable = false, length = 15)
    private PoliticalPointsAction action;

    @Column(name = "planet_number", nullable = true)
    private Integer planetNumber;

    @Column(name = "points", nullable = false)
    private int points;

    public PoliticalPointsOrder() {
        // id is assigned by the database on persist
    }

    public OrderSheet getOrderSheet() {
        return orderSheet;
    }

    public void setOrderSheet(OrderSheet orderSheet) {
        this.orderSheet = orderSheet;
    }

    public PoliticalPointsAction getAction() {
        return action;
    }

    public void setAction(PoliticalPointsAction action) {
        this.action = action;
    }

    public Integer getPlanetNumber() {
        return planetNumber;
    }

    public void setPlanetNumber(Integer planetNumber) {
        this.planetNumber = planetNumber;
    }

    public int getPoints() {
        return points;
    }

    public void setPoints(int points) {
        this.points = points;
    }
}
