package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.galaxy.CargoGood;

import java.io.Serializable;
import java.util.Map;

/**
 * A planet as a cargo destination, as the empire knows it from the last report.
 *
 * @param own      owned by the empire, so its storage is known
 * @param fighters own FI in orbit, needed to unload (BR-03)
 * @param goods    the planet's goods if it is own, else empty
 */
public record CargoPlanet(int number, String name, boolean own, boolean fighters, Map<CargoGood, Integer> goods)
        implements Serializable {

    public String label() {
        return number + " " + name;
    }
}
