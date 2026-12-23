package com.nassoman.aoe.orders;

import java.io.Serializable;
import java.util.List;
import java.util.Optional;

/**
 * The Special orders section (UC-017 Main Flow step 1): the home planet, the names and the
 * political points at the end of the last turn, with this turn's orders.
 *
 * @param orderedHome   the new home planet, or null without an order
 * @param orderedRuler  the new ruler name, or null
 * @param orderedEmpire the new empire name, or null
 */
public record SpecialOrders(int homePlanet, Integer orderedHome, List<PlanetChoice> planets, String ruler, String empire,
                            String orderedRuler, String orderedEmpire, List<PlanetRename> renames, int politicalPoints,
                            List<PointsItem> spending) implements Serializable {

    public static final SpecialOrders NONE = new SpecialOrders(0, null, List.of(), "", "", null, null, List.of(), 0, List.of());

    /** At most 15 characters (BR-03). */
    public static final int MAX_NAME = 15;

    public List<PlanetChoice> ownPlanets() {
        return planets.stream().filter(PlanetChoice::own).toList();
    }

    public Optional<PlanetChoice> planet(int number) {
        return planets.stream().filter(p -> p.number() == number).findFirst();
    }

    public String homePlanetLabel() {
        return planet(homePlanet).map(PlanetChoice::label).orElse(String.valueOf(homePlanet));
    }

    public int spent() {
        return spending.stream().mapToInt(PointsItem::points).sum();
    }

    /** Main Flow step 5. */
    public int left() {
        return politicalPoints - spent();
    }

    public boolean hasOrders() {
        return orderedHome != null || orderedRuler != null || orderedEmpire != null || !renames.isEmpty()
                || !spending.isEmpty();
    }
}
