package com.nassoman.aoe.seats;

import java.io.Serializable;

/** Outcome of a seat change (UC-024). */
public sealed interface SeatResult extends Serializable {

    /** @param message what happened, for a notification */
    record Done(String message) implements SeatResult {
    }

    record Rejected(String message) implements SeatResult {
    }

    record NotFound() implements SeatResult {
    }
}
