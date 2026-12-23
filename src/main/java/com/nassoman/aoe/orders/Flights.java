package com.nassoman.aoe.orders;

import java.io.Serializable;
import java.util.List;
import java.util.Optional;

/**
 * The Flights section (UC-014): the orbits with ships and the flight orders so far.
 */
public record Flights(List<FlightOrbit> orbits, List<FlightItem> orders) implements Serializable {

    public static final Flights NONE = new Flights(List.of(), List.of());

    public Optional<FlightOrbit> orbit(int planet) {
        return orbits.stream().filter(o -> o.planet() == planet).findFirst();
    }
}
