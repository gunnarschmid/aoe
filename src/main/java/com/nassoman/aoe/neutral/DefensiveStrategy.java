package com.nassoman.aoe.neutral;

import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.orders.ProductionItem;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * UC-027 BR-20 … BR-22. A deviation from the rulebook, where neutral planets never build PDU
 * beyond HD (§7.6).
 */
@Component
@Order(2)
class DefensiveStrategy implements NeutralStrategy {

    static final int PDU_PER_HD = 3;

    @Override
    public String key() {
        return "DEFENSIVE";
    }

    @Override
    public String label() {
        return "Defensive";
    }

    @Override
    public String description() {
        return "Neutral planets build up their defence and never attack.";
    }

    /**
     * BR-20: PDU up to 3 × HD (those up to HD come free in the growth phase, BR-04), then FI,
     * then factories in groups of 1 FP, 1 OP and 3 RP, then FY. No TR.
     */
    @Override
    public Production production(NeutralContext context) {
        NeutralPlanet planet = context.planet();
        ProductionBudget budget = new ProductionBudget(planet);
        budget.buildUpTo(ProductionItem.PDU, PDU_PER_HD * planet.homeDefense() - Math.max(planet.pdu(), planet.homeDefense()));
        budget.buildAll(ProductionItem.FI);
        budget.buildGroups(new int[] {1, 1, 3}, ProductionItem.FP, ProductionItem.OP, ProductionItem.RP);
        budget.buildAll(ProductionItem.FY);
        return budget.production();
    }

    /** BR-21: all ships stay to defend. */
    @Override
    public List<NeutralFlight> flights(NeutralContext context) {
        return List.of();
    }
}
