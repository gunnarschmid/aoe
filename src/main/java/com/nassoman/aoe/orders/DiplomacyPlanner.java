package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PoliticalRelation;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.RelationOrder;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PoliticalRelationRepository;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The Diplomacy section of an empire in a turn (UC-016): every other empire still in the game
 * with the relations at the end of the previous turn. Self and the neutrals are never listed
 * (AF-2).
 */
@Component
class DiplomacyPlanner {

    private final GameTurnRepository turns;
    private final PoliticalRelationRepository relations;
    private final EmpireTurnStateRepository empireStates;

    DiplomacyPlanner(GameTurnRepository turns, PoliticalRelationRepository relations,
                     EmpireTurnStateRepository empireStates) {
        this.turns = turns;
        this.relations = relations;
        this.empireStates = empireStates;
    }

    List<DiplomacyRow> of(Empire empire, GameTurn turn, Optional<OrderSheet> sheet) {
        Optional<GameTurn> previous = turns.findByGameAndTurnNumber(empire.getGame(), turn.getTurnNumber() - 1);
        if (previous.isEmpty()) {
            return List.of();
        }
        Map<Long, Integer> towardsMe = new HashMap<>();
        for (PoliticalRelation r : relations.findByTurn(previous.get())) {
            if (r.getToEmpire().getId().equals(empire.getId())) {
                towardsMe.put(r.getFromEmpire().getId(), r.getDeclaredValue());
            }
        }
        Map<Long, String> rulers = new HashMap<>();
        for (EmpireTurnState state : empireStates.findByTurn(previous.get())) {
            rulers.put(state.getEmpire().getId(), state.getRulerName());
        }
        Map<Long, Integer> ordered = new HashMap<>();
        sheet.stream().flatMap(s -> s.getRelationOrders().stream())
                .forEach(o -> ordered.put(o.getTargetEmpire().getId(), o.getNewValue()));
        return relations.findByTurnAndFromEmpire(previous.get(), empire).stream()
                .filter(r -> !r.getToEmpire().getId().equals(empire.getId()))
                .map(r -> {
                    Empire other = r.getToEmpire();
                    int declared = r.getDeclaredValue();
                    return new DiplomacyRow(other.getPlayerNumber(),
                            rulers.getOrDefault(other.getId(), Texts.t("orders.ruler", other.getPlayerNumber())), declared,
                            Math.min(declared, towardsMe.getOrDefault(other.getId(), 1)), ordered.get(other.getId()));
                })
                .sorted(Comparator.comparingInt(DiplomacyRow::playerNumber)).toList();
    }

    static Optional<RelationOrder> order(OrderSheet sheet, Empire target) {
        return sheet.getRelationOrders().stream().filter(o -> o.getTargetEmpire().getId().equals(target.getId())).findFirst();
    }
}
