package com.nassoman.aoe.neutral;

import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.orders.ProductionItem;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/** The rulebook behaviour (§7.3, §7.4; UC-027 BR-10, BR-11). */
@Component
@Order(1)
class ClassicStrategy implements NeutralStrategy {

    /** BR-10: the remaining A go on these in turn. */
    private static final List<ProductionItem> IN_TURN =
            List.of(ProductionItem.FY, ProductionItem.FP, ProductionItem.OP, ProductionItem.RP);

    @Override
    public String key() {
        return "CLASSIC";
    }

    @Override
    public String label() {
        return "Classic";
    }

    @Override
    public String description() {
        return "Neutral planets behave as in the rulebook. The default.";
    }

    /** BR-10: FI, then TR, then FY and the factories in turn. */
    @Override
    public Production production(NeutralContext context) {
        ProductionBudget budget = new ProductionBudget(context.planet());
        budget.buildAll(ProductionItem.FI);
        budget.buildAll(ProductionItem.TR);
        boolean built = true;
        while (built) {
            built = false;
            for (ProductionItem item : IN_TURN) {
                built |= budget.build(item);
            }
        }
        return budget.production();
    }

    /** BR-11 */
    @Override
    public List<NeutralFlight> flights(NeutralContext context) {
        return context.randomFlight();
    }
}
