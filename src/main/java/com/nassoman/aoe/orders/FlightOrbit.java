package com.nassoman.aoe.orders;

import java.io.Serializable;
import java.util.List;

/**
 * An orbit where the empire has ships that can receive flight orders (UC-014 Main Flow
 * step 1, BR-01), with what is left after the orders so far (step 4) and the planets it can
 * fly to (BR-02).
 */
public record FlightOrbit(int planet, String name, int fighters, int transporters, int fightersLeft,
                          int transportersLeft, List<FlightDestination> destinations) implements Serializable {

    public String label() {
        return planet + " " + name;
    }
}
