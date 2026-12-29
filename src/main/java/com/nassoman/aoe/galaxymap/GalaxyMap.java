package com.nassoman.aoe.galaxymap;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * The galaxy map of one turn as one viewer knows it (UC-035): a player's knowledge (BR-01) or,
 * for the game master and at the end of a game, the true state (BR-08, AF-3). Owner 0 is neutral.
 *
 * @param viewer    the player whose knowledge is shown; 0 for the true state
 * @param trueState true for the game master's "Whole galaxy" and the final state of an ended game
 * @param finalTurn true on the final turn of an ended game (AF-3: the switch is offered)
 * @param travel     travel turns of a normal flight (distance + 1) by {@code from * 100 + to} (BR-10)
 * @param ordersTurn the turn the viewer writes orders for now: set only on the latest turn of a
 *                   running game in a player's own view, null otherwise (BR-13)
 */
public record GalaxyMap(int gameNumber, int turnNumber, List<Integer> turns, int viewer, boolean trueState,
                        boolean finalTurn, List<Empire> empires, List<Planet> planets, List<Fleet> fleets,
                        List<Cargo> cargo, Map<Integer, Integer> travel, Integer ordersTurn) implements Serializable {

    /** Canvas size in map units (BR-06): the size of the original map. */
    public static final int WIDTH = 1000;
    public static final int HEIGHT = 722;

    /** Legend entry (BR-04). */
    public record Empire(int playerNumber, String rulerName, String empireName, boolean own) implements Serializable {
    }

    /**
     * One planet as known (BR-02, BR-03).
     *
     * @param owner    the last known owner's player number, 0 for neutral
     * @param lastSeen the turn the owner was last seen in
     * @param details  the values from the newest report that showed it; null when none did
     * @param notes    extra facts of this turn, e.g. ships that fled from a combat here
     */
    public record Planet(int number, String name, int x, int y, int owner, int lastSeen, boolean current,
                         Details details, List<String> notes) implements Serializable {
    }

    /**
     * Values of a planet from one report; null where the report does not show them
     * (a combat report shows only the PDU).
     *
     * @param source "Your planet", "Spy report", "Combat report" or "Game state"
     * @param turn   the turn the values are from
     */
    public record Details(String source, int turn, Integer gip, Integer morale, Integer workforce,
                          BigDecimal productionRate, Integer homeDefense, Integer pdu, Integer fighters,
                          Integer transporters) implements Serializable {
    }

    /** Where a fleet on the map is known from (BR-05). */
    public enum Source {
        OWN, ALLY, COMBAT, SPIED, TRUE_STATE
    }

    /**
     * Ships of one owner, in orbit ({@code turnsRemaining} 0) or in transit.
     *
     * @param owner player number, 0 for neutral
     * @param turns the flight's length in turns (distance + 1; one more for a retreat), for drawing
     */
    public record Fleet(int owner, int origin, int destination, int turnsRemaining, int turns, int fighters,
                        int transporters, Source source) implements Serializable {

        public boolean inOrbit() {
            return turnsRemaining == 0;
        }
    }

    /** A cargo shipment in transit; cargo has no owner (UC-012 step 6). */
    public record Cargo(String type, String good, int ships, int origin, int destination, int turnsRemaining,
                        int turns) implements Serializable {
    }

    public Planet planet(int number) {
        return planets.stream().filter(p -> p.number() == number).findFirst().orElseThrow();
    }

    /** BR-10: the turns a normal flight from one planet to another takes, 1 to 4. */
    public int travelTurns(int from, int to) {
        return travel.getOrDefault(from * 100 + to, 1);
    }

    /** BR-13: the turn a flight ordered now arrives with, or null when no orders can be written. */
    public Integer arrival(int from, int to) {
        return ordersTurn == null ? null : ordersTurn - 1 + travelTurns(from, to);
    }
}
