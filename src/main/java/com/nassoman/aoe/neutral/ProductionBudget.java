package com.nassoman.aoe.neutral;

import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.orders.ProductionItem;

import java.util.EnumMap;

/**
 * Builds a production plan item by item within what a planet can afford (UC-027 Main Flow
 * step 3). A plan within the budget is built in full, whatever the fixed build order of the
 * evaluation (UC-013 BR-05).
 */
final class ProductionBudget {

    private int workforce;
    private int fuel;
    private int ore;
    private int rare;
    private int fighterYards;
    private int transporterYards;
    private final EnumMap<ProductionItem, Integer> plan = new EnumMap<>(ProductionItem.class);

    ProductionBudget(NeutralPlanet planet) {
        workforce = planet.workforce();
        fuel = planet.fuel();
        ore = planet.ore();
        rare = planet.rare();
        fighterYards = planet.fighterYards();
        transporterYards = planet.transporterYards();
    }

    /** Ships count only the yards there are now; yards built this turn add nothing to the plan. */
    boolean canBuild(ProductionItem item) {
        return workforce >= item.workforce() && fuel >= item.fuel() && ore >= item.ore() && rare >= item.rare()
                && (item != ProductionItem.FI || fighterYards > 0) && (item != ProductionItem.TR || transporterYards > 0);
    }

    boolean build(ProductionItem item) {
        if (!canBuild(item)) {
            return false;
        }
        workforce -= item.workforce();
        fuel -= item.fuel();
        ore -= item.ore();
        rare -= item.rare();
        if (item == ProductionItem.FI) {
            fighterYards--;
        } else if (item == ProductionItem.TR) {
            transporterYards--;
        }
        plan.merge(item, 1, Integer::sum);
        return true;
    }

    /** As many as possible, at most {@code limit}. */
    int buildUpTo(ProductionItem item, int limit) {
        int built = 0;
        while (built < limit && build(item)) {
            built++;
        }
        return built;
    }

    int buildAll(ProductionItem item) {
        return buildUpTo(item, Integer.MAX_VALUE);
    }

    /** One group of items at a time, only while the whole group can be afforded. */
    void buildGroups(int[] amounts, ProductionItem... items) {
        int cost = 0;
        for (int i = 0; i < items.length; i++) {
            cost += amounts[i] * items[i].workforce();
        }
        while (cost > 0 && workforce >= cost) {
            for (int i = 0; i < items.length; i++) {
                buildUpTo(items[i], amounts[i]);
            }
        }
    }

    int workforce() {
        return workforce;
    }

    Production production() {
        return Production.of(plan);
    }
}
