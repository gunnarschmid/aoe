package com.nassoman.aoe.neutral;

/**
 * The strategy's own neutral planet, in full, like a player sees an own planet (UC-027 BR-06).
 *
 * @param fighters ships in orbit
 */
public record NeutralPlanet(int number, String name, int workforce, int fuel, int ore, int rare, int fighterYards,
                            int transporterYards, int pdu, int homeDefense, int morale, int fighters, int transporters) {
}
