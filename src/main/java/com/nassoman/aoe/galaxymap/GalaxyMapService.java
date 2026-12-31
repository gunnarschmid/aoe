package com.nassoman.aoe.galaxymap;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.galaxy.PlanetDistance;
import com.nassoman.aoe.model.galaxy.PlanetTemplate;
import com.nassoman.aoe.model.game.CargoShipment;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.report.CombatParticipant;
import com.nassoman.aoe.model.report.CombatReport;
import com.nassoman.aoe.model.report.SpyReport;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.report.TurnReportService;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.galaxy.PlanetDistanceRepository;
import com.nassoman.aoe.repository.galaxy.PlanetTemplateRepository;
import com.nassoman.aoe.repository.game.CargoShipmentRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.game.PoliticalRelationRepository;
import com.nassoman.aoe.repository.report.CombatReportRepository;
import com.nassoman.aoe.repository.report.SpyReportRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Builds the galaxy map of a turn (UC-035). A player's map comes only from the start position
 * and the player's own reports (BR-01); the game master and the final state of an ended game see
 * the true state (BR-08, AF-3). Read-only: nothing is changed (Postconditions).
 */
@Service
public class GalaxyMapService {

    /** Text keys of where a planet's details come from (UC-036: shown in the reader's language). */
    static final String YOUR_PLANET = "map.source.yourPlanet";
    static final String SPY_REPORT = "map.source.spyReport";
    static final String COMBAT_REPORT = "map.source.combatReport";
    static final String GAME_STATE = "map.source.gameState";
    /** The English news body is parsed (UC-036: it is stored in English whatever the readers' languages). */
    private static final String FALLS_TO = " falls to ";
    private static final String REVOLUTION_ON = "Revolution on ";
    private static final String BREAKS_AWAY = "! The planet breaks away from ";

    /** AF-5: what the game master's map page may show. */
    public enum GameMasterAccess {
        /** AF-1: not this game's game master, or no such game. */
        NONE,
        /** AF-5: the game has not started yet. */
        NOT_STARTED,
        ALLOWED
    }

    private final GameRepository games;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final PlanetTurnStateRepository planetStates;
    private final PoliticalRelationRepository relations;
    private final FleetRepository fleets;
    private final CargoShipmentRepository cargo;
    private final CombatReportRepository combats;
    private final SpyReportRepository spies;
    private final NewsItemRepository news;
    private final PlanetTemplateRepository templates;
    private final PlanetDistanceRepository distances;
    private final AppUserRepository users;
    private volatile Map<Integer, Integer> flightTurns;

    GalaxyMapService(GameRepository games, GameTurnRepository turns, EmpireRepository empires,
                     EmpireTurnStateRepository empireStates, PlanetTurnStateRepository planetStates,
                     PoliticalRelationRepository relations, FleetRepository fleets, CargoShipmentRepository cargo,
                     CombatReportRepository combats, SpyReportRepository spies, NewsItemRepository news,
                     PlanetTemplateRepository templates, PlanetDistanceRepository distances, AppUserRepository users) {
        this.games = games;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.planetStates = planetStates;
        this.relations = relations;
        this.fleets = fleets;
        this.cargo = cargo;
        this.combats = combats;
        this.spies = spies;
        this.news = news;
        this.templates = templates;
        this.distances = distances;
        this.users = users;
    }

    /**
     * Main Flow steps 1–4 for a player. Empty when the user has no empire in the game or the turn
     * is not evaluated (AF-1), and for turns the empire was no longer in the game (AF-2).
     *
     * @param turnNumber the selected turn, or null for the latest one
     * @param finalState AF-3: the true state, honoured only on the final turn of an ended game
     */
    @Transactional(readOnly = true)
    public Optional<GalaxyMap> forPlayer(int gameNumber, String username, Integer turnNumber, boolean finalState) {
        Optional<Game> game = games.findByGameNumber(gameNumber);
        Optional<AppUser> user = username == null ? Optional.empty()
                : users.findByUsernameKey(AppUser.usernameKey(username));
        Optional<Empire> mine = game.flatMap(g -> user.flatMap(u -> empires.findByGameAndUser(g, u)));
        if (mine.isEmpty()) {
            return Optional.empty();
        }
        Empire me = mine.get();
        List<GameTurn> evaluated = evaluated(game.get());
        List<GameTurn> active = active(me, evaluated);
        if (active.isEmpty()) {
            return Optional.empty();
        }
        GameTurn latest = me.getStatus() == EmpireStatus.ACTIVE ? evaluated.getLast() : active.getLast();
        Optional<GameTurn> selected = turnNumber == null ? Optional.of(latest)
                : active.stream().filter(t -> t.getTurnNumber() == turnNumber).findFirst(); // AF-2
        return selected.map(turn -> {
            boolean finalTurn = isFinalTurn(game.get(), turn, evaluated);
            if (finalTurn && finalState) {
                return trueState(game.get(), turn, evaluated, me.getPlayerNumber(), true);
            }
            return knowledge(game.get(), me, turn, evaluated, finalTurn, true);
        });
    }

