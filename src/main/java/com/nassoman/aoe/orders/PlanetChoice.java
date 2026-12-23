package com.nassoman.aoe.orders;

import java.io.Serializable;

/** A planet to pick in the Special orders section (UC-017), as of the last report. */
public record PlanetChoice(int number, String name, boolean own) implements Serializable {

    public String label() {
        return number + " " + name;
    }
}
