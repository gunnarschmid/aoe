package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.orders.ProductionOrder;

import java.io.Serializable;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Quantities per {@link ProductionItem}, as ordered or as built (UC-013).
 */
public final class Production implements Serializable {

    public static final Production NONE = new Production(new EnumMap<>(ProductionItem.class));

    private final EnumMap<ProductionItem, Integer> amounts;

    private Production(Map<ProductionItem, Integer> amounts) {
        this.amounts = new EnumMap<>(ProductionItem.class);
        amounts.forEach((item, amount) -> {
            if (amount != 0) {
                this.amounts.put(item, amount);
            }
        });
    }

    public static Production of(Map<ProductionItem, Integer> amounts) {
        return amounts.isEmpty() ? NONE : new Production(amounts);
    }

    /** The ordered amounts of a stored order, also used by the evaluation (UC-021 step 5). */
    public static Production of(ProductionOrder o) {
        return of(o.getPdu(), o.getFuelPlants(), o.getOrePlants(), o.getRarePlants(), o.getFighterYards(),
                o.getTransporterYards(), o.getFighters(), o.getTransporters());
    }

    /** In the order of {@link ProductionItem}: PDU, FP, OP, RP, FY, TY, FI, TR. */
    public static Production of(int... amounts) {
        EnumMap<ProductionItem, Integer> map = new EnumMap<>(ProductionItem.class);
        for (int i = 0; i < amounts.length; i++) {
            map.put(ProductionItem.values()[i], amounts[i]);
        }
        return new Production(map);
    }

    public int get(ProductionItem item) {
        return amounts.getOrDefault(item, 0);
    }

    public Production with(ProductionItem item, int amount) {
        EnumMap<ProductionItem, Integer> copy = new EnumMap<>(amounts);
        copy.put(item, amount);
        return new Production(copy);
    }

    public boolean isEmpty() {
        return amounts.isEmpty();
    }

    /** BR-08 */
    public boolean hasNegative() {
        return amounts.values().stream().anyMatch(a -> a < 0);
    }

    /** "2 PDU · 1 FY · 3 FI" */
    public String describe() {
        return amounts.entrySet().stream().map(e -> e.getValue() + " " + e.getKey().label())
                .collect(Collectors.joining(" · "));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Production p && p.amounts.equals(amounts);
    }

    @Override
    public int hashCode() {
        return amounts.hashCode();
    }

    @Override
    public String toString() {
        return isEmpty() ? "nothing" : describe();
    }
}
