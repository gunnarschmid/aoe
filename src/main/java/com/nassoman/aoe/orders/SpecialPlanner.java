package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.PoliticalPointsOrder;
import com.nassoman.aoe.model.orders.RenameOrder;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** The Special orders section of an empire in a turn (UC-017), from the end of the previous turn. */
@Component
class SpecialPlanner {

    private final GameTurnRepository turns;
    private final EmpireTurnStateRepository empireStates;
    private final PlanetTurnStateRepository planets;

    SpecialPlanner(GameTurnRepository turns, EmpireTurnStateRepository empireStates, PlanetTurnStateRepository planets) {
        this.turns = turns;
        this.empireStates = empireStates;
        this.planets = planets;
    }

    SpecialOrders of(Empire empire, GameTurn turn, Optional<OrderSheet> sheet) {
        Optional<GameTurn> previous = turns.findByGameAndTurnNumber(empire.getGame(), turn.getTurnNumber() - 1);
        Optional<EmpireTurnState> state = previous.flatMap(p -> empireStates.findByEmpireAndTurn(empire, p));
        if (state.isEmpty()) {
            return SpecialOrders.NONE;
        }
        List<PlanetChoice> choices = planets.findByTurnOrderByPlanetNumber(previous.get()).stream()
                .map(p -> new PlanetChoice(p.getPlanetNumber(), p.getName(), owns(empire, p))).toList();
        List<RenameOrder> renames = sheet.map(OrderSheet::getRenameOrders).orElse(List.of());
        List<PlanetRename> planetRenames = renames.stream().filter(r -> r.getTarget() == RenameTarget.PLANET)
                .sorted(Comparator.comparing(RenameOrder::getPlanetNumber))
                .map(r -> {
                    PlanetChoice planet = choices.stream().filter(c -> c.number() == r.getPlanetNumber()).findFirst().orElseThrow();
                    return new PlanetRename(planet.number(), planet.name(), r.getNewName(), planet.own());
                }).toList();
        List<PointsItem> spending = sheet.map(OrderSheet::getPoliticalPointsOrders).orElse(List.of()).stream()
                .sorted(Comparator.comparing(PoliticalPointsOrder::getId))
                .map(o -> new PointsItem(o.getId(), o.getAction(), o.getPlanetNumber(),
                        o.getPlanetNumber() == null ? null : choices.stream().filter(c -> c.number() == o.getPlanetNumber())
                                .map(PlanetChoice::name).findFirst().orElse(""), o.getPoints()))
                .toList();
        return new SpecialOrders(state.get().getHomePlanetNumber(),
                sheet.map(OrderSheet::getHomePlanetOrder).map(h -> h.getPlanetNumber()).orElse(null), choices,
                state.get().getRulerName(), state.get().getEmpireName(), name(renames, RenameTarget.RULER),
                name(renames, RenameTarget.EMPIRE), planetRenames, state.get().getPoliticalPoints(), spending);
    }

    private static String name(List<RenameOrder> renames, RenameTarget target) {
        return renames.stream().filter(r -> r.getTarget() == target).map(RenameOrder::getNewName).findFirst().orElse(null);
    }

    private static boolean owns(Empire empire, PlanetTurnState planet) {
        return planet.getOwner() != null && Objects.equals(planet.getOwner().getId(), empire.getId());
    }
}
