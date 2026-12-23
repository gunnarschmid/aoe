package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.ProductionOrder;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * The planets an empire can give production orders for in a turn: those it owned at the end
 * of the previous turn, with their state then (UC-013 Main Flow step 1). Ownership changes
 * only during evaluation (AF-2).
 */
@Component
class ProductionPlanets {

    private final GameTurnRepository turns;
    private final PlanetTurnStateRepository planets;

    ProductionPlanets(GameTurnRepository turns, PlanetTurnStateRepository planets) {
        this.turns = turns;
        this.planets = planets;
    }

    List<ProductionPlanet> of(Empire empire, GameTurn turn, Optional<OrderSheet> sheet) {
        return owned(empire, turn).stream().map(p -> new ProductionPlanet(p.getPlanetNumber(), p.getName(), stock(p),
                ProductionPlan.of(stock(p), ordered(sheet, p.getPlanetNumber())))).toList();
    }

    List<PlanetTurnState> owned(Empire empire, GameTurn turn) {
        return turns.findByGameAndTurnNumber(empire.getGame(), turn.getTurnNumber() - 1)
                .map(previous -> planets.findByTurnAndOwnerOrderByPlanetNumber(previous, empire))
                .orElse(List.of());
    }

    /** BR-06 (goods loaded for cargo this turn) comes with UC-015. */
    private static PlanetStock stock(PlanetTurnState p) {
        return new PlanetStock(p.getWorkforce(), p.getFuel(), p.getOre(), p.getRare(), p.getFighterYards(),
                p.getTransporterYards(), p.getPdu(), p.getHomeDefense());
    }

    static Production ordered(Optional<OrderSheet> sheet, int planetNumber) {
        return sheet.stream().flatMap(s -> s.getProductionOrders().stream())
                .filter(o -> o.getPlanetNumber() == planetNumber).findFirst()
                .map(ProductionPlanets::production).orElse(Production.NONE);
    }

    static Production production(ProductionOrder o) {
        return Production.of(o.getPdu(), o.getFuelPlants(), o.getOrePlants(), o.getRarePlants(), o.getFighterYards(),
                o.getTransporterYards(), o.getFighters(), o.getTransporters());
    }

    static void apply(ProductionOrder o, Production p) {
        o.setPdu(p.get(ProductionItem.PDU));
        o.setFuelPlants(p.get(ProductionItem.FP));
        o.setOrePlants(p.get(ProductionItem.OP));
        o.setRarePlants(p.get(ProductionItem.RP));
        o.setFighterYards(p.get(ProductionItem.FY));
        o.setTransporterYards(p.get(ProductionItem.TY));
        o.setFighters(p.get(ProductionItem.FI));
        o.setTransporters(p.get(ProductionItem.TR));
    }
}
