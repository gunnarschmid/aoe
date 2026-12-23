package com.nassoman.aoe.evaluation;

import com.nassoman.aoe.model.report.CombatStance;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Space combat and landing at one planet (UC-022, rulebook §7.7, §7.8). Pure arithmetic:
 * the evaluation turns fleets into {@link Party parties} and applies the {@link Result}.
 */
public final class Battle {

    /** Main Flow step 5: AD is capped at 2.5. */
    public static final BigDecimal MAX_SUPERIORITY = new BigDecimal("2.5");

    /** Main Flow step 3: 1 escort FI per 5 TR or part of 5. */
    public static final int TR_PER_ESCORT = 5;

    private static final MathContext MATH = MathContext.DECIMAL64;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal HALF = new BigDecimal("0.5");

    private Battle() {
    }

    /**
     * One side's ships at the planet.
     *
     * @param owner the planet's owner: its FI also count PM% above 100 (step 4)
     */
    public record Party(CombatStance stance, int fighters, int transporters, int fighterMorale,
                        int transporterMorale, boolean owner) {

        /** Step 3 */
        public int escorts() {
            return Math.min(fighters, Math.ceilDiv(transporters, TR_PER_ESCORT));
        }

        /** AF / DF of this party: the FI that fight actively. */
        public int active() {
            return fighters - escorts();
        }

        boolean fights() {
            return stance != CombatStance.NEUTRAL;
        }
    }

    /** What happened to one party. */
    public record Loss(int fightersLost, int transportersLost, int fighterMoraleChange, int transporterMoraleChange,
                       int fled, int pduDestroyed) {
    }

    /**
     * @param losses      in the order of the parties given
     * @param landed      the landing succeeded (step 9)
     * @param conqueror   index of the party that takes the planet, or -1
     */
    public record Result(boolean attackersWon, int attackingFighters, int defendingFighters, BigDecimal attackStrength,
                         BigDecimal defenseStrength, BigDecimal superiority, BigDecimal landingAttackStrength,
                         BigDecimal landingDefenseStrength, int pduDestroyed, boolean landed, int conqueror,
                         List<Loss> losses) {
    }

