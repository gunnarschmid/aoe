package com.nassoman.aoe.orders;

import java.io.Serializable;

/**
 * A stored flight order (UC-014 Main Flow step 7).
 *
 * @param arrivalTurn the turn whose evaluation brings the ships into orbit at the destination
 */
public record FlightItem(long id, int origin, String originName, int destination, String destinationName,
                         int fighters, int transporters, int distance, int arrivalTurn) implements Serializable {

    public String route() {
        return origin + " " + originName + " → " + destination + " " + destinationName;
    }

    public String ships() {
        if (fighters > 0 && transporters > 0) {
            return fighters + " FI · " + transporters + " TR";
        }
        return fighters > 0 ? fighters + " FI" : transporters + " TR";
    }

    public String stage() {
        return FlightDestination.stage(distance);
    }
}