    /** AF-1, AF-5 */
    @Transactional(readOnly = true)
    public GameMasterAccess gameMasterAccess(int gameNumber, String username) {
        Optional<Game> game = gameMastersGame(gameNumber, username);
        if (game.isEmpty()) {
            return GameMasterAccess.NONE;
        }
        return game.get().getStatus() == GameStatus.SETUP || evaluated(game.get()).isEmpty()
                ? GameMasterAccess.NOT_STARTED : GameMasterAccess.ALLOWED;
    }

    /**
     * AF-6: the game master's map, the whole galaxy (BR-08) or as one player sees it. Empty for
     * anyone else, before the start, for a turn that is not evaluated and for a player whose
     * empire was not in the game in that turn.
     *
     * @param asPlayer the player whose map to show, or null for the whole galaxy
     */
    @Transactional(readOnly = true)
    public Optional<GalaxyMap> forGameMaster(int gameNumber, String username, Integer turnNumber, Integer asPlayer) {
        Optional<Game> game = gameMastersGame(gameNumber, username);
        if (game.isEmpty()) {
            return Optional.empty();
        }
        List<GameTurn> evaluated = evaluated(game.get());
        if (evaluated.isEmpty()) {
            return Optional.empty();
        }
        Optional<GameTurn> selected = turnNumber == null ? Optional.of(evaluated.getLast())
                : evaluated.stream().filter(t -> t.getTurnNumber() == turnNumber).findFirst();
        if (selected.isEmpty()) {
            return Optional.empty();
        }
        GameTurn turn = selected.get();
        if (asPlayer == null) {
            return Optional.of(trueState(game.get(), turn, evaluated, 0, false));
        }
        return empires.findByGameOrderByPlayerNumber(game.get()).stream()
                .filter(e -> e.getPlayerNumber() == asPlayer)
                .filter(e -> empireStates.findByEmpireAndTurn(e, turn).isPresent())
                .findFirst()
                .map(e -> knowledge(game.get(), e, turn, evaluated, false, false));
    }

    // --- Access ------------------------------------------------------------------------------

    private Optional<Game> gameMastersGame(int gameNumber, String username) {
        return games.findByGameNumber(gameNumber)
                .filter(g -> username != null && g.getGameMaster().getUsernameKey().equals(AppUser.usernameKey(username)));
    }

    private List<GameTurn> evaluated(Game game) {
        return turns.findByGameOrderByTurnNumber(game).stream()
                .filter(t -> t.getStatus() == TurnStatus.EVALUATED).toList();
    }

    /** The turns the empire took part in (UC-012 AF-1). */
    private List<GameTurn> active(Empire empire, List<GameTurn> evaluated) {
        return evaluated.stream().filter(t -> empireStates.findByEmpireAndTurn(empire, t).isPresent()).toList();
    }

    private static boolean isFinalTurn(Game game, GameTurn turn, List<GameTurn> evaluated) {
        return game.getStatus() == GameStatus.ENDED && turn.getTurnNumber() == evaluated.getLast().getTurnNumber();
    }

    // --- A player's knowledge (BR-01 … BR-05) ------------------------------------------------

    /** What a player believes about one planet; changed turn by turn. */
    private static final class Known {
        int owner;
        String name;
        int lastSeen;
        GalaxyMap.Details details;

        Known(int owner, String name) {
            this.owner = owner;
            this.name = name;
        }
    }

