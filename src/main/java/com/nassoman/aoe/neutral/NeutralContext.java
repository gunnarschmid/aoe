package com.nassoman.aoe.neutral;

import java.util.List;
import java.util.function.IntBinaryOperator;
import java.util.random.RandomGenerator;

/**
 * What a strategy may read for one neutral planet (UC-027 BR-06): the planet itself in full,
 * the other planets only as far as a player could know them, the distances, and the
 * evaluation's seeded random source.
 */
public record NeutralContext(NeutralPlanet planet, List<KnownPlanet> planets, IntBinaryOperator distances,
                             RandomGenerator random) {

    public int distanceTo(int planetNumber) {
        return distances.applyAsInt(planet.number(), planetNumber);
    }

    /** Every planet except this one. */
    public List<KnownPlanet> others() {
        return planets.stream().filter(p -> p.number() != planet.number()).toList();
    }

    /** UC-027 BR-11, BR-41: a random share of 0 … 100 % of the ships in orbit to one random other planet. */
    List<NeutralFlight> randomFlight() {
        List<KnownPlanet> others = others();
        if (others.isEmpty()) {
            return List.of();
        }
        int share = random.nextInt(101);
        KnownPlanet target = others.get(random.nextInt(others.size()));
        int fighters = planet.fighters() * share / 100;
        int transporters = planet.transporters() * share / 100;
        return fighters + transporters == 0 ? List.of() : List.of(new NeutralFlight(target.number(), fighters, transporters));
    }
}
