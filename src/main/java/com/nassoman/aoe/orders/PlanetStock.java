package com.nassoman.aoe.orders;

import java.io.Serializable;

/**
 * What a planet has for production this turn: its state at the end of the last evaluated
 * turn (UC-013 Main Flow step 1).
 */
public record PlanetStock(int workforce, int fuel, int ore, int rare, int fighterYards, int transporterYards, int pdu,
                          int homeDefense) implements Serializable {
}
