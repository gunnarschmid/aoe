package com.nassoman.aoe.orders;

import java.io.Serializable;
import java.util.Arrays;
import java.util.List;

/**
 * What a production order would build on a planet (UC-013 Main Flow step 3, AF-1): the
 * items are built in the order of {@link ProductionItem} and each is cut to what the
 * workforce, the stock and the yards still allow (BR-01 … BR-05). Unused workforce is lost
 * (BR-04).
 *
 * @param fighterYardsLeft     FI the yards could still build, counting yards built now (BR-03)
 * @param transporterYardsLeft TR the yards could still build, counting yards built now (BR-03)
 */
public record ProductionPlan(Production ordered, Production built, int workforceLeft, int fuelLeft, int oreLeft,
                             int rareLeft, int fighterYardsLeft, int transporterYardsLeft, int pduAfter,
                             int homeDefense) implements Serializable {

    public static ProductionPlan of(PlanetStock stock, Production ordered) {
        int workforce = stock.workforce();
        int fuel = stock.fuel();
        int ore = stock.ore();
        int rare = stock.rare();
        int fighterYards = stock.fighterYards();
        int transporterYards = stock.transporterYards();
        Production built = Production.NONE;
        for (ProductionItem item : ProductionItem.values()) {
            int amount = Math.max(0, ordered.get(item));
            amount = Math.min(amount, workforce / item.workforce());
            if (item.fuel() > 0) {
                amount = Math.min(amount, fuel / item.fuel());
                amount = Math.min(amount, ore / item.ore());
                amount = Math.min(amount, rare / item.rare());
            }
            if (item == ProductionItem.FI) {
                amount = Math.min(amount, fighterYards);
                fighterYards -= amount;
            } else if (item == ProductionItem.TR) {
                amount = Math.min(amount, transporterYards);
                transporterYards -= amount;
            }
            workforce -= amount * item.workforce();
            fuel -= amount * item.fuel();
            ore -= amount * item.ore();
            rare -= amount * item.rare();
            if (item == ProductionItem.FY) {
                fighterYards += amount; // yards built this turn are counted (BR-03)
            } else if (item == ProductionItem.TY) {
                transporterYards += amount;
            }
            built = built.with(item, amount);
        }
        return new ProductionPlan(ordered, built, workforce, fuel, ore, rare, fighterYards, transporterYards,
                stock.pdu() + built.get(ProductionItem.PDU), stock.homeDefense());
    }

    /** AF-1 */
    public boolean overBudget() {
        return !cut().isEmpty();
    }

    /** The items that would not be built in full, in build order. */
    public List<ProductionItem> cut() {
        return Arrays.stream(ProductionItem.values()).filter(i -> built.get(i) < ordered.get(i)).toList();
    }

    /** "2 FI, 1 TR": what would not be built. */
    public String describeCut() {
        return String.join(", ", cut().stream().map(i -> (ordered.get(i) - built.get(i)) + " " + i.label()).toList());
    }

    /** Main Flow step 4: the planet could revolt (UC-021 step 6). */
    public boolean belowHomeDefense() {
        return pduAfter < homeDefense;
    }
}
