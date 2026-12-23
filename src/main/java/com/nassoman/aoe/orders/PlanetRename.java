package com.nassoman.aoe.orders;

import java.io.Serializable;

/**
 * A planet rename order (UC-017 Main Flow step 3).
 *
 * @param own false for a pre-emptive rename, which applies only after a conquest (AF-3)
 */
public record PlanetRename(int planet, String oldName, String newName, boolean own) implements Serializable {

    static final String PREEMPTIVE = "Applies only if you conquer the planet this turn.";

    public String label() {
        return planet + " " + oldName + " → " + newName;
    }
}
