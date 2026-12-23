package com.nassoman.aoe.evaluation;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * The economic formulas of the rulebook (§4.41–§4.46), used for the start position
 * (UC-011) and for every evaluation (UC-021). See the data model, "Derived Values".
 */
public final class Economy {

    /** PM% +10 per turn up to 250; 50 after a conquest or revolution (§4.42). */
    public static final int MORALE_GROWTH = 10;
    public static final int MAX_PLANET_MORALE = 250;
    public static final int CONQUERED_MORALE = 50;

    /** FM% and TM% stay within 50–150 (UC-022 BR-05). */
    public static final int MIN_SHIP_MORALE = 50;
    public static final int MAX_SHIP_MORALE = 150;
    /** UC-017 BR-04: the cost of one spy report. */
    public static final int SPY_COST = 7;
    /** UC-019 BR-03: no game lasts longer, extensions included. */
    public static final int MAX_GAME_LENGTH = 30;
    /** UC-019 BR-02: an extension vote asks for 0 to 10 more turns. */
    public static final int MAX_EXTENSION = 10;

    /** Storage per plant (§4.45). */
    public static final int STORAGE_PER_PLANT = 10;

    /** PR gained per multiple of 200 above the high-water mark (BR-06). */
    public static final BigDecimal PR_STEP = new BigDecimal("0.016");

    private Economy() {
    }

    /** HD = int((A − 1) / 40) + 1 (§4.44, UC-021 BR-07) */
    public static int homeDefense(int workforce) {
        return (workforce - 1) / 40 + 1;
    }

    /** GIP = FP + OP + RP + int(A × PR / 20) + int(SP / 10) (§4.41, UC-021 BR-06) */
    public static int gip(int plants, int workforce, BigDecimal productionRate, int stockPiles) {
        int labour = productionRate.multiply(BigDecimal.valueOf(workforce)).divideToIntegralValue(BigDecimal.valueOf(20)).intValue();
        return plants + labour + stockPiles / 10;
    }

    /** L40 / L200: how many multiples of {@code step} the GIP is strictly above. */
    public static int level(int gip, int step) {
        return Math.max(0, Math.ceilDiv(gip, step) - 1);
    }

    /** A grows by 1 for every multiple of 40 the GIP passes above the high-water mark (BR-06). */
    public static int workforceGrowth(int gip, int highWater) {
        return Math.max(0, level(gip, 40) - level(highWater, 40));
    }

    /** PR grows by 0.016 for every multiple of 200 the GIP passes above the high-water mark (BR-06). */
    public static BigDecimal productionRateGrowth(int gip, int highWater) {
        return PR_STEP.multiply(BigDecimal.valueOf(Math.max(0, level(gip, 200) - level(highWater, 200))));
    }

    /** int(plants × PR) (§4.45). Example: 30 FP × PR 0.816 = 24 FUEL. */
    public static int output(int plants, BigDecimal productionRate) {
        return productionRate.multiply(BigDecimal.valueOf(plants)).setScale(0, RoundingMode.FLOOR).intValue();
    }

    /** The stock after a turn's output, capped at plants × 10; a stock above that is not cut. */
    public static int stockAfterOutput(int stock, int plants, BigDecimal productionRate) {
        return Math.max(stock, Math.min(stock + output(plants, productionRate), plants * STORAGE_PER_PLANT));
    }

    public static int shipMorale(int value) {
        return Math.clamp(value, MIN_SHIP_MORALE, MAX_SHIP_MORALE);
    }
}
