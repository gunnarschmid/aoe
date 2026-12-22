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

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Reference data: one of the 40 planets with its starting values (rulebook section 8). Seeded by V2.
 */
@Entity
@Table(name = "planet_template")
public class PlanetTemplate {

    @Id
    @Column(name = "planet_number", nullable = false)
    private int planetNumber;

    @Column(name = "default_name", nullable = false, length = 15)
    private String defaultName;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "category", nullable = false, length = 15)
    private PlanetCategory category;

    @Column(name = "initial_owner_player_number", nullable = true)
    private Integer initialOwnerPlayerNumber;

    @Column(name = "initial_workforce", nullable = false)
    private int initialWorkforce;

    @Column(name = "initial_production_rate", nullable = false, precision = 7, scale = 3)
    private BigDecimal initialProductionRate;

    @Column(name = "initial_pdu", nullable = false)
    private int initialPdu;

    @Column(name = "initial_fighters", nullable = false)
    private int initialFighters;

    @Column(name = "initial_transporters", nullable = false)
    private int initialTransporters;

    @Column(name = "map_x", nullable = false)
    private int mapX;

    @Column(name = "map_y", nullable = false)
    private int mapY;

    protected PlanetTemplate() {
        // for JPA
    }

    public PlanetTemplate(int planetNumber) {
        this.planetNumber = planetNumber;
    }

    public int getPlanetNumber() {
        return planetNumber;
    }

    public String getDefaultName() {
        return defaultName;
    }

    public void setDefaultName(String defaultName) {
        this.defaultName = defaultName;
    }

    public PlanetCategory getCategory() {
        return category;
    }

    public void setCategory(PlanetCategory category) {
        this.category = category;
    }

    public Integer getInitialOwnerPlayerNumber() {
        return initialOwnerPlayerNumber;
    }

    public void setInitialOwnerPlayerNumber(Integer initialOwnerPlayerNumber) {
        this.initialOwnerPlayerNumber = initialOwnerPlayerNumber;
    }

    public int getInitialWorkforce() {
        return initialWorkforce;
    }

    public void setInitialWorkforce(int initialWorkforce) {
        this.initialWorkforce = initialWorkforce;
    }

    public BigDecimal getInitialProductionRate() {
        return initialProductionRate;
    }

    public void setInitialProductionRate(BigDecimal initialProductionRate) {
        this.initialProductionRate = initialProductionRate;
    }

    public int getInitialPdu() {
        return initialPdu;
    }

    public void setInitialPdu(int initialPdu) {
        this.initialPdu = initialPdu;
    }

    public int getInitialFighters() {
        return initialFighters;
    }

    public void setInitialFighters(int initialFighters) {
        this.initialFighters = initialFighters;
    }

    public int getInitialTransporters() {
        return initialTransporters;
    }

    public void setInitialTransporters(int initialTransporters) {
        this.initialTransporters = initialTransporters;
    }

    public int getMapX() {
        return mapX;
    }

    public void setMapX(int mapX) {
        this.mapX = mapX;
    }

    public int getMapY() {
        return mapY;
    }

    public void setMapY(int mapY) {
        this.mapY = mapY;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || Hibernate.getClass(this) != Hibernate.getClass(o)) {
            return false;
        }
        return Objects.equals(planetNumber, ((PlanetTemplate) o).planetNumber);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(planetNumber);
    }
}
