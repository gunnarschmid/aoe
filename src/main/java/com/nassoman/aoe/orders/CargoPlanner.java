package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.galaxy.PlanetDistance;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.orders.CargoOrder;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.repository.galaxy.CargoTypeRepository;
import com.nassoman.aoe.repository.galaxy.PlanetDistanceRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The Cargo section of an empire in a turn (UC-015), from the state at the end of the
 * previous turn: cargo is loaded before anything else moves (UC-021 step 3).
 */
@Component
class CargoPlanner {

    private final GameTurnRepository turns;
    private final FleetRepository fleets;
    private final PlanetTurnStateRepository planets;
    private final PlanetDistanceRepository distances;
    private final CargoTypeRepository types;

    CargoPlanner(GameTurnRepository turns, FleetRepository fleets, PlanetTurnStateRepository planets,
                 PlanetDistanceRepository distances, CargoTypeRepository types) {
        this.turns = turns;
        this.fleets = fleets;
        this.planets = planets;
        this.distances = distances;
        this.types = types;
    }

    CargoPlan of(Empire empire, GameTurn turn, Optional<OrderSheet> sheet) {
        Optional<GameTurn> previous = turns.findByGameAndTurnNumber(empire.getGame(), turn.getTurnNumber() - 1);
        if (previous.isEmpty()) {
            return CargoPlan.none(turn.getTurnNumber());
        }
        Map<Integer, int[]> inOrbit = new TreeMap<>();
        for (Fleet fleet : fleets.findByTurnAndOwner(previous.get(), empire)) {
            if (fleet.getTurnsRemaining() == 0) {
                int[] ships = inOrbit.computeIfAbsent(fleet.getDestinationPlanet(), p -> new int[2]);
                ships[0] += fleet.getFighters();
                ships[1] += fleet.getTransporters();
            }
        }
        Map<Integer, CargoPlanet> targets = new LinkedHashMap<>();
        List<PlanetTurnState> all = planets.findByTurnOrderByPlanetNumber(previous.get());
        for (PlanetTurnState p : all) {
            boolean own = p.getOwner() != null && Objects.equals(p.getOwner().getId(), empire.getId());
            boolean fighters = inOrbit.getOrDefault(p.getPlanetNumber(), new int[2])[0] > 0;
            targets.put(p.getPlanetNumber(), new CargoPlanet(p.getPlanetNumber(), p.getName(), own, fighters,
                    own ? CargoLoading.goods(p) : Map.of()));
        }
        List<CargoOrigin> origins = all.stream()
                .filter(p -> targets.get(p.getPlanetNumber()).own())
                .filter(p -> {
                    int[] ships = inOrbit.getOrDefault(p.getPlanetNumber(), new int[2]);
                    return ships[0] > 0 && ships[1] > 0; // Main Flow step 1, AF-2
                })
                .map(p -> new CargoOrigin(p.getPlanetNumber(), p.getName(), inOrbit.get(p.getPlanetNumber())[0],
                        inOrbit.get(p.getPlanetNumber())[1], p.getHomeDefense(), CargoLoading.goods(p),
                        distances.findByKeyFromPlanetOrderByKeyToPlanet(p.getPlanetNumber()).stream()
                                .filter(d -> d.getToPlanet() != p.getPlanetNumber())
                                .map(d -> destination(d, targets)).toList()))
                .toList();
        List<CargoKind> kinds = types.findAll().stream()
                .map(t -> new CargoKind(t.getCode(), t.getGood(), t.getQuantityPerShip()))
                .sorted(Comparator.comparing(CargoKind::code)).toList();
        List<CargoRequest> requests = sheet.stream().flatMap(s -> s.getCargoOrders().stream())
                .sorted(Comparator.comparing(CargoOrder::getId))
                .map(o -> new CargoRequest(o.getId(), o.getOriginPlanet(), o.getCargoType().getCode(), o.getShipCount(),
                        o.getDestinationPlanet()))
                .toList();
        return CargoPlan.of(turn.getTurnNumber(), origins, kinds, Map.copyOf(targets), requests);
    }

    private static FlightDestination destination(PlanetDistance d, Map<Integer, CargoPlanet> targets) {
        return new FlightDestination(d.getToPlanet(), targets.get(d.getToPlanet()).name(), d.getDistance());
    }
}
