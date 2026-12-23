package com.nassoman.aoe.orders;

import java.io.Serializable;

/**
 * One other empire in the Diplomacy section (UC-016 Main Flow step 1).
 *
 * @param declared  my declared PV at the end of the last turn
 * @param effective the effective PV then: the lower of both declared values (BR-02)
 * @param ordered   the PV this turn's order declares, or null without an order (BR-04)
 */
public record DiplomacyRow(int playerNumber, String ruler, int declared, int effective, Integer ordered)
        implements Serializable {

    static final String LOWER = "Takes effect at the evaluation, before any flight: PV %d %s with %s.";
    static final String RAISE = "Takes effect only if %s also declares at least %d.";

    public String label() {
        return playerNumber + " " + ruler;
    }

    /** What the empire declares after this turn's order. */
    public int declaring() {
        return ordered == null ? declared : ordered;
    }

    /** BR-03: one step per turn. */
    public boolean allowed(int value) {
        return value >= 0 && value <= 2 && Math.abs(value - declared) <= 1;
    }

    /** Main Flow step 3; empty without an order. */
    public String effect() {
        if (ordered == null) {
            return "";
        }
        if (ordered < declared) {
            return LOWER.formatted(Math.min(ordered, effective), name(Math.min(ordered, effective)), ruler);
        }
        return RAISE.formatted(ruler, ordered);
    }

    public static String name(int pv) {
        return switch (pv) {
            case 0 -> "war";
            case 2 -> "alliance";
            default -> "neutral";
        };
    }
}
