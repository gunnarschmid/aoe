package com.nassoman.aoe.neutral;

import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.orders.ProductionItem;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** UC-027 BR-30 … BR-33. */
@Component
@Order(3)
class AggressiveStrategy implements NeutralStrategy {

    /** BR-32 */
    static final double MARGIN = 1.5;
    /** BR-30: 3 FI to 1 TR. */
    private static final List<ProductionItem> SHIPS =
            List.of(ProductionItem.FI, ProductionItem.FI, ProductionItem.FI, ProductionItem.TR);

    @Override
    public String key() {
        return "AGGRESSIVE";
    }

    @Override
    public String label() {
        return "Aggressive";
    }

    @Override
    public String description() {
        return "Neutral planets attack weak neighbours.";
    }

    /**
     * BR-30: FI and TR 3 : 1 as far as yards and stock allow, then TY up to 1 per 3 FY, then
     * factories in groups in the ratio of what those ships cost (5 FP, 6 OP, 10 RP), then FY.
     */
    @Override
    public Production production(NeutralContext context) {
        NeutralPlanet planet = context.planet();
        ProductionBudget budget = new ProductionBudget(planet);
        boolean built = true;
        while (built) {
            built = false;
            for (ProductionItem ship : SHIPS) {
                built |= budget.build(ship);
            }
        }
        budget.buildUpTo(ProductionItem.TY, (planet.fighterYards() + 2) / 3 - planet.transporterYards());
        budget.buildGroups(new int[] {5, 6, 10}, ProductionItem.FP, ProductionItem.OP, ProductionItem.RP);
        budget.buildAll(ProductionItem.FY);
        return budget.production();
    }

    /**
     * BR-31 … BR-33 on what the neutrals know (BR-06): a target's defence is its known fighters
     * at FM% 100 and its PDU at PM% 100.
     */
    @Override
    public List<NeutralFlight> flights(NeutralContext context) {
        NeutralPlanet home = context.planet();
        int garrison = Math.min(home.fighters(), Math.max(1, (home.fighters() + 3) / 4));
        int fighters = home.fighters() - garrison;
        int transporters = home.transporters();
        List<KnownPlanet> owned = context.others().stream().filter(p -> !p.neutral()).toList();
        Optional<Integer> nearest = owned.stream().map(p -> context.distanceTo(p.number())).min(Integer::compare);
        if (nearest.isEmpty() || fighters + transporters == 0) {
            return List.of();
        }
        long attack = fighters * 100L;
        return owned.stream()
                .filter(p -> context.distanceTo(p.number()) <= nearest.get() + 1)
                .filter(p -> attack >= MARGIN * defence(p))
                .filter(p -> transporters * 100L * MARGIN > p.pdu() * 100L)
                .max(Comparator.comparingDouble((KnownPlanet p) -> chance(attack, p))
                        .thenComparing(p -> -context.distanceTo(p.number()))
                        .thenComparing(p -> -p.number()))
                .map(target -> List.of(new NeutralFlight(target.number(), fighters, transporters)))
                .orElse(List.of()); // BR-33
    }

    static long defence(KnownPlanet target) {
        return target.fighters() * 100L;
    }

    private static double chance(long attack, KnownPlanet target) {
        return defence(target) == 0 ? Double.MAX_VALUE : (double) attack / defence(target);
    }
}
