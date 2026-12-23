package com.nassoman.aoe.orders;

import java.io.Serializable;

/**
 * A planet ships can fly to from an orbit (UC-014 BR-02), with the distance from the
 * distance table: 0–3 = D … D+3, taking 1 to 4 turns (BR-03).
 */
public record FlightDestination(int planet, String name, int distance) implements Serializable {

    public String label() {
        return planet + " " + name;
    }

    public String stage() {
        return stage(distance);
    }

    static String stage(int distance) {
        return distance == 0 ? "D" : "D+" + distance;
    }

    /** The turn whose evaluation brings the ships into orbit, for an order given in {@code turn}. */
    public int arrivalTurn(int turn) {
        return turn + distance;
    }
}
