package com.nassoman.aoe.neutral;

import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.orders.ProductionItem;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/** UC-027 BR-40, BR-41. */
@Component
@Order(4)
class ChaoticStrategy implements NeutralStrategy {

    @Override
    public String key() {
        return "CHAOTIC";
    }

    @Override
    public String label() {
        return "Chaotic";
    }

    @Override
    public String description() {
        return "Neutral planets act unpredictably.";
    }

    /**
     * BR-40: one random item at a time while anything can be afforded. Drawing only among the
     * affordable items gives the same choices as drawing from all and skipping the others.
     */
    @Override
    public Production production(NeutralContext context) {
        ProductionBudget budget = new ProductionBudget(context.planet());
        List<ProductionItem> affordable = Arrays.stream(ProductionItem.values()).filter(budget::canBuild).toList();
        while (!affordable.isEmpty()) {
            budget.build(affordable.get(context.random().nextInt(affordable.size())));
            affordable = affordable.stream().filter(budget::canBuild).toList();
        }
        return budget.production();
    }

    /** BR-41: half the time nothing; otherwise like the rulebook. */
    @Override
    public List<NeutralFlight> flights(NeutralContext context) {
        if (context.planet().fighters() + context.planet().transporters() == 0 || context.random().nextBoolean()) {
            return List.of();
        }
        return context.randomFlight();
    }
}