    /**
     * @param ownView true when the player looks at their own map; the game master's "as player N"
     *                shows no arrival turns (BR-13)
     */
    private GalaxyMap knowledge(Game game, Empire me, GameTurn turn, List<GameTurn> evaluated, boolean finalTurn,
                                boolean ownView) {
        Integer ordersTurn = ownView && game.getStatus() == GameStatus.ACTIVE && me.getStatus() == EmpireStatus.ACTIVE
                && turn.getTurnNumber() == evaluated.getLast().getTurnNumber() ? turn.getTurnNumber() + 1 : null;
        List<PlanetTemplate> galaxy = templates.findAllByOrderByPlanetNumber();
        Map<Integer, Known> known = new TreeMap<>();
        galaxy.forEach(p -> known.put(p.getPlanetNumber(), new Known( // AF-4: the start position of the rulebook
                p.getInitialOwnerPlayerNumber() == null ? 0 : p.getInitialOwnerPlayerNumber(), p.getDefaultName())));

        List<GameTurn> upTo = active(me, evaluated).stream().filter(t -> t.getTurnNumber() <= turn.getTurnNumber()).toList();
        for (GameTurn t : upTo) {
            learn(me, t, known);
        }

        Map<Integer, String> rulers = rulers(turn);
        List<GalaxyMap.Planet> planets = galaxy.stream().map(p -> {
            Known k = known.get(p.getPlanetNumber());
            return new GalaxyMap.Planet(p.getPlanetNumber(), k.name, p.getMapX(), p.getMapY(), k.owner, k.lastSeen,
                    k.lastSeen == turn.getTurnNumber(), k.details, fled(me, turn, p.getPlanetNumber(), rulers));
        }).toList();
        return new GalaxyMap(game.getGameNumber(), turn.getTurnNumber(), turnNumbers(me, evaluated), me.getPlayerNumber(),
                false, finalTurn, legend(game, turn, me.getPlayerNumber()), planets, knownFleets(me, turn), cargo(turn),
                travelTable(), ordersTurn);
    }

    /** Everything one turn's report of the empire told about the planets (BR-01). */
    private void learn(Empire me, GameTurn t, Map<Integer, Known> known) {
        int turn = t.getTurnNumber();
        List<PlanetTurnState> snapshot = planetStates.findByTurnOrderByPlanetNumber(t);
        Map<Integer, String> names = snapshot.stream()
                .collect(Collectors.toMap(PlanetTurnState::getPlanetNumber, PlanetTurnState::getName));

        for (SpyReport spy : spies.findByTurnAndEmpire(t, me)) { // the planet as it was in the previous turn
            PlanetTurnState seen = spy.getSnapshot();
            Known k = known.get(seen.getPlanetNumber());
            int seenIn = seen.getTurn().getTurnNumber();
            if (seenIn >= k.lastSeen) {
                k.owner = player(seen.getOwner());
                k.name = seen.getName();
                k.lastSeen = seenIn;
                k.details = details(SPY_REPORT, seen);
            }
        }

        Map<String, Integer> rulerNumbers = new HashMap<>();
        rulers(t).forEach((player, name) -> rulerNumbers.put(name.toLowerCase(Locale.ROOT), player));
        rulerNumbers.put("the neutrals", 0);
        for (NewsItem item : news.findByTurnAndReviewStatusOrderById(t, ReviewStatus.PUBLISHED)) {
            if (item.getRecipientEmpire() != null && !same(item.getRecipientEmpire(), me)) {
                continue;
            }
            ownershipNews(item, known, rulerNumbers).ifPresent(change -> {
                Known k = known.get(change[0]);
                if (turn >= k.lastSeen) {
                    k.owner = change[1];
                    k.lastSeen = turn;
                }
            });
        }

        for (CombatReport combat : combats.findByTurnOrderByPlanetNumber(t)) {
            if (!involved(me, combat)) {
                continue;
            }
            Known k = known.get(combat.getPlanetNumber());
            k.owner = player(combat.getOwnerAfter());
            k.name = names.get(combat.getPlanetNumber());
            k.lastSeen = turn;
            k.details = new GalaxyMap.Details(Texts.t(COMBAT_REPORT), turn, null, null, null, null, null, combat.getPdu(), null, null);
        }

        for (PlanetTurnState own : snapshot) {
            if (same(own.getOwner(), me)) {
                Known k = known.get(own.getPlanetNumber());
                k.owner = me.getPlayerNumber();
                k.name = own.getName();
                k.lastSeen = turn;
                k.details = details(YOUR_PLANET, own);
            }
        }
    }

