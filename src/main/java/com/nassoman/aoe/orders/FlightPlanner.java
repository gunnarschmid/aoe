package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.galaxy.PlanetDistance;
import com.nassoman.aoe.model.orders.FlightOrder;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.repository.galaxy.PlanetDistanceRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The ships an empire can give flight orders to in a turn: its fleets in orbit ("I") at the
 * end of the previous turn, over own and foreign planets (UC-014 Main Flow step 1, BR-01).
 * Ships in transit are not listed, and ships built this turn do not exist yet.
 */
@Component
class FlightPlanner {

    private final GameTurnRepository turns;
    private final FleetRepository fleets;
    private final PlanetTurnStateRepository planets;
    private final PlanetDistanceRepository distances;
    private final CargoPlanner cargo;

    FlightPlanner(GameTurnRepository turns, FleetRepository fleets, PlanetTurnStateRepository planets,
                  PlanetDistanceRepository distances, CargoPlanner cargo) {
        this.cargo = cargo;
        this.turns = turns;
        this.fleets = fleets;
        this.planets = planets;
        this.distances = distances;
    }

    Flights of(Empire empire, GameTurn turn, Optional<OrderSheet> sheet) {
        return of(empire, turn, sheet, cargo.of(empire, turn, sheet));
    }

    /** Cargo is loaded first (UC-015 BR-04, UC-021 step 3): its TR are not left for flights. */
    Flights of(Empire empire, GameTurn turn, Optional<OrderSheet> sheet, CargoPlan loading) {
        Optional<GameTurn> previous = turns.findByGameAndTurnNumber(empire.getGame(), turn.getTurnNumber() - 1);
        if (previous.isEmpty()) {
            return Flights.NONE;
        }
        Map<Integer, String> names = planets.findByTurnOrderByPlanetNumber(previous.get()).stream()
                .collect(Collectors.toMap(PlanetTurnState::getPlanetNumber, PlanetTurnState::getName));
        List<FlightOrder> orders = sheet.map(OrderSheet::getFlightOrders).orElse(List.of());

        Map<Integer, int[]> inOrbit = new TreeMap<>();
        for (Fleet fleet : fleets.findByTurnAndOwner(previous.get(), empire)) {
            if (fleet.getTurnsRemaining() == 0) {
                int[] ships = inOrbit.computeIfAbsent(fleet.getDestinationPlanet(), p -> new int[2]);
                ships[0] += fleet.getFighters();
                ships[1] += fleet.getTransporters();
            }
        }
        Map<Integer, Map<Integer, Integer>> routes = inOrbit.keySet().stream().collect(Collectors.toMap(
                Function.identity(), origin -> distances.findByKeyFromPlanetOrderByKeyToPlanet(origin).stream()
                        .collect(Collectors.toMap(PlanetDistance::getToPlanet, PlanetDistance::getDistance))));

        List<FlightOrbit> orbits = inOrbit.entrySet().stream().map(e -> {
            int origin = e.getKey();
            List<FlightOrder> from = orders.stream().filter(o -> o.getOriginPlanet() == origin).toList();
            List<FlightDestination> destinations = routes.get(origin).entrySet().stream()
                    .filter(r -> r.getKey() != origin)
                    .map(r -> new FlightDestination(r.getKey(), names.get(r.getKey()), r.getValue()))
                    .sorted(Comparator.comparingInt(FlightDestination::planet)).toList();
            return new FlightOrbit(origin, names.get(origin), e.getValue()[0], e.getValue()[1],
                    e.getValue()[0] - from.stream().mapToInt(FlightOrder::getFighters).sum(),
                    Math.max(0, e.getValue()[1] - loading.transportersUsed(origin)
                            - from.stream().mapToInt(FlightOrder::getTransporters).sum()), destinations);
        }).toList();

        List<FlightItem> items = orders.stream().sorted(Comparator.comparing(FlightOrder::getId)).map(o -> {
            int distance = Optional.ofNullable(routes.get(o.getOriginPlanet()))
                    .map(r -> r.get(o.getDestinationPlanet())).orElse(0);
            return new FlightItem(o.getId(), o.getOriginPlanet(), names.get(o.getOriginPlanet()),
                    o.getDestinationPlanet(), names.get(o.getDestinationPlanet()), o.getFighters(), o.getTransporters(),
                    distance, turn.getTurnNumber() + distance);
        }).toList();
        return new Flights(orbits, items);
    }
}
