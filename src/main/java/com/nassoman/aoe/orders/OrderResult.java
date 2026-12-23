package com.nassoman.aoe.orders;

import java.io.Serializable;
import java.util.List;

/**
 * Outcome of a change to an order sheet (UC-006).
 */
public sealed interface OrderResult extends Serializable {

    /** A change was stored (AF-2 when the sheet stays submitted). */
    record Saved(boolean stillSubmitted) implements OrderResult {
    }

    /** Main Flow step 4. */
    record Submitted() implements OrderResult {
    }

    /** AF-3. */
    record Withdrawn() implements OrderResult {
    }

    /** AF-1: blocking errors. */
    record Blocked(List<OrderIssue> errors) implements OrderResult {
    }

    /** AF-4: the deadline passed or the evaluation started. */
    record Locked(int turnNumber) implements OrderResult {
    }

    /** The change itself is not allowed, e.g. a ballot outside the vote's range. */
    record Rejected(String message) implements OrderResult {
    }

    /** AF-5: no active empire in a running game. */
    record NotFound() implements OrderResult {
    }
}
