package com.nassoman.aoe.neutral;

/**
 * A planet as a neutral strategy sees it during an evaluation (UC-027 BR-06).
 *
 * @param owner        the owner's player number, or null for a neutral planet
 * @param fighters     ships of the planet's own side in orbit
 * @param defence      UC-027 BR-31: what an attacker has to beat in orbit: the owner's FI × FM%
 *                     (× PM% if PM% is above 100) plus the FI × FM% of the empires that defend it
 */
public record NeutralPlanet(int number, String name, Integer owner, int workforce, int fuel, int ore, int rare,
                            int fighterYards, int transporterYards, int pdu, int homeDefense, int morale,
                            int fighters, int transporters, long defence) {

    public boolean neutral() {
        return owner == null;
    }
}