    /**
     * A conquest ("Draken falls to Ruler 3.") or a revolution ("Revolution on Draken! The planet
     * breaks away from Ruler 3.") in the Galactic Media, as {planet, new owner}. Only planets the
     * player knows by that name are understood; an edited text is simply not understood.
     */
    private static Optional<int[]> ownershipNews(NewsItem item, Map<Integer, Known> known, Map<String, Integer> rulers) {
        String body = StringUtils.strip(item.getBody());
        if (body == null) {
            return Optional.empty();
        }
        String planetName;
        Integer owner;
        if (item.getCategory() == NewsCategory.OWNERSHIP_CHANGE && body.contains(FALLS_TO)) {
            int at = body.lastIndexOf(FALLS_TO);
            planetName = body.substring(0, at);
            owner = rulers.get(StringUtils.removeEnd(body.substring(at + FALLS_TO.length()), ".").strip().toLowerCase(Locale.ROOT));
        } else if (item.getCategory() == NewsCategory.REVOLUTION && body.startsWith(REVOLUTION_ON) && body.contains(BREAKS_AWAY)) {
            planetName = body.substring(REVOLUTION_ON.length(), body.lastIndexOf(BREAKS_AWAY));
            owner = 0;
        } else {
            return Optional.empty();
        }
        if (owner == null) {
            return Optional.empty();
        }
        String wanted = planetName.strip().toLowerCase(Locale.ROOT);
        Integer resolvedOwner = owner;
        return known.entrySet().stream().filter(e -> e.getValue().name.toLowerCase(Locale.ROOT).equals(wanted))
                .findFirst().map(e -> new int[] {e.getKey(), resolvedOwner});
    }

    /** Combats on own planets or with own ships (UC-012 step 8). */
    private static boolean involved(Empire me, CombatReport combat) {
        return same(combat.getOwner(), me) || combat.getParticipants().stream().anyMatch(p -> same(p.getEmpire(), me));
    }

    /** BR-05: ships that fled from a combat at this planet in this turn, for the planet's details. */
    private List<String> fled(Empire me, GameTurn turn, int planet, Map<Integer, String> rulers) {
        return combats.findByTurnAndPlanetNumber(turn, planet).filter(c -> involved(me, c)).stream()
                .flatMap(c -> c.getParticipants().stream())
                .filter(p -> p.getFledToHomePlanet() > 0)
                .map(p -> Texts.t("map.fled", label(p.getEmpire(), rulers), p.getFledToHomePlanet()))
                .toList();
    }

    /** BR-05: the fleets the player knows of in this turn; fleets of earlier turns are not kept. */
    private List<GalaxyMap.Fleet> knownFleets(Empire me, GameTurn turn) {
        List<com.nassoman.aoe.model.game.Fleet> all = fleets.findByTurn(turn);
        List<GalaxyMap.Fleet> known = new ArrayList<>();
        all.stream().filter(f -> same(f.getOwner(), me)).forEach(f -> known.add(fleet(f, GalaxyMap.Source.OWN)));

        TurnReportService.Pv pv = new TurnReportService.Pv(relations.findByTurn(turn));
        int threshold = 2 * turn.getTurnNumber() + 10; // UC-012 BR-03
        for (Empire ally : empires.findByGameOrderByPlayerNumber(me.getGame())) {
            if (same(ally, me) || pv.effective(me, ally) != 2) {
                continue;
            }
            Map<Integer, List<com.nassoman.aoe.model.game.Fleet>> byDestination = all.stream()
                    .filter(f -> same(f.getOwner(), ally))
                    .collect(Collectors.groupingBy(com.nassoman.aoe.model.game.Fleet::getDestinationPlanet));
            byDestination.values().stream()
                    .filter(list -> list.stream().mapToInt(com.nassoman.aoe.model.game.Fleet::getFighters).sum() >= threshold)
                    .flatMap(List::stream).forEach(f -> known.add(fleet(f, GalaxyMap.Source.ALLY)));
        }

        for (CombatReport combat : combats.findByTurnOrderByPlanetNumber(turn)) {
            if (!involved(me, combat)) {
                continue;
            }
            for (CombatParticipant p : combat.getParticipants()) { // the ships left in orbit after the combat
                int fighters = Math.max(0, p.getFighters() - p.getFightersLost() - p.getFledToHomePlanet());
                int transporters = Math.max(0, p.getTransporters() - p.getTransportersLost());
                if (fighters + transporters > 0) {
                    known.add(new GalaxyMap.Fleet(player(p.getEmpire()), combat.getPlanetNumber(), combat.getPlanetNumber(),
                            0, 0, fighters, transporters, GalaxyMap.Source.COMBAT));
                }
            }
        }

        for (SpyReport spy : spies.findByTurnAndEmpire(turn, me)) { // the owner's ships in orbit, a turn ago
            PlanetTurnState seen = spy.getSnapshot();
            List<com.nassoman.aoe.model.game.Fleet> orbit = fleets.findByTurnAndDestinationPlanetAndTurnsRemaining(
                    seen.getTurn(), seen.getPlanetNumber(), 0).stream().filter(f -> same(f.getOwner(), seen.getOwner())).toList();
            int fighters = orbit.stream().mapToInt(com.nassoman.aoe.model.game.Fleet::getFighters).sum();
            int transporters = orbit.stream().mapToInt(com.nassoman.aoe.model.game.Fleet::getTransporters).sum();
            if (fighters + transporters > 0) {
                known.add(new GalaxyMap.Fleet(player(seen.getOwner()), seen.getPlanetNumber(), seen.getPlanetNumber(), 0, 0,
                        fighters, transporters, GalaxyMap.Source.SPIED));
            }
        }
        return merge(known);
    }

