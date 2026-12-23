package com.nassoman.aoe.orders;

/**
 * What a planet can build, in the order the evaluation builds and cuts it (UC-013 BR-05),
 * with its cost per unit (BR-01, BR-02).
 */
public enum ProductionItem {
    PDU("PDU", "Planetary defence units", 15, 0, 0, 0),
    FP("FP", "Fuel plants", 5, 0, 0, 0),
    OP("OP", "Ore plants", 4, 0, 0, 0),
    RP("RP", "Rare-element plants", 10, 0, 0, 0),
    FY("FY", "Fighter yards", 15, 0, 0, 0),
    TY("TY", "Transporter yards", 20, 0, 0, 0),
    FI("FI", "Fighters", 10, 1, 1, 3),
    TR("TR", "Transporters", 20, 2, 3, 1);

    private final String label;
    private final String description;
    private final int workforce;
    private final int fuel;
    private final int ore;
    private final int rare;

    ProductionItem(String label, String description, int workforce, int fuel, int ore, int rare) {
        this.label = label;
        this.description = description;
        this.workforce = workforce;
        this.fuel = fuel;
        this.ore = ore;
        this.rare = rare;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    public int workforce() {
        return workforce;
    }

    public int fuel() {
        return fuel;
    }

    public int ore() {
        return ore;
    }

    public int rare() {
        return rare;
    }

    /** "10 A, 1 FUEL, 1 ORE, 3 RARE" */
    public String cost() {
        StringBuilder cost = new StringBuilder(workforce + " A");
        if (fuel > 0) {
            cost.append(", ").append(fuel).append(" FUEL, ").append(ore).append(" ORE, ").append(rare).append(" RARE");
        }
        return cost.toString();
    }
}
