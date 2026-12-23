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
 * Rename the ruler, the empire or a planet (UC-017). planetNumber is set only for PLANET.
 */
@Entity
@Table(name = "rename_order")
public class RenameOrder extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_sheet_id", nullable = false)
    private OrderSheet orderSheet;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "target", nullable = false, length = 10)
    private RenameTarget target;

    @Column(name = "planet_number", nullable = true)
    private Integer planetNumber;

    @Column(name = "new_name", nullable = false, length = 15)
    private String newName;

    /** UC-025 AF-2: the game master rejected the name; the previous one stays. */
    @Column(name = "rejected", nullable = false)
    private boolean rejected;

    public RenameOrder() {
        // id is assigned by the database on persist
    }

    public OrderSheet getOrderSheet() {
        return orderSheet;
    }

    public void setOrderSheet(OrderSheet orderSheet) {
        this.orderSheet = orderSheet;
    }

    public RenameTarget getTarget() {
        return target;
    }

    public void setTarget(RenameTarget target) {
        this.target = target;
    }

    public Integer getPlanetNumber() {
        return planetNumber;
    }

    public void setPlanetNumber(Integer planetNumber) {
        this.planetNumber = planetNumber;
    }

    public boolean isRejected() {
        return rejected;
    }

    public void setRejected(boolean rejected) {
        this.rejected = rejected;
    }

    public String getNewName() {
        return newName;
    }

    public void setNewName(String newName) {
        this.newName = newName;
    }
}
