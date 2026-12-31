package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;

/**
 * The sections of an order sheet (UC-006 Main Flow step 1), each entered by its own use case.
 */
public enum OrderSection {
    PRODUCTION("orders.section.production"),        // UC-013
    FLIGHTS("orders.section.flights"),              // UC-014
    CARGO("orders.section.cargo"),                  // UC-015
    DIPLOMACY("orders.section.diplomacy"),          // UC-016
    SPECIAL("orders.section.special"),       // UC-017
    PRESS("orders.section.press"),     // UC-018
    VOTES("orders.section.votes");                  // UC-019

    private final String key;

    OrderSection(String key) {
        this.key = key;
    }

    /** The text key of the section's name. */
    public String key() {
        return key;
    }

    /** The section's name in the language in effect. */
    public String label() {
        return Texts.t(key);
    }
}
