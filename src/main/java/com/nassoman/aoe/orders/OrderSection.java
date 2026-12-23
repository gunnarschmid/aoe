package com.nassoman.aoe.orders;

/**
 * The sections of an order sheet (UC-006 Main Flow step 1), each entered by its own use case.
 */
public enum OrderSection {
    PRODUCTION("Production"),        // UC-013
    FLIGHTS("Flights"),              // UC-014
    CARGO("Cargo"),                  // UC-015
    DIPLOMACY("Diplomacy"),          // UC-016
    SPECIAL("Special orders"),       // UC-017
    PRESS("Press and messages"),     // UC-018
    VOTES("Votes");                  // UC-019

    private final String label;

    OrderSection(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
