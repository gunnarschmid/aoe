package com.nassoman.aoe.orders;

import com.nassoman.aoe.evaluation.Economy;
import com.nassoman.aoe.model.galaxy.CargoGood;
import com.nassoman.aoe.model.game.PlanetTurnState;

import java.util.EnumMap;
import java.util.Map;

/**
 * The loading rules of UC-015, shared by the order sheet and the evaluation (UC-021 step 3):
 * whole ships only, one TR per ship (BR-01, BR-02), and where each good is kept on a planet.
 */
public final class CargoLoading {

    private CargoLoading() {
    }

    /** BR-02, AF-1: how many of the ordered ships are loaded; never a partly loaded ship. */
    public static int ships(int ordered, int transporters, int available, int perShip) {
        return Math.max(0, Math.min(ordered, Math.min(transporters, available / perShip)));
    }

    public static int amount(PlanetTurnState planet, CargoGood good) {
        return switch (good) {
            case WORKFORCE -> planet.getWorkforce();
            case PDU -> planet.getPdu();
            case FP -> planet.getFuelPlants();
            case OP -> planet.getOrePlants();
            case RP -> planet.getRarePlants();
            case FUEL -> planet.getFuel();
            case ORE -> planet.getOre();
            case RARE -> planet.getRare();
            case FY -> planet.getFighterYards();
            case TY -> planet.getTransporterYards();
        };
    }

    public static void setAmount(PlanetTurnState planet, CargoGood good, int amount) {
        switch (good) {
            case WORKFORCE -> planet.setWorkforce(amount);
            case PDU -> planet.setPdu(amount);
            case FP -> planet.setFuelPlants(amount);
            case OP -> planet.setOrePlants(amount);
            case RP -> planet.setRarePlants(amount);
            case FUEL -> planet.setFuel(amount);
            case ORE -> planet.setOre(amount);
            case RARE -> planet.setRare(amount);
            case FY -> planet.setFighterYards(amount);
            case TY -> planet.setTransporterYards(amount);
        }
    }

    /** All goods of a planet, as a copy the order sheet may count down. */
    static EnumMap<CargoGood, Integer> goods(PlanetTurnState planet) {
        EnumMap<CargoGood, Integer> goods = new EnumMap<>(CargoGood.class);
        for (CargoGood good : CargoGood.values()) {
            goods.put(good, amount(planet, good));
        }
        return goods;
    }

    /** FUEL, ORE and RARE are capped by storage on unloading (BR-08). */
    public static boolean stored(CargoGood good) {
        return good == CargoGood.FUEL || good == CargoGood.ORE || good == CargoGood.RARE;
    }

    /** The plants whose number sets the storage of a stored good (10 per plant). */
    public static CargoGood plantsFor(CargoGood good) {
        return switch (good) {
            case FUEL -> CargoGood.FP;
            case ORE -> CargoGood.OP;
            case RARE -> CargoGood.RP;
            default -> throw new IllegalArgumentException(good + " has no storage");
        };
    }

    /** The short name of a good as the rulebook writes it: A for workforce. */
    public static String unit(CargoGood good) {
        return good == CargoGood.WORKFORCE ? "A" : good.name();
    }

    static int freeStorage(Map<CargoGood, Integer> goods, CargoGood good) {
        return Math.max(0, goods.get(plantsFor(good)) * Economy.STORAGE_PER_PLANT - goods.get(good));
    }
}
