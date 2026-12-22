package com.nassoman.aoe.report;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.report.GnpEntry;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.report.GnpEntryRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The GNP table of a turn (UC-023 Main Flow steps 2–3, rulebook §4.5): twelve category
 * values per empire, the rank in each (most = 1, ties share a rank), GNP = average rank,
 * and the position by GNP (lowest first, ties share). Runs inside the caller's transaction.
 */
@Component
public class GnpTable {

    static final int CATEGORIES = 12;

    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final PlanetTurnStateRepository planetStates;
    private final FleetRepository fleets;
    private final GnpEntryRepository entries;

    GnpTable(EmpireRepository empires, EmpireTurnStateRepository empireStates, PlanetTurnStateRepository planetStates,
             FleetRepository fleets, GnpEntryRepository entries) {
        this.empires = empires;
        this.empireStates = empireStates;
        this.planetStates = planetStates;
        this.fleets = fleets;
        this.entries = entries;
    }

    /** Computes and stores the GNP entries of every empire that has a state in this turn. */
    public List<GnpEntry> compute(Game game, GameTurn turn) {
        List<PlanetTurnState> planets = planetStates.findByTurnOrderByPlanetNumber(turn);
        List<Fleet> allFleets = fleets.findByTurn(turn);
        List<GnpEntry> table = new ArrayList<>();
        for (Empire empire : empires.findByGameOrderByPlayerNumber(game)) {
            EmpireTurnState state = empireStates.findByEmpireAndTurn(empire, turn).orElse(null);
            if (state == null) {
                continue; // not in the game in this turn
            }
            List<PlanetTurnState> own = planets.stream().filter(p -> isOwner(empire, p.getOwner())).toList();
            List<Fleet> ownFleets = allFleets.stream().filter(f -> isOwner(empire, f.getOwner())).toList();
            GnpEntry entry = new GnpEntry();
            entry.setGame(game);
            entry.setTurn(turn);
            entry.setEmpire(empire);
            entry.setPlanets(own.size());
            entry.setFuelPlants(sum(own, PlanetTurnState::getFuelPlants));
            entry.setOrePlants(sum(own, PlanetTurnState::getOrePlants));
            entry.setRarePlants(sum(own, PlanetTurnState::getRarePlants));
            entry.setFighterYards(sum(own, PlanetTurnState::getFighterYards));
            entry.setTransporterYards(sum(own, PlanetTurnState::getTransporterYards));
            entry.setPdu(sum(own, PlanetTurnState::getPdu));
            entry.setStockPiles(sum(own, p -> p.getFuel() + p.getOre() + p.getRare()));
            entry.setFighters(sum(ownFleets, Fleet::getFighters));
            entry.setTransporters(sum(ownFleets, Fleet::getTransporters));
            entry.setGip(sum(own, PlanetTurnState::getGip));
            entry.setPoliticalPoints(state.getPoliticalPoints());
            table.add(entry);
        }

        rank(table, GnpEntry::getPlanets, GnpEntry::setRankPlanets);
        rank(table, GnpEntry::getFuelPlants, GnpEntry::setRankFuelPlants);
        rank(table, GnpEntry::getOrePlants, GnpEntry::setRankOrePlants);
        rank(table, GnpEntry::getRarePlants, GnpEntry::setRankRarePlants);
        rank(table, GnpEntry::getFighterYards, GnpEntry::setRankFighterYards);
        rank(table, GnpEntry::getTransporterYards, GnpEntry::setRankTransporterYards);
        rank(table, GnpEntry::getPdu, GnpEntry::setRankPdu);
        rank(table, GnpEntry::getStockPiles, GnpEntry::setRankStockPiles);
        rank(table, GnpEntry::getFighters, GnpEntry::setRankFighters);
        rank(table, GnpEntry::getTransporters, GnpEntry::setRankTransporters);
        rank(table, GnpEntry::getGip, GnpEntry::setRankGip);
        rank(table, GnpEntry::getPoliticalPoints, GnpEntry::setRankPoliticalPoints);

        for (GnpEntry entry : table) {
            int ranks = entry.getRankPlanets() + entry.getRankFuelPlants() + entry.getRankOrePlants()
                    + entry.getRankRarePlants() + entry.getRankFighterYards() + entry.getRankTransporterYards()
                    + entry.getRankPdu() + entry.getRankStockPiles() + entry.getRankFighters()
                    + entry.getRankTransporters() + entry.getRankGip() + entry.getRankPoliticalPoints();
            entry.setGnp(BigDecimal.valueOf(ranks).divide(BigDecimal.valueOf(CATEGORIES), 4, RoundingMode.HALF_UP));
        }
        for (GnpEntry entry : table) {
            entry.setGnpPosition(1 + (int) table.stream().filter(o -> o.getGnp().compareTo(entry.getGnp()) < 0).count());
        }
        return entries.saveAll(table);
    }

    private static boolean isOwner(Empire empire, Empire owner) {
        return owner != null && owner.getId().equals(empire.getId());
    }

    private static <T> int sum(List<T> items, ToIntFunction<T> value) {
        return items.stream().mapToInt(value).sum();
    }

    /** Most = 1; empires with the same value share the rank (1, 1, 3, …). */
    private static void rank(List<GnpEntry> table, ToIntFunction<GnpEntry> value, RankSetter setter) {
        for (GnpEntry entry : table) {
            int mine = value.applyAsInt(entry);
            setter.set(entry, 1 + (int) table.stream().filter(o -> value.applyAsInt(o) > mine).count());
        }
    }

    @FunctionalInterface
    private interface RankSetter {
        void set(GnpEntry entry, int rank);
    }
}
