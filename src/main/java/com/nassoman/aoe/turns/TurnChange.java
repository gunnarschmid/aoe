package com.nassoman.aoe.turns;

import java.io.Serializable;

/**
 * Outcome of a change on the turn management page (UC-020).
 */
public sealed interface TurnChange extends Serializable {

    record Saved() implements TurnChange {
    }

    /** AF-1: a later deadline needs a reason first. */
    record ReasonNeeded() implements TurnChange {
    }

    record Invalid(String message) implements TurnChange {
    }

    /** The turn is no longer open, e.g. it is being evaluated. */
    record TurnClosed() implements TurnChange {
    }

    record NotFound() implements TurnChange {
    }
}
