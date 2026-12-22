package com.nassoman.aoe.model.galaxy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.Hibernate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Objects;

/**
 * Reference data: cargo ship type C0-C9 and its load per ship (rulebook 6.35). Seeded by V2.
 */
@Entity
@Table(name = "cargo_type")
public class CargoType {

    @Id
    @Column(name = "code", nullable = false, length = 2)
    private String code;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "good", nullable = false, length = 10)
    private CargoGood good;

    @Column(name = "quantity_per_ship", nullable = false)
    private int quantityPerShip;

    protected CargoType() {
        // for JPA
    }

    public CargoType(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public CargoGood getGood() {
        return good;
    }

    public void setGood(CargoGood good) {
        this.good = good;
    }

    public int getQuantityPerShip() {
        return quantityPerShip;
    }

    public void setQuantityPerShip(int quantityPerShip) {
        this.quantityPerShip = quantityPerShip;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || Hibernate.getClass(this) != Hibernate.getClass(o)) {
            return false;
        }
        return Objects.equals(code, ((CargoType) o).code);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(code);
    }
}
