package com.nassoman.aoe.orders;

import java.io.Serializable;

/**
 * A problem found on an order sheet. Blocking issues prevent submitting (UC-006 BR-02);
 * the others are warnings.
 */
public record OrderIssue(OrderSection section, String message, boolean blocking) implements Serializable {

    public static OrderIssue warning(OrderSection section, String message) {
        return new OrderIssue(section, message, false);
    }

    public static OrderIssue error(OrderSection section, String message) {
        return new OrderIssue(section, message, true);
    }
}
