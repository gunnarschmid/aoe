package com.nassoman.aoe.report;

import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.communication.SecretMessage;
import com.nassoman.aoe.model.game.CargoShipment;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.game.PoliticalRelation;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.report.CombatParticipant;
import com.nassoman.aoe.model.report.CombatReport;
import com.nassoman.aoe.model.report.GnpEntry;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.communication.SecretMessageRepository;
import com.nassoman.aoe.repository.game.CargoShipmentRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.game.PoliticalRelationRepository;
import com.nassoman.aoe.repository.report.CombatReportRepository;
import com.nassoman.aoe.repository.report.GnpEntryRepository;
import com.nassoman.aoe.repository.report.SpyReportRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Builds a player's turn report (UC-012) from the snapshots of the selected turn.
 * Read-only: nothing is changed (Postconditions).
 */
@Service
public class TurnReportService {

    static final String UNKNOWN_SENDER = "Unknown sender";
    static final String NEUTRAL = "Neutral";

    private final GameRepository games;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final PlanetTurnStateRepository planetStates;
    private final PoliticalRelationRepository relations;
    private final FleetRepository fleets;
    private final CargoShipmentRepository cargo;
    private final GnpEntryRepository gnp;
    private final CombatReportRepository combats;
    private final SpyReportRepository spies;
    private final SecretMessageRepository messages;
    private final NewsItemRepository news;
    private final AppUserRepository users;

    public TurnReportService(GameRepository games, GameTurnRepository turns, EmpireRepository empires,
                             EmpireTurnStateRepository empireStates, PlanetTurnStateRepository planetStates,
                             PoliticalRelationRepository relations, FleetRepository fleets, CargoShipmentRepository cargo,
                             GnpEntryRepository gnp, CombatReportRepository combats, SpyReportRepository spies,
                             SecretMessageRepository messages, NewsItemRepository news, AppUserRepository users) {
        this.games = games;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.planetStates = planetStates;
        this.relations = relations;
        this.fleets = fleets;
        this.cargo = cargo;
        this.gnp = gnp;
        this.combats = combats;
        this.spies = spies;
        this.messages = messages;
        this.news = news;
        this.users = users;
    }

    /** The games the user has an empire in, once they have started; newest first. */
    @Transactional(readOnly = true)
    public List<PlayerGame> gamesOf(String username) {
        return user(username).map(user -> empires.findByUser(user).stream()
                .filter(empire -> empire.getGame().getStatus() != GameStatus.SETUP)
                .sorted(Comparator.comparingInt((Empire e) -> e.getGame().getGameNumber()).reversed())
                .map(e -> new PlayerGame(e.getGame().getGameNumber(), e.getGame().getName(), e.getGame().getStatus(),
                        e.getPlayerNumber()))
                .toList()).orElse(List.of());
    }

    /**
     * Main Flow step 1. Empty when the user has no empire in the game (AF-2) or the turn
     * is not evaluated: then nothing about the game is revealed.
     *
     * @param turnNumber the selected turn, or null for the latest one
     */
    @Transactional(readOnly = true)
    public Optional<TurnReport> report(int gameNumber, String username, Integer turnNumber) {
        Optional<Game> game = games.findByGameNumber(gameNumber);
        Optional<AppUser> user = user(username);
        if (game.isEmpty() || user.isEmpty()) {
            return Optional.empty();
        }
        Optional<Empire> mine = empires.findByGameAndUser(game.get(), user.get());
        if (mine.isEmpty()) {
            return Optional.empty();
        }
        Empire empire = mine.get();
        List<GameTurn> evaluated = turns.findByGameOrderByTurnNumber(game.get()).stream()
                .filter(t -> t.getStatus() == TurnStatus.EVALUATED).toList();
        List<GameTurn> active = evaluated.stream()
                .filter(t -> empireStates.findByEmpireAndTurn(empire, t).isPresent()).toList();
        if (active.isEmpty()) {
            return Optional.empty();
        }
        // AF-1: a former player starts at the last turn they took part in.
        GameTurn latest = empire.getStatus() == EmpireStatus.ACTIVE ? evaluated.getLast() : active.getLast();
        Optional<GameTurn> selected = turnNumber == null ? Optional.of(latest)
                : evaluated.stream().filter(t -> t.getTurnNumber() == turnNumber).findFirst();
        return selected.map(turn -> build(game.get(), empire, turn, evaluated, active.getLast()));
    }