    /**
     * Sums ships of the same owner, route, stage and source; ships in orbit of an owner at a
     * planet are shown from the best source only (own, then ally, combat, spy report).
     */
    private static List<GalaxyMap.Fleet> merge(List<GalaxyMap.Fleet> fleets) {
        Map<String, GalaxyMap.Fleet> summed = new LinkedHashMap<>();
        for (GalaxyMap.Fleet f : fleets) {
            String key = f.inOrbit() ? "I:" + f.owner() + ":" + f.destination() + ":" + f.source()
                    : "T:" + f.owner() + ":" + f.origin() + ":" + f.destination() + ":" + f.turnsRemaining() + ":" + f.source();
            summed.merge(key, f, (a, b) -> new GalaxyMap.Fleet(a.owner(), a.origin(), a.destination(), a.turnsRemaining(),
                    a.turns(), a.fighters() + b.fighters(), a.transporters() + b.transporters(), a.source()));
        }
        Map<String, GalaxyMap.Source> bestInOrbit = new HashMap<>();
        summed.values().stream().filter(GalaxyMap.Fleet::inOrbit).forEach(f ->
                bestInOrbit.merge(f.owner() + ":" + f.destination(), f.source(), (a, b) -> a.compareTo(b) <= 0 ? a : b));
        return summed.values().stream()
                .filter(f -> !f.inOrbit() || bestInOrbit.get(f.owner() + ":" + f.destination()) == f.source())
                .sorted(Comparator.comparingInt(GalaxyMap.Fleet::destination).thenComparingInt(GalaxyMap.Fleet::owner)
                        .thenComparingInt(GalaxyMap.Fleet::turnsRemaining))
                .toList();
    }

    // --- The true state (BR-08, AF-3) ---------------------------------------------------------

    private GalaxyMap trueState(Game game, GameTurn turn, List<GameTurn> evaluated, int viewer, boolean finalTurn) {
        Map<Integer, PlanetTemplate> galaxy = templates.findAllByOrderByPlanetNumber().stream()
                .collect(Collectors.toMap(PlanetTemplate::getPlanetNumber, p -> p));
        List<GalaxyMap.Planet> planets = planetStates.findByTurnOrderByPlanetNumber(turn).stream().map(p -> {
            PlanetTemplate place = galaxy.get(p.getPlanetNumber());
            return new GalaxyMap.Planet(p.getPlanetNumber(), p.getName(), place.getMapX(), place.getMapY(),
                    player(p.getOwner()), turn.getTurnNumber(), true, details(GAME_STATE, p), List.of());
        }).toList();
        List<GalaxyMap.Fleet> all = merge(fleets.findByTurn(turn).stream()
                .map(f -> fleet(f, GalaxyMap.Source.TRUE_STATE)).toList());
        return new GalaxyMap(game.getGameNumber(), turn.getTurnNumber(),
                evaluated.stream().map(GameTurn::getTurnNumber).toList(), viewer, true, finalTurn,
                legend(game, turn, viewer), planets, all, cargo(turn), travelTable(), null);
    }

    // --- Helpers ------------------------------------------------------------------------------

    private List<Integer> turnNumbers(Empire empire, List<GameTurn> evaluated) {
        return active(empire, evaluated).stream().map(GameTurn::getTurnNumber).toList();
    }

