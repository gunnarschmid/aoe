package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.galaxy.CargoGood;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * An owned planet with own FI and TR in orbit at the end of the last turn, where cargo can
 * be loaded (UC-015 Main Flow step 1, AF-2, BR-03), with its goods before any loading.
 */
public record CargoOrigin(int planet, String name, int fighters, int transporters, int homeDefense,
                          Map<CargoGood, Integer> goods, List<FlightDestination> destinations) implements Serializable {

    public String label() {
        return planet + " " + name;
    }
}