    private TurnReport build(Game game, Empire me, GameTurn turn, List<GameTurn> evaluated, GameTurn lastActive) {
        List<Integer> turnNumbers = evaluated.stream().map(GameTurn::getTurnNumber).toList();
        Optional<EmpireTurnState> state = empireStates.findByEmpireAndTurn(me, turn);
        EmpireTurnState named = state.orElseGet(() -> empireStates.findByEmpireAndTurn(me, lastActive).orElseThrow());
        Map<Integer, String> rulers = rulers(turn);
        java.time.Instant deadline = turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.OPEN)
                .map(GameTurn::getDeadline).orElse(null);
        List<TurnReport.News> media = media(turn, me);
        if (state.isEmpty()) {
            return new TurnReport(game.getGameNumber(), game.getName(), turn.getTurnNumber(), turnNumbers, false,
                    me.getPlayerNumber(), named.getRulerName(), named.getEmpireName(), deadline, List.of(), List.of(),
                    List.of(), List.of(), List.of(), null, List.of(), List.of(), List.of(), List.of(), media);
        }

        List<PlanetTurnState> planets = planetStates.findByTurnOrderByPlanetNumber(turn);
        Map<Integer, String> planetNames = planets.stream()
                .collect(Collectors.toMap(PlanetTurnState::getPlanetNumber, PlanetTurnState::getName));
        List<Fleet> allFleets = fleets.findByTurn(turn);
        Pv pv = new Pv(relations.findByTurn(turn));
        List<Empire> all = empires.findByGameOrderByPlayerNumber(game);

        List<TurnReport.Planet> ownPlanets = planets.stream().filter(p -> owns(me, p.getOwner()))
                .map(p -> planet(p, rulers, allFleets)).toList();
        List<Fleet> ownFleets = allFleets.stream().filter(f -> owns(me, f.getOwner())).toList();

        List<TurnReport.Ally> allies = new ArrayList<>();
        int threshold = 2 * turn.getTurnNumber() + 10; // BR-03
        for (Empire other : all) {
            if (other.getId().equals(me.getId()) || pv.effective(me, other) != 2) {
                continue;
            }
            List<Fleet> theirs = allFleets.stream().filter(f -> owns(other, f.getOwner())).toList();
            List<TurnReport.FleetGroup> reported = groups(theirs, planetNames, threshold);
            allies.add(new TurnReport.Ally(other.getPlayerNumber(), rulers.get(other.getPlayerNumber()),
                    relationsOf(other, all, pv, rulers), reported));
        }

        List<TurnReport.Planet> spied = spies.findByTurnAndEmpire(turn, me).stream().map(spy -> {
            PlanetTurnState snapshot = spy.getSnapshot();
            return planet(snapshot, rulers, fleets.findByTurn(snapshot.getTurn()));
        }).toList();

        List<TurnReport.Message> received = messages.findByTurnAndRecipientEmpireOrderById(turn, me).stream()
                .filter(m -> m.getDeliveredAt() != null)
                .map(m -> new TurnReport.Message(sender(m, rulers), m.getBody(), m.isExpress())).toList();