    private GalaxyMap.Details details(String source, PlanetTurnState p) {
        List<com.nassoman.aoe.model.game.Fleet> orbit = fleets.findByTurnAndDestinationPlanetAndTurnsRemaining(
                p.getTurn(), p.getPlanetNumber(), 0).stream().filter(f -> same(f.getOwner(), p.getOwner())).toList();
        return new GalaxyMap.Details(Texts.t(source), p.getTurn().getTurnNumber(), p.getGip(), p.getMorale(), p.getWorkforce(),
                p.getProductionRate(), p.getHomeDefense(), p.getPdu(),
                orbit.stream().mapToInt(com.nassoman.aoe.model.game.Fleet::getFighters).sum(),
                orbit.stream().mapToInt(com.nassoman.aoe.model.game.Fleet::getTransporters).sum());
    }

    private GalaxyMap.Fleet fleet(com.nassoman.aoe.model.game.Fleet f, GalaxyMap.Source source) {
        int turns = f.getTurnsRemaining() == 0 ? 0 : flightTurns(f.getOriginPlanet(), f.getDestinationPlanet()) + (f.isRetreat() ? 1 : 0);
        return new GalaxyMap.Fleet(player(f.getOwner()), f.getOriginPlanet(), f.getDestinationPlanet(), f.getTurnsRemaining(),
                Math.max(turns, f.getTurnsRemaining()), f.getFighters(), f.getTransporters(), source);
    }

    /** UC-012 step 6: all cargo in transit. */
    private List<GalaxyMap.Cargo> cargo(GameTurn turn) {
        return cargo.findByTurn(turn).stream()
                .sorted(Comparator.comparingInt(CargoShipment::getDestinationPlanet).thenComparing(CargoShipment::getTurnsRemaining))
                .map(c -> new GalaxyMap.Cargo(c.getCargoType().getCode(),
                        TurnReportService.good(c.getCargoType().getGood().name(), Texts.locale()), c.getShipCount(),
                        c.getOriginPlanet(), c.getDestinationPlanet(), c.getTurnsRemaining(),
                        Math.max(flightTurns(c.getOriginPlanet(), c.getDestinationPlanet()), c.getTurnsRemaining())))
                .toList();
    }

    /** BR-04: every empire with its names as of the turn (the last names it had, for an empire that left). */
    private List<GalaxyMap.Empire> legend(Game game, GameTurn turn, int viewer) {
        Map<Integer, EmpireTurnState> latest = new HashMap<>();
        turns.findByGameOrderByTurnNumber(game).stream().filter(t -> t.getTurnNumber() <= turn.getTurnNumber())
                .forEach(t -> empireStates.findByTurn(t).forEach(s -> latest.put(s.getEmpire().getPlayerNumber(), s)));
        return latest.values().stream().sorted(Comparator.comparingInt(s -> s.getEmpire().getPlayerNumber()))
                .map(s -> new GalaxyMap.Empire(s.getEmpire().getPlayerNumber(), s.getRulerName(), s.getEmpireName(),
                        s.getEmpire().getPlayerNumber() == viewer)).toList();
    }

    private Map<Integer, String> rulers(GameTurn turn) {
        Map<Integer, String> rulers = new HashMap<>();
        empireStates.findByTurn(turn).forEach(s -> rulers.put(s.getEmpire().getPlayerNumber(), s.getRulerName()));
        return rulers;
    }

    private int flightTurns(int from, int to) {
        return from == to ? 1 : travelTable().getOrDefault(from * 100 + to, 1);
    }

    /** BR-10: travel turns by {@code from * 100 + to}; reference data, the same for every game, loaded once. */
    private Map<Integer, Integer> travelTable() {
        Map<Integer, Integer> table = flightTurns;
        if (table == null) {
            Map<Integer, Integer> loaded = new HashMap<>();
            for (PlanetDistance d : distances.findAll()) {
                loaded.put(d.getFromPlanet() * 100 + d.getToPlanet(), d.getTurns());
            }
            table = Map.copyOf(loaded);
            flightTurns = table;
        }
        return table;
    }

    private static String label(Empire empire, Map<Integer, String> rulers) {
        return empire == null ? Texts.t("map.neutral")
                : rulers.getOrDefault(empire.getPlayerNumber(), Texts.t("map.rulerN", empire.getPlayerNumber()));
    }

    private static int player(Empire owner) {
        return owner == null ? 0 : owner.getPlayerNumber();
    }

    private static boolean same(Empire a, Empire b) {
        return a != null && b != null && a.getId().equals(b.getId());
    }
}
