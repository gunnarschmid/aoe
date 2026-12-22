package com.nassoman.aoe.model.galaxy;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.Hibernate;

import java.io.Serializable;
import java.util.Objects;

/**
 * Reference data: distance between two planets, 0-3 meaning D to D+3. Seeded by V2.
 * Stored in both directions.
 */
@Entity
@Table(name = "planet_distance")
public class PlanetDistance {

    @EmbeddedId
    private Key key;

    @Column(name = "distance", nullable = false)
    private int distance;

    protected PlanetDistance() {
        // for JPA
    }

    public PlanetDistance(int fromPlanet, int toPlanet, int distance) {
        this.key = new Key(fromPlanet, toPlanet);
        this.distance = distance;
    }

    public int getFromPlanet() {
        return key.fromPlanet;
    }

    public int getToPlanet() {
        return key.toPlanet;
    }

    /** Distance step: 0 = D, 1 = D+1, 2 = D+2, 3 = D+3. */
    public int getDistance() {
        return distance;
    }

    /** Travel time of a normal flight in turns (distance + 1). A retreat takes one turn more. */
    public int getTurns() {
        return distance + 1;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || Hibernate.getClass(this) != Hibernate.getClass(o)) {
            return false;
        }
        return Objects.equals(key, ((PlanetDistance) o).key);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(key);
    }

    /** Composite primary key (from_planet, to_planet). */
    @Embeddable
    public static class Key implements Serializable {

        @Column(name = "from_planet", nullable = false)
        private int fromPlanet;

        @Column(name = "to_planet", nullable = false)
        private int toPlanet;

        protected Key() {
            // for JPA
        }

        public Key(int fromPlanet, int toPlanet) {
            this.fromPlanet = fromPlanet;
            this.toPlanet = toPlanet;
        }

        public int getFromPlanet() {
            return fromPlanet;
        }

        public int getToPlanet() {
            return toPlanet;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Key other && fromPlanet == other.fromPlanet && toPlanet == other.toPlanet;
        }

        @Override
        public int hashCode() {
            return Objects.hash(fromPlanet, toPlanet);
        }
    }
}