        return new TurnReport(game.getGameNumber(), game.getName(), turn.getTurnNumber(), turnNumbers, true,
                me.getPlayerNumber(), named.getRulerName(), named.getEmpireName(), deadline,
                relationsOf(me, all, pv, rulers), ownPlanets, gnpTable(turn, rulers), groups(ownFleets, planetNames, 0),
                cargo(turn, planetNames), status(planets, me, ownFleets, state.get()), combats(turn, me, rulers, planetNames),
                allies, spied, received, media);
    }

    private Map<Integer, String> rulers(GameTurn turn) {
        Map<Integer, String> rulers = new HashMap<>();
        empireStates.findByTurn(turn).forEach(s -> rulers.put(s.getEmpire().getPlayerNumber(), s.getRulerName()));
        return rulers;
    }

    private static boolean owns(Empire empire, Empire owner) {
        return owner != null && owner.getId().equals(empire.getId());
    }

    private static String ownerLabel(Empire owner, Map<Integer, String> rulers) {
        return owner == null ? NEUTRAL : rulers.getOrDefault(owner.getPlayerNumber(), "Player " + owner.getPlayerNumber());
    }

    private static TurnReport.Planet planet(PlanetTurnState p, Map<Integer, String> rulers, List<Fleet> fleetsOfTurn) {
        List<Fleet> inOrbit = fleetsOfTurn.stream()
                .filter(f -> f.getDestinationPlanet() == p.getPlanetNumber() && f.getTurnsRemaining() == 0)
                .filter(f -> p.getOwner() == null ? f.getOwner() == null : owns(p.getOwner(), f.getOwner()))
                .toList();
        return new TurnReport.Planet(p.getPlanetNumber(), p.getName(), ownerLabel(p.getOwner(), rulers), p.getGip(),
                p.getMorale(), p.getWorkforce(), p.getProductionRate(), p.getHomeDefense(), p.getFuel(), p.getOre(),
                p.getRare(), p.getPdu(), p.getFuelPlants(), p.getOrePlants(), p.getRarePlants(), p.getFighterYards(),
                p.getTransporterYards(), inOrbit.stream().mapToInt(Fleet::getFighters).sum(),
                inOrbit.stream().mapToInt(Fleet::getTransporters).sum());
    }

    private static List<TurnReport.Relation> relationsOf(Empire from, List<Empire> all, Pv pv, Map<Integer, String> rulers) {
        return all.stream().map(to -> new TurnReport.Relation(to.getPlayerNumber(), rulers.get(to.getPlayerNumber()),
                pv.effective(from, to))).toList();
    }

    private List<TurnReport.Gnp> gnpTable(GameTurn turn, Map<Integer, String> rulers) {
        return gnp.findByTurnOrderByGnpPosition(turn).stream().map(e -> {
            int player = e.getEmpire().getPlayerNumber();
            return new TurnReport.Gnp(e.getGnpPosition(), player, rulers.get(player), ranks(e), e.getGnp());
        }).toList();
    }

    /** In the order of {@link TurnReportView#GNP_CATEGORIES}. */
    static List<Integer> ranks(GnpEntry e) {
        return List.of(e.getRankPlanets(), e.getRankFuelPlants(), e.getRankOrePlants(), e.getRankRarePlants(),
                e.getRankFighterYards(), e.getRankTransporterYards(), e.getRankPdu(), e.getRankStockPiles(),
                e.getRankFighters(), e.getRankTransporters(), e.getRankGip(), e.getRankPoliticalPoints());
    }

    /**
     * Ships grouped by destination planet and stage. With a threshold only planets where
     * the fighters sum up to at least that many are kept (BR-03).
     */
    private static List<TurnReport.FleetGroup> groups(List<Fleet> ships, Map<Integer, String> planetNames, int threshold) {
        Map<Integer, List<Fleet>> byDestination = new TreeMap<>(ships.stream()
                .collect(Collectors.groupingBy(Fleet::getDestinationPlanet)));
        List<TurnReport.FleetGroup> groups = new ArrayList<>();
        byDestination.forEach((planet, list) -> {
            if (list.stream().mapToInt(Fleet::getFighters).sum() < threshold) {
                return;
            }
            Map<Integer, int[]> byStage = new TreeMap<>();
            list.forEach(f -> {
                int[] sum = byStage.computeIfAbsent(f.getTurnsRemaining(), k -> new int[2]);
                sum[0] += f.getFighters();
                sum[1] += f.getTransporters();
            });
            List<TurnReport.Ships> stages = byStage.entrySet().stream()
                    .map(e -> new TurnReport.Ships(fleetStage(e.getKey()), e.getValue()[0], e.getValue()[1])).toList();
            groups.add(new TurnReport.FleetGroup(planet + " " + planetNames.get(planet), stages));
        });
        return groups;
    }

    /** 0 = in orbit "I", 1 = "D", … 4 = "D+3" (data model, Fleet). */
    static String fleetStage(int turnsRemaining) {
        return turnsRemaining == 0 ? "I" : turnsRemaining == 1 ? "D" : "D+" + (turnsRemaining - 1);
    }

    private List<TurnReport.Cargo> cargo(GameTurn turn, Map<Integer, String> planetNames) {
        return cargo.findByTurn(turn).stream()
                .sorted(Comparator.comparingInt(CargoShipment::getDestinationPlanet).thenComparing(CargoShipment::getTurnsRemaining))
                .map(c -> new TurnReport.Cargo(c.getCargoType().getCode(), StringUtils.capitalize(c.getCargoType().getGood().name().toLowerCase()),
                        c.getShipCount(), c.getOriginPlanet() + " " + planetNames.get(c.getOriginPlanet()),
                        c.getDestinationPlanet() + " " + planetNames.get(c.getDestinationPlanet()),
                        "D+" + c.getTurnsRemaining())).toList();
    }

    private static TurnReport.Status status(List<PlanetTurnState> planets, Empire me, List<Fleet> ownFleets, EmpireTurnState state) {
        List<PlanetTurnState> own = planets.stream().filter(p -> owns(me, p.getOwner())).toList();
        return new TurnReport.Status(own.size(), own.stream().mapToInt(PlanetTurnState::getWorkforce).sum(),
                own.stream().mapToInt(p -> p.getFuel() + p.getOre() + p.getRare()).sum(),
                own.stream().mapToInt(PlanetTurnState::getGip).sum(), own.stream().mapToInt(PlanetTurnState::getPdu).sum(),
                own.stream().mapToInt(PlanetTurnState::getFuelPlants).sum(), own.stream().mapToInt(PlanetTurnState::getOrePlants).sum(),
                own.stream().mapToInt(PlanetTurnState::getRarePlants).sum(), own.stream().mapToInt(PlanetTurnState::getFighterYards).sum(),
                own.stream().mapToInt(PlanetTurnState::getTransporterYards).sum(), ownFleets.stream().mapToInt(Fleet::getFighters).sum(),
                ownFleets.stream().mapToInt(Fleet::getTransporters).sum(), state.getFighterMorale(),
                state.getTransporterMorale(), state.getPoliticalPoints());
    }

    /** Main Flow step 8: combats on own planets or with own ships (UC-022). */
    private List<TurnReport.Combat> combats(GameTurn turn, Empire me, Map<Integer, String> rulers, Map<Integer, String> planetNames) {
        List<TurnReport.Combat> list = new ArrayList<>();
        for (CombatReport report : combats.findByTurnOrderByPlanetNumber(turn)) {
            boolean involved = owns(me, report.getOwner())
                    || report.getParticipants().stream().anyMatch(p -> owns(me, p.getEmpire()));
            if (!involved) {
                continue;
            }
            String result;
            if (report.getNewOwner() != null) {
                result = "Conquered by " + ownerLabel(report.getNewOwner(), rulers)
                        + (report.getNewPlanetName() == null ? "." : " and renamed " + report.getNewPlanetName() + ".");
            } else {
                result = "The planet stays with " + ownerLabel(report.getOwner(), rulers) + ".";
            }
            List<TurnReport.Participant> participants = report.getParticipants().stream()
                    .sorted(Comparator.comparing(CombatParticipant::getStance))
                    .map(p -> new TurnReport.Participant(ownerLabel(p.getEmpire(), rulers),
                            StringUtils.capitalize(p.getStance().name().toLowerCase()), p.getFighters(), p.getTransporters(),
                            p.getFightersLost(), p.getTransportersLost())).toList();
            list.add(new TurnReport.Combat(report.getPlanetNumber() + " " + planetNames.get(report.getPlanetNumber()),
                    ownerLabel(report.getOwner(), rulers), report.getPdu(), result, participants));
        }
        return list;
    }

    private static String sender(SecretMessage message, Map<Integer, String> rulers) {
        return message.isShowSender() ? ownerLabel(message.getSenderEmpire(), rulers) : UNKNOWN_SENDER;
    }

    /** Main Flow step 11: published items for everyone or for this empire; BR-06. */
    private List<TurnReport.News> media(GameTurn turn, Empire me) {
        return news.findByTurnAndReviewStatusOrderById(turn, ReviewStatus.PUBLISHED).stream()
                .filter(item -> item.getRecipientEmpire() == null || owns(me, item.getRecipientEmpire()))
                .map(item -> new TurnReport.News(source(item), item.getBody())).toList();
    }

    static String source(NewsItem item) {
        return switch (item.getSource()) {
            case SYSTEM -> "Galactic Media";
            case GAME_MASTER -> "Game master";
            case PLAYER -> StringUtils.defaultIfBlank(item.getSignature(), "Anonymous");
        };
    }

    private Optional<AppUser> user(String username) {
        return username == null ? Optional.empty() : users.findByUsernameKey(AppUser.usernameKey(username));
    }

    /** Effective PV = min of both declared values; 1 to oneself (§4.3, §6.31). */
    private static final class Pv {

        private final Map<String, Integer> declared = new HashMap<>();

        Pv(List<PoliticalRelation> relations) {
            relations.forEach(r -> declared.put(r.getFromEmpire().getId() + ">" + r.getToEmpire().getId(), r.getDeclaredValue()));
        }

        int effective(Empire a, Empire b) {
            if (a.getId().equals(b.getId())) {
                return 1;
            }
            return Math.min(declared.getOrDefault(a.getId() + ">" + b.getId(), 0),
                    declared.getOrDefault(b.getId() + ">" + a.getId(), 0));
        }
    }
}
