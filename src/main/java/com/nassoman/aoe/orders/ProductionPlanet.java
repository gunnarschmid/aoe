package com.nassoman.aoe.orders;

import java.io.Serializable;

/**
 * One owned planet in the Production section (UC-013 Main Flow step 1) with its order and
 * what that order would build.
 */
public record ProductionPlanet(int number, String name, PlanetStock stock, ProductionPlan plan) implements Serializable {

    public Production ordered() {
        return plan.ordered();
    }

    public String label() {
        return number + " " + name;
    }
}