    /**
     * Steps 3–9 for one planet with at least one attacker.
     *
     * @param pdu          PDU on the planet
     * @param planetMorale PM% of the planet
     */
    public static Result resolve(List<Party> parties, int pdu, int planetMorale, RandomGenerator random) {
        int n = parties.size();
        int[] fightersLost = new int[n];
        int[] transportersLost = new int[n];
        int[] destroyed = new int[n];
        int[] pduDestroyed = new int[n];

        // Step 4
        BigDecimal attack = BigDecimal.ZERO;
        BigDecimal defense = BigDecimal.ZERO;
        int af = 0;
        int df = 0;
        for (Party p : parties) {
            if (p.stance() == CombatStance.ATTACKS) {
                af += p.active();
                attack = attack.add(strength(p, planetMorale));
            } else if (p.stance() == CombatStance.DEFENDS) {
                df += p.active();
                defense = defense.add(strength(p, planetMorale));
            }
        }

        // Step 5 and AF-2: without active defenders the attackers win, without active attackers the
        // defenders. AD is kept as the exact fraction num / den, so the INT() below are exact.
        boolean attackersWon;
        BigDecimal num = MAX_SUPERIORITY;
        BigDecimal den = BigDecimal.ONE;
        if (df == 0) {
            attackersWon = true;
        } else if (af == 0) {
            attackersWon = false;
        } else {
            attackersWon = attack.compareTo(defense) > 0;
            BigDecimal high = attack.max(defense);
            BigDecimal low = attack.min(defense);
            if (high.compareTo(MAX_SUPERIORITY.multiply(low)) <= 0) {
                num = high;
                den = low;
            }
        }
        BigDecimal superiority = num.divide(den, 3, RoundingMode.HALF_UP);

        // Step 6: losses per pair of attacker j and defender i
        if (af > 0 && df > 0) {
            int[][] raw = new int[n][n]; // raw[victim][shooter]
            for (int j = 0; j < n; j++) {
                Party a = parties.get(j);
                if (a.stance() != CombatStance.ATTACKS || a.active() == 0) {
                    continue;
                }
                for (int i = 0; i < n; i++) {
                    Party v = parties.get(i);
                    if (v.stance() != CombatStance.DEFENDS || v.active() == 0) {
                        continue;
                    }
                    raw[j][i] = pairLoss(v.active(), v.fighterMorale(), num, den, a.active(), af);
                    raw[i][j] = pairLoss(a.active(), a.fighterMorale(), num, den, v.active(), df);
                }
            }
            for (int victim = 0; victim < n; victim++) {
                // Beyond the active FI the escorts are hit too, but never more than there are.
                int left = parties.get(victim).fighters();
                for (int shooter = 0; shooter < n; shooter++) {
                    int hit = Math.min(raw[victim][shooter], left);
                    left -= hit;
                    fightersLost[victim] += hit;
                    destroyed[shooter] += hit;
                }
            }
        }

        // Step 7: the losing side loses all TR, its surviving FI flee
        CombatStance losers = attackersWon ? CombatStance.DEFENDS : CombatStance.ATTACKS;
        int[] fled = new int[n];
        for (int k = 0; k < n; k++) {
            Party p = parties.get(k);
            if (p.stance() == losers) {
                transportersLost[k] = p.transporters();
                fled[k] = p.fighters() - fightersLost[k];
            }
        }

        // Step 8: landing
        BigDecimal landingAttack = null;
        BigDecimal landingDefense = null;
        boolean landed = false;
        int conqueror = -1;
        int totalPdu = 0;
        int at = parties.stream().filter(p -> p.stance() == CombatStance.ATTACKS).mapToInt(Party::transporters).sum();
        if (attackersWon && at > 0) {
            // AS = Σ AT × TM% × AD, DS = PDU × PM%; compared exactly as Σ AT × TM × num > PDU × PM × den
            landingDefense = BigDecimal.valueOf((long) pdu * planetMorale).divide(HUNDRED, MATH);
            BigDecimal attackPower = BigDecimal.ZERO;
            int pduLeft = pdu;
            for (int j = 0; j < n; j++) {
                Party a = parties.get(j);
                if (a.stance() != CombatStance.ATTACKS || a.transporters() == 0) {
                    continue;
                }
                BigDecimal power = BigDecimal.valueOf((long) a.transporters() * a.transporterMorale());
                attackPower = attackPower.add(power);
                // Aj loses INT((PDU × PM% / 100) × AT(Aj) / AT)
                transportersLost[j] = Math.min(a.transporters(), floor(BigDecimal.valueOf((long) pdu * planetMorale * a.transporters()),
                        BigDecimal.valueOf(100L * at)));
                // Aj destroys INT(AT(Aj) × TM%(Aj) × AD / 100), never more than exist (BR-04, BR-09)
                pduDestroyed[j] = Math.min(floor(power.multiply(num), HUNDRED.multiply(den)), pduLeft);
                pduLeft -= pduDestroyed[j];
            }
            totalPdu = pdu - pduLeft;
            landingAttack = attackPower.multiply(num).divide(HUNDRED.multiply(den), MATH);
            landed = attackPower.multiply(num).compareTo(BigDecimal.valueOf((long) pdu * planetMorale).multiply(den)) > 0;
            if (landed) {
                conqueror = conqueror(parties, random);
            }
        }

        // Step 11, BR-05
        List<Loss> losses = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            Party p = parties.get(k);
            int fm = 0;
            int tm = 0;
            if (p.fights()) {
                boolean won = (p.stance() == CombatStance.ATTACKS) == attackersWon;
                fm = destroyed[k] - fightersLost[k] + (won ? 1 : -1);
                tm = pduDestroyed[k] - transportersLost[k];
            }
            losses.add(new Loss(fightersLost[k], transportersLost[k], fm, tm, fled[k], pduDestroyed[k]));
        }
        return new Result(attackersWon, af, df, scale(attack), scale(defense), superiority,
                scale(landingAttack), scale(landingDefense), totalPdu, landed, conqueror, losses);
    }

    /** Step 4: FI × FM%, and for the owner × PM% if PM% is above 100 (BR-03). */
    static BigDecimal strength(Party p, int planetMorale) {
        BigDecimal value = BigDecimal.valueOf(p.active()).multiply(BigDecimal.valueOf(p.fighterMorale())).divide(HUNDRED, MATH);
        if (p.owner() && planetMorale > 100) {
            value = value.multiply(BigDecimal.valueOf(planetMorale)).divide(HUNDRED, MATH);
        }
        return value;
    }

    /**
     * Step 6: INT(0.5 × (F(other) × FM%(other) / 100 / AD) × F(own) / F(side)), with AD = num / den.
     */
    static int pairLoss(int otherFighters, int otherMorale, BigDecimal num, BigDecimal den, int ownFighters, int sideFighters) {
        BigDecimal numerator = HALF.multiply(BigDecimal.valueOf((long) otherFighters * otherMorale * ownFighters)).multiply(den);
        BigDecimal denominator = HUNDRED.multiply(num).multiply(BigDecimal.valueOf(sideFighters));
        return floor(numerator, denominator);
    }

    /** Step 9: most TR, then higher TM%, then more active FI, then lot. */
    private static int conqueror(List<Party> parties, RandomGenerator random) {
        List<Integer> candidates = new ArrayList<>();
        for (int k = 0; k < parties.size(); k++) {
            if (parties.get(k).stance() == CombatStance.ATTACKS && parties.get(k).transporters() > 0) {
                candidates.add(k);
            }
        }
        Comparator<Integer> best = Comparator.<Integer>comparingInt(k -> parties.get(k).transporters())
                .thenComparingInt(k -> parties.get(k).transporterMorale())
                .thenComparingInt(k -> parties.get(k).active());
        candidates.sort(best.reversed());
        int top = candidates.getFirst();
        List<Integer> tied = candidates.stream().filter(k -> best.compare(k, top) == 0).toList();
        return tied.size() == 1 ? top : tied.get(random.nextInt(tied.size()));
    }

    /** INT() of a non-negative quotient, exact. */
    private static int floor(BigDecimal numerator, BigDecimal denominator) {
        return numerator.divideToIntegralValue(denominator).intValue();
    }

    private static BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }
}
