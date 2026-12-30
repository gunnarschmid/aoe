package com.nassoman.aoe.evaluation;

import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.NewsSource;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.galaxy.PlanetDistance;
import com.nassoman.aoe.model.galaxy.CargoGood;
import com.nassoman.aoe.model.galaxy.CargoType;
import com.nassoman.aoe.model.game.CargoShipment;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.EndReason;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.game.PoliticalRelation;
import com.nassoman.aoe.model.game.RuleVariant;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.orders.CargoOrder;
import com.nassoman.aoe.model.orders.FlightOrder;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.model.orders.ProductionOrder;
import com.nassoman.aoe.model.orders.PoliticalPointsAction;
import com.nassoman.aoe.model.orders.PoliticalPointsOrder;
import com.nassoman.aoe.model.orders.RelationOrder;
import com.nassoman.aoe.model.orders.RenameOrder;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.nassoman.aoe.model.report.SpyReport;
import com.nassoman.aoe.model.report.CombatOutcome;
import com.nassoman.aoe.model.report.CombatParticipant;
import com.nassoman.aoe.model.report.CombatReport;
import com.nassoman.aoe.model.report.CombatStance;
import com.nassoman.aoe.model.report.GnpEntry;
import com.nassoman.aoe.model.vote.Vote;
import com.nassoman.aoe.model.vote.VoteBallot;
import com.nassoman.aoe.model.vote.VoteStatus;
import com.nassoman.aoe.model.vote.VoteType;
import com.nassoman.aoe.neutral.NeutralContext;
import com.nassoman.aoe.neutral.NeutralFlight;
import com.nassoman.aoe.neutral.KnownPlanet;
import com.nassoman.aoe.neutral.NeutralPlanet;
import com.nassoman.aoe.model.galaxy.PlanetTemplate;
import com.nassoman.aoe.repository.galaxy.PlanetTemplateRepository;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.neutral.NeutralStrategy;
import com.nassoman.aoe.orders.CargoLoading;
import com.nassoman.aoe.orders.PlanetStock;
import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.orders.ProductionItem;
import com.nassoman.aoe.orders.ProductionPlan;
import com.nassoman.aoe.report.GnpTable;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.communication.SecretMessageRepository;
import com.nassoman.aoe.repository.galaxy.PlanetDistanceRepository;
import com.nassoman.aoe.repository.game.CargoShipmentRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.game.PoliticalRelationRepository;
import com.nassoman.aoe.repository.game.RuleVariantRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import com.nassoman.aoe.repository.report.CombatReportRepository;
import com.nassoman.aoe.repository.report.GnpEntryRepository;
import com.nassoman.aoe.repository.report.SpyReportRepository;
import com.nassoman.aoe.repository.vote.VoteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The evaluation of one turn (UC-021), in the fixed phase order of the rulebook (BR-01).
 * Works on a copy of the last snapshot and writes the snapshot of the evaluated turn; runs
 * inside the caller's transaction, so an error leaves nothing behind (BR-02).
 * <p>
 * Neutral planets play by their strategies (UC-027): they launch flights in step 4 and build
 * in step 5, like a player's orders.
 */
@Component
public class TurnEngine {

    private static final Logger log = LoggerFactory.getLogger(TurnEngine.class);

    /** UC-023 Main Flow step 5 */
    public static final int VICTORY_PLANETS = 13;

    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final PlanetTurnStateRepository planetStates;
    private final PoliticalRelationRepository relations;
    private final FleetRepository fleets;
    private final CargoShipmentRepository cargo;
    private final OrderSheetRepository sheets;
    private final NewsItemRepository news;
    private final CombatReportRepository combats;
    private final PlanetTemplateRepository templates;
    private final VoteRepository votes;
    private final RuleVariantRepository ruleVariants;
    private final GnpTable gnpTable;
    private final GnpEntryRepository gnpEntries;
    private final FinalStandings finalStandings;
    private final SpyReportRepository spies;
    private final SecretMessageRepository messages;
    private final PlanetDistanceRepository distances;
    private final NeutralStrategies strategies;
    private final Clock clock;

    TurnEngine(GameTurnRepository turns, EmpireRepository empires, EmpireTurnStateRepository empireStates,
               PlanetTurnStateRepository planetStates, PoliticalRelationRepository relations, FleetRepository fleets,
               CargoShipmentRepository cargo, OrderSheetRepository sheets, NewsItemRepository news,
               CombatReportRepository combats, VoteRepository votes, RuleVariantRepository ruleVariants,
               GnpTable gnpTable, GnpEntryRepository gnpEntries,
               SpyReportRepository spies, SecretMessageRepository messages, PlanetDistanceRepository distances, NeutralStrategies strategies,
               PlanetTemplateRepository templates, FinalStandings finalStandings, Optional<Clock> clock) {
        this.finalStandings = finalStandings;
        this.templates = templates;
        this.spies = spies;
        this.messages = messages;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.planetStates = planetStates;
        this.relations = relations;
        this.fleets = fleets;
        this.cargo = cargo;
        this.sheets = sheets;
        this.news = news;
        this.combats = combats;
        this.votes = votes;
        this.ruleVariants = ruleVariants;
        this.gnpTable = gnpTable;
        this.gnpEntries = gnpEntries;
        this.distances = distances;
        this.strategies = strategies;
        this.clock = clock.orElseGet(Clock::systemUTC);
    }

    /**
     * What came out of an evaluation.
     *
     * @param nextDeadline null if the game ended
     */
    public record Outcome(int gameNumber, int turnNumber, boolean ended, Instant nextDeadline) {
    }

    /** Steps 1–13 for a turn already moved to EVALUATING. */
    public Outcome evaluate(long turnId) {
        GameTurn turn = turns.findById(turnId).orElseThrow();
        if (turn.getStatus() != TurnStatus.EVALUATING) {
            throw new IllegalStateException("Turn " + turnId + " is not being evaluated");
        }
        Run run = new Run(turn);
        run.lockSheets();      // step 1
        run.copySnapshot();
        run.diplomacy();       // step 2: relation orders,
        run.admin();           //         home planet changes and renames
        run.loadCargo();       // step 3
        run.move();            // step 4
        run.produce();         // step 5
        run.revolts();         // step 6
        run.grow();            // step 7
        run.politicalPoints(); // step 8
        run.combat();          // step 9
        run.rehome();
        run.unloadCargo();     // step 10
        run.save();
        run.communicate();     // step 12: player press and secret messages (UC-018)
        return run.finish();   // steps 11–13
    }

    /** The state of one evaluation. */
    private final class Run {

        private final Game game;
        private final GameTurn turn;
        private final GameTurn previous;
        private final Random random;
        private final Instant now = Instant.now(clock);
        private final Map<Integer, PlanetTurnState> planets = new TreeMap<>();
        private final Map<Long, EmpireTurnState> states = new LinkedHashMap<>();
        private final Map<Long, Empire> empireById = new HashMap<>();
        private final Map<String, Integer> declared = new HashMap<>();
        private final List<PoliticalRelation> newRelations = new ArrayList<>();
        private final List<Fleet> fleetList = new ArrayList<>();
        private final List<CargoShipment> shipments = new ArrayList<>();
        private final Map<Integer, PlanetTurnState> previousPlanets = new HashMap<>();
        private final List<SpyReport> spyReports = new ArrayList<>();
        /** UC-017 AF-3: renames of planets an empire does not own yet, used if it conquers them. */
        private final Map<Integer, List<RenameOrder>> preemptiveRenames = new HashMap<>();
        private final Map<Long, OrderSheet> orders = new LinkedHashMap<>();
        /** UC-019 BR-04: the remaining empires voted to end the game. */
        private boolean abortVoted;
        private final Map<Long, Integer> distance = new HashMap<>();
        /**
         * UC-027 BR-06: the neutral planets' own stream from the turn's seed, so their choices
         * do not shift the dice of combat and revolts.
         */
        private final Random neutralRandom;
        /** UC-027: for the GM's evaluation summary. */
        private final List<String> neutralNotes = new ArrayList<>();
        /** AF-1: planets whose unknown strategy has been reported this evaluation. */
        private final Set<Integer> unknownStrategies = new HashSet<>();
        /** UC-027 BR-06: the neutrals' latest combat report per planet, loaded on first use. */
        private Map<Integer, CombatReport> neutralMemory;
        private final Map<Integer, PlanetTemplate> startingValues = new HashMap<>();

        Run(GameTurn turn) {
            this.turn = turn;
            this.game = turn.getGame();
            this.previous = turns.findByGameAndTurnNumber(game, turn.getTurnNumber() - 1).orElseThrow();
            this.random = new Random(turn.getRandomSeed()); // BR-04
            this.neutralRandom = new Random(turn.getRandomSeed() ^ NEUTRAL_SALT);
            for (PlanetDistance d : distances.findAll()) {
                distance.put(key(d.getFromPlanet(), d.getToPlanet()), d.getDistance());
            }
        }

        /** Step 1, UC-024 Main Flow step 1. */
        void lockSheets() {
            Map<Long, OrderSheet> submitted = sheets.findByTurn(turn).stream()
                    .filter(s -> s.getStatus() == OrderSheetStatus.SUBMITTED)
                    .collect(Collectors.toMap(s -> s.getEmpire().getId(), s -> s));
            for (Empire empire : empires.findByGameOrderByPlayerNumber(game)) {
                empireById.put(empire.getId(), empire);
                OrderSheet sheet = submitted.get(empire.getId());
                if (empire.getStatus() == EmpireStatus.ACTIVE && sheet != null) {
                    sheet.setStatus(OrderSheetStatus.PROCESSED);
                    orders.put(empire.getId(), sheet);
                    empire.setConsecutiveNmr(0);
                } else if ((empire.getStatus() == EmpireStatus.ACTIVE || empire.getStatus() == EmpireStatus.VACANT)
                        && !empire.isBot()) { // UC-034 BR-06: a bot never counts missed turns
                    empire.setConsecutiveNmr(empire.getConsecutiveNmr() + 1); // UC-024 BR-05, AF-3
                }
            }
        }

        void copySnapshot() {
            for (EmpireTurnState old : empireStates.findByTurn(previous)) {
                if (old.getEmpire().getStatus() == EmpireStatus.ELIMINATED) {
                    continue;
                }
                EmpireTurnState state = new EmpireTurnState();
                state.setEmpire(old.getEmpire());
                state.setTurn(turn);
                state.setRulerName(old.getRulerName());
                state.setEmpireName(old.getEmpireName());
                state.setHomePlanetNumber(old.getHomePlanetNumber());
                state.setPoliticalPoints(old.getPoliticalPoints());
                state.setFighterMorale(old.getFighterMorale());
                state.setTransporterMorale(old.getTransporterMorale());
                states.put(old.getEmpire().getId(), state);
            }
            // UC-024 Main Flow step 1: NMR news, by the rulers' names
            for (Empire empire : empireById.values().stream().sorted(Comparator.comparingInt(Empire::getPlayerNumber)).toList()) {
                if (empire.getStatus() == EmpireStatus.ACTIVE && !orders.containsKey(empire.getId())
                        && states.containsKey(empire.getId())) {
                    publish(NewsCategory.NMR, "No moves received from " + ruler(empire) + ".");
                }
            }
            for (PlanetTurnState old : planetStates.findByTurnOrderByPlanetNumber(previous)) {
                previousPlanets.put(old.getPlanetNumber(), old);
                planets.put(old.getPlanetNumber(), copy(old));
            }
            for (PoliticalRelation old : relations.findByTurn(previous)) {
                if (states.containsKey(old.getFromEmpire().getId()) && states.containsKey(old.getToEmpire().getId())) {
                    PoliticalRelation relation = new PoliticalRelation();
                    relation.setGame(game);
                    relation.setTurn(turn);
                    relation.setFromEmpire(old.getFromEmpire());
                    relation.setToEmpire(old.getToEmpire());
                    relation.setDeclaredValue(old.getDeclaredValue());
                    newRelations.add(relation);
                    declared.put(old.getFromEmpire().getId() + ">" + old.getToEmpire().getId(), old.getDeclaredValue());
                }
            }
            for (Fleet old : fleets.findByTurn(previous)) {
                fleetList.add(fleet(old.getOwner(), old.getOriginPlanet(), old.getDestinationPlanet(),
                        old.getTurnsRemaining(), old.isRetreat(), old.getFighters(), old.getTransporters()));
            }
            for (CargoShipment old : cargo.findByTurn(previous)) {
                CargoShipment shipment = new CargoShipment();
                shipment.setGame(game);
                shipment.setTurn(turn);
                shipment.setCargoType(old.getCargoType());
                shipment.setShipCount(old.getShipCount());
                shipment.setOriginPlanet(old.getOriginPlanet());
                shipment.setDestinationPlanet(old.getDestinationPlanet());
                shipment.setTurnsRemaining(old.getTurnsRemaining());
                shipments.add(shipment);
            }
        }

        /**
         * Step 2, UC-016 BR-03 … BR-05: the declared PV moves to the ordered value, at most
         * one step; without an order it stays. Applied before anything moves.
         */
        void diplomacy() {
            for (OrderSheet sheet : orders.values()) {
                Empire empire = sheet.getEmpire();
                for (RelationOrder order : sheet.getRelationOrders()) {
                    newRelations.stream()
                            .filter(r -> same(r.getFromEmpire(), empire) && same(r.getToEmpire(), order.getTargetEmpire()))
                            .findFirst().ifPresent(relation -> {
                                int old = relation.getDeclaredValue();
                                int value = Math.clamp(order.getNewValue(), old - 1, old + 1);
                                relation.setDeclaredValue(Math.clamp(value, 0, 2));
                                declared.put(empire.getId() + ">" + order.getTargetEmpire().getId(), relation.getDeclaredValue());
                            });
                }
            }
        }

        /**
         * Step 2, UC-017 BR-01, BR-03, BR-08: a new home planet if it is owned, the new ruler
         * and empire names, and the names of own planets; renames of other planets wait for a
         * conquest in this evaluation (AF-3).
         */
        void admin() {
            for (OrderSheet sheet : orders.values()) {
                Empire empire = sheet.getEmpire();
                EmpireTurnState state = states.get(empire.getId());
                if (state == null) {
                    continue;
                }
                if (sheet.getHomePlanetOrder() != null) {
                    PlanetTurnState home = planets.get(sheet.getHomePlanetOrder().getPlanetNumber());
                    if (home != null && same(home.getOwner(), empire)) {
                        state.setHomePlanetNumber(home.getPlanetNumber());
                    }
                }
                for (RenameOrder rename : sheet.getRenameOrders()) {
                    if (rename.isRejected()) {
                        continue; // UC-025 AF-2: the previous name stays
                    }
                    if (rename.getTarget() == RenameTarget.RULER) {
                        state.setRulerName(rename.getNewName());
                    } else if (rename.getTarget() == RenameTarget.EMPIRE) {
                        state.setEmpireName(rename.getNewName());
                    } else {
                        PlanetTurnState planet = planets.get(rename.getPlanetNumber());
                        if (planet != null && same(planet.getOwner(), empire)) {
                            planet.setName(rename.getNewName());
                        } else if (planet != null) {
                            preemptiveRenames.computeIfAbsent(planet.getPlanetNumber(), p -> new ArrayList<>()).add(rename);
                        }
                    }
                }
            }
        }

        /**
         * UC-017 BR-01: an empire that lost its home planet gets the nearest planet it still
         * owns as its home planet (ties: the lowest number).
         */
        void rehome() {
            for (EmpireTurnState state : states.values()) {
                PlanetTurnState home = planets.get(state.getHomePlanetNumber());
                if (home != null && same(home.getOwner(), state.getEmpire())) {
                    continue;
                }
                planets.values().stream().filter(p -> same(p.getOwner(), state.getEmpire()))
                        .min(Comparator.<PlanetTurnState>comparingInt(p -> distance(state.getHomePlanetNumber(), p.getPlanetNumber()))
                                .thenComparingInt(PlanetTurnState::getPlanetNumber))
                        .ifPresent(p -> state.setHomePlanetNumber(p.getPlanetNumber()));
            }
        }

        /**
         * Step 8, UC-017 BR-04 … BR-07: spying and research, in the order given, as far as the
         * PP after the PV changes go; spending never makes PP negative. Each PP of research has
         * a 50 % chance.
         */
        private void spend(EmpireTurnState state) {
            OrderSheet sheet = orders.get(state.getEmpire().getId());
            if (sheet == null) {
                return;
            }
            for (PoliticalPointsOrder order : sheet.getPoliticalPointsOrders().stream()
                    .sorted(Comparator.comparing(PoliticalPointsOrder::getId)).toList()) {
                int cost = order.getAction() == PoliticalPointsAction.SPY ? Economy.SPY_COST : order.getPoints();
                if (cost <= 0 || cost > state.getPoliticalPoints()) {
                    continue;
                }
                switch (order.getAction()) {
                    case SPY -> {
                        PlanetTurnState snapshot = previousPlanets.get(order.getPlanetNumber());
                        if (snapshot == null) {
                            continue;
                        }
                        SpyReport report = new SpyReport();
                        report.setGame(game);
                        report.setTurn(turn);
                        report.setEmpire(state.getEmpire());
                        report.setPlanetNumber(order.getPlanetNumber());
                        report.setSnapshot(snapshot);
                        spyReports.add(report);
                    }
                    case RESEARCH_PR -> {
                        PlanetTurnState planet = planets.get(order.getPlanetNumber());
                        if (planet == null || !same(planet.getOwner(), state.getEmpire())) {
                            continue; // lost before the research: nothing is spent
                        }
                        planet.setProductionRate(planet.getProductionRate()
                                .add(Economy.PR_STEP.multiply(BigDecimal.valueOf(successes(cost)))));
                    }
                    case RESEARCH_FM -> state.setFighterMorale(Math.min(Economy.MAX_SHIP_MORALE,
                            state.getFighterMorale() + successes(cost)));
                    case RESEARCH_TM -> state.setTransporterMorale(Math.min(Economy.MAX_SHIP_MORALE,
                            state.getTransporterMorale() + successes(cost)));
                }
                state.setPoliticalPoints(state.getPoliticalPoints() - cost);
            }
        }

        private int successes(int points) {
            int successes = 0;
            for (int i = 0; i < points; i++) {
                if (random.nextBoolean()) {
                    successes++;
                }
            }
            return successes;
        }

        /**
         * Step 3, UC-015 BR-01 … BR-04: whole ships only, one TR each, with own FI in orbit;
         * the goods and TR leave the origin before production and flights.
         */
        void loadCargo() {
            for (OrderSheet sheet : orders.values()) {
                Empire empire = sheet.getEmpire();
                for (CargoOrder order : sheet.getCargoOrders().stream().sorted(Comparator.comparing(CargoOrder::getId)).toList()) {
                    PlanetTurnState planet = planets.get(order.getOriginPlanet());
                    Fleet orbit = orbit(empire, order.getOriginPlanet(), false);
                    if (planet == null || !same(planet.getOwner(), empire) || orbit == null || orbit.getFighters() == 0
                            || order.getOriginPlanet() == order.getDestinationPlanet()) {
                        continue;
                    }
                    CargoType type = order.getCargoType();
                    int available = CargoLoading.amount(planet, type.getGood());
                    int ships = CargoLoading.ships(order.getShipCount(), orbit.getTransporters(), available,
                            type.getQuantityPerShip());
                    if (ships == 0) {
                        continue;
                    }
                    CargoLoading.setAmount(planet, type.getGood(), available - ships * type.getQuantityPerShip());
                    orbit.setTransporters(orbit.getTransporters() - ships);
                    CargoShipment shipment = new CargoShipment();
                    shipment.setGame(game);
                    shipment.setTurn(turn);
                    shipment.setCargoType(type);
                    shipment.setShipCount(ships);
                    shipment.setOriginPlanet(order.getOriginPlanet());
                    shipment.setDestinationPlanet(order.getDestinationPlanet());
                    shipment.setTurnsRemaining(distance(order.getOriginPlanet(), order.getDestinationPlanet()) + 1);
                    shipments.add(shipment);
                }
            }
        }

        /** Step 4: launch the ordered flights, then every fleet moves one stage. */
        void move() {
            normalizeFleets(); // one orbit row per owner and planet before anyone launches
            for (OrderSheet sheet : orders.values()) {
                Empire empire = sheet.getEmpire();
                for (FlightOrder order : sheet.getFlightOrders()) {
                    Fleet orbit = orbit(empire, order.getOriginPlanet(), false);
                    if (orbit == null || order.getOriginPlanet() == order.getDestinationPlanet()) {
                        continue; // BR-08
                    }
                    int fighters = Math.min(Math.max(0, order.getFighters()), orbit.getFighters());
                    int transporters = Math.min(Math.max(0, order.getTransporters()), orbit.getTransporters());
                    if (fighters + transporters == 0) {
                        continue;
                    }
                    orbit.setFighters(orbit.getFighters() - fighters);
                    orbit.setTransporters(orbit.getTransporters() - transporters);
                    fleetList.add(fleet(empire, order.getOriginPlanet(), order.getDestinationPlanet(),
                            distance(order.getOriginPlanet(), order.getDestinationPlanet()) + 1, false, fighters, transporters));
                }
            }
            neutralFlights();
            for (CargoShipment shipment : shipments) {
                shipment.setTurnsRemaining(Math.max(0, shipment.getTurnsRemaining() - 1));
            }
            for (Fleet fleet : fleetList) {
                if (fleet.getTurnsRemaining() > 0) {
                    fleet.setTurnsRemaining(fleet.getTurnsRemaining() - 1);
                    if (fleet.getTurnsRemaining() == 0) {
                        fleet.setRetreat(false);
                    }
                }
            }
            normalizeFleets();
        }

        /** Step 5, UC-013 BR-01 … BR-05: built in the fixed order and cut to what is possible. */
        void produce() {
            for (OrderSheet sheet : orders.values()) {
                Empire empire = sheet.getEmpire();
                for (ProductionOrder order : sheet.getProductionOrders()) {
                    PlanetTurnState planet = planets.get(order.getPlanetNumber());
                    if (planet == null || !same(planet.getOwner(), empire)) {
                        continue; // BR-08
                    }
                    ProductionPlan plan = build(planet, empire, Production.of(order));
                    if (plan.overBudget()) {
                        publish(NewsCategory.SHORTAGE, ruler(empire) + " runs short on " + planet.getName() + ".");
                    }
                }
            }
            neutralProduction();
        }

        /** UC-013 BR-01 … BR-05 for an empire's order or a neutral strategy's plan. */
        private ProductionPlan build(PlanetTurnState planet, Empire owner, Production ordered) {
            ProductionPlan plan = ProductionPlan.of(new PlanetStock(planet.getWorkforce(), planet.getFuel(),
                            planet.getOre(), planet.getRare(), planet.getFighterYards(), planet.getTransporterYards(),
                            planet.getPdu(), planet.getHomeDefense()),
                    ordered);
            Production built = plan.built();
            planet.setPdu(planet.getPdu() + built.get(ProductionItem.PDU));
            planet.setFuelPlants(planet.getFuelPlants() + built.get(ProductionItem.FP));
            planet.setOrePlants(planet.getOrePlants() + built.get(ProductionItem.OP));
            planet.setRarePlants(planet.getRarePlants() + built.get(ProductionItem.RP));
            planet.setFighterYards(planet.getFighterYards() + built.get(ProductionItem.FY));
            planet.setTransporterYards(planet.getTransporterYards() + built.get(ProductionItem.TY));
            planet.setFuel(plan.fuelLeft());
            planet.setOre(plan.oreLeft());
            planet.setRare(plan.rareLeft());
            int fighters = built.get(ProductionItem.FI);
            int transporters = built.get(ProductionItem.TR);
            if (fighters + transporters > 0) { // UC-022 BR-02: they defend their planet at once
                Fleet orbit = orbit(owner, planet.getPlanetNumber(), true);
                orbit.setFighters(orbit.getFighters() + fighters);
                orbit.setTransporters(orbit.getTransporters() + transporters);
            }
            return plan;
        }

        /** UC-027 Main Flow steps 1–2, AF-1: after the players' launches, before every fleet moves. */
        private void neutralFlights() {
            List<KnownPlanet> views = knownPlanets();
            for (PlanetTurnState planet : planets.values()) {
                Fleet orbit = orbit(null, planet.getPlanetNumber(), false);
                if (planet.getOwner() != null || orbit == null || orbit.getFighters() + orbit.getTransporters() == 0) {
                    continue;
                }
                NeutralStrategy strategy = strategyOf(planet);
                String who = who(planet, strategy);
                for (NeutralFlight flight : strategy.flights(context(planet, views))) {
                    PlanetTurnState target = planets.get(flight.destination());
                    if (target == null || target == planet) {
                        neutralNotes.add("Warning: " + who + " cannot fly to planet " + flight.destination() + ".");
                        continue;
                    }
                    int fighters = Math.min(Math.max(0, flight.fighters()), orbit.getFighters());
                    int transporters = Math.min(Math.max(0, flight.transporters()), orbit.getTransporters());
                    if (fighters != flight.fighters() || transporters != flight.transporters()) {
                        neutralNotes.add("Warning: " + who + " planned " + flight.fighters() + " FI, " + flight.transporters()
                                + " TR to " + label(target) + "; cut to " + fighters + " FI, " + transporters + " TR.");
                    }
                    if (fighters + transporters == 0) {
                        continue;
                    }
                    orbit.setFighters(orbit.getFighters() - fighters);
                    orbit.setTransporters(orbit.getTransporters() - transporters);
                    fleetList.add(fleet(null, planet.getPlanetNumber(), target.getPlanetNumber(),
                            distance(planet.getPlanetNumber(), target.getPlanetNumber()) + 1, false, fighters, transporters));
                    neutralNotes.add(who + " sends " + fighters + " FI, " + transporters + " TR to " + label(target) + ".");
                }
            }
        }

        /** UC-027 Main Flow steps 3–4, AF-1; BR-04: the same costs as for players. */
        private void neutralProduction() {
            List<KnownPlanet> views = knownPlanets();
            for (PlanetTurnState planet : planets.values()) {
                if (planet.getOwner() != null) {
                    continue;
                }
                NeutralStrategy strategy = strategyOf(planet);
                Production ordered = strategy.production(context(planet, views));
                if (ordered.hasNegative()) {
                    neutralNotes.add("Warning: " + who(planet, strategy) + " planned negative amounts; they count as 0.");
                    for (ProductionItem item : ProductionItem.values()) {
                        ordered = ordered.with(item, Math.max(0, ordered.get(item)));
                    }
                }
                ProductionPlan plan = build(planet, null, ordered);
                if (plan.overBudget()) {
                    neutralNotes.add("Warning: " + who(planet, strategy) + " could not afford " + plan.describeCut() + ".");
                }
            }
        }

        /**
         * UC-027 BR-06: the other planets as the neutral side may know them, at this point of the
         * evaluation: number, name and public owner, and the strength from the neutrals' latest
         * combat report there, or else the planet's starting values from the planet table.
         */
        private List<KnownPlanet> knownPlanets() {
            if (neutralMemory == null) {
                neutralMemory = new HashMap<>();
                combats.findByGame(game).stream()
                        .filter(r -> r.getTurn().getTurnNumber() < turn.getTurnNumber())
                        .filter(r -> r.getOwner() == null || r.getParticipants().stream().anyMatch(p -> p.getEmpire() == null))
                        .forEach(r -> neutralMemory.merge(r.getPlanetNumber(), r,
                                (a, b) -> a.getTurn().getTurnNumber() >= b.getTurn().getTurnNumber() ? a : b));
                templates.findAllByOrderByPlanetNumber().forEach(t -> startingValues.put(t.getPlanetNumber(), t));
            }
            List<KnownPlanet> known = new ArrayList<>();
            for (PlanetTurnState p : planets.values()) {
                Empire holder = p.getOwner();
                CombatReport seen = neutralMemory.get(p.getPlanetNumber());
                Integer owner = holder == null ? null : holder.getPlayerNumber();
                if (seen != null && same(seen.getOwner(), holder)) { // the holder defended it
                    known.add(new KnownPlanet(p.getPlanetNumber(), p.getName(), owner,
                            survivors(seen, f -> same(f.getEmpire(), holder) || f.getStance() == CombatStance.DEFENDS),
                            seen.getPdu(), seen.getTurn().getTurnNumber()));
                } else if (seen != null && seen.getNewOwner() != null && same(seen.getNewOwner(), holder)) { // the holder took it
                    known.add(new KnownPlanet(p.getPlanetNumber(), p.getName(), owner,
                            survivors(seen, f -> same(f.getEmpire(), holder)), 0, seen.getTurn().getTurnNumber()));
                } else {
                    PlanetTemplate start = startingValues.get(p.getPlanetNumber());
                    known.add(new KnownPlanet(p.getPlanetNumber(), p.getName(), owner,
                            start == null ? 0 : start.getInitialFighters(), start == null ? 0 : start.getInitialPdu(), null));
                }
            }
            return known;
        }

        private static int survivors(CombatReport report, java.util.function.Predicate<CombatParticipant> side) {
            return report.getParticipants().stream().filter(side)
                    .mapToInt(f -> Math.max(0, f.getFighters() - f.getFightersLost())).sum();
        }

        /** The neutral planet itself, in full, like a player's own planet. */
        private NeutralContext context(PlanetTurnState planet, List<KnownPlanet> known) {
            Fleet own = orbit(null, planet.getPlanetNumber(), false);
            NeutralPlanet self = new NeutralPlanet(planet.getPlanetNumber(), planet.getName(), planet.getWorkforce(),
                    planet.getFuel(), planet.getOre(), planet.getRare(), planet.getFighterYards(), planet.getTransporterYards(),
                    planet.getPdu(), planet.getHomeDefense(), planet.getMorale(), own == null ? 0 : own.getFighters(),
                    own == null ? 0 : own.getTransporters());
            return new NeutralContext(self, known, this::distance, neutralRandom);
        }

        /** AF-1: an unknown key falls back to the default, with a warning. */
        private NeutralStrategy strategyOf(PlanetTurnState planet) {
            return strategies.find(planet.getNeutralStrategy()).orElseGet(() -> {
                if (unknownStrategies.add(planet.getPlanetNumber())) {
                    neutralNotes.add("Warning: " + label(planet) + " has the unknown strategy \"" + planet.getNeutralStrategy()
                            + "\"; it plays " + NeutralStrategies.DEFAULT + ".");
                }
                return strategies.find(NeutralStrategies.DEFAULT).orElseThrow();
            });
        }

        private static String who(PlanetTurnState planet, NeutralStrategy strategy) {
            return label(planet) + " (" + strategy.label() + ")";
        }

        private static String label(PlanetTurnState planet) {
            return planet.getPlanetNumber() + " " + planet.getName();
        }

        /** Step 6, BR-05: HD from before the growth. */
        void revolts() {
            for (PlanetTurnState planet : planets.values()) {
                Empire owner = planet.getOwner();
                if (owner == null) {
                    continue;
                }
                EmpireTurnState state = states.get(owner.getId());
                boolean bankrupt = state != null && state.getPoliticalPoints() < 0;
                if (planet.getPdu() < planet.getHomeDefense() || bankrupt) {
                    int lost = revolt(planet);
                    if (planet.getPdu() == 0) {
                        becomeNeutral(planet);
                        publish(NewsCategory.REVOLUTION, "Revolution on " + planet.getName() + "! The planet breaks away from "
                                + ruler(owner) + ".");
                    } else {
                        publish(NewsCategory.REVOLT, "Revolt on " + planet.getName() + ": " + lost + " PDU destroyed.");
                    }
                }
            }
        }

        /** Step 7, BR-06, BR-07, BR-09; UC-027 Main Flow step 5. */
        void grow() {
            for (PlanetTurnState planet : planets.values()) {
                BigDecimal pr = planet.getProductionRate();
                planet.setFuel(Economy.stockAfterOutput(planet.getFuel(), planet.getFuelPlants(), pr));
                planet.setOre(Economy.stockAfterOutput(planet.getOre(), planet.getOrePlants(), pr));
                planet.setRare(Economy.stockAfterOutput(planet.getRare(), planet.getRarePlants(), pr));
                planet.setMorale(Math.min(Economy.MAX_PLANET_MORALE, planet.getMorale() + Economy.MORALE_GROWTH));
                int gip = Economy.gip(planet.getFuelPlants() + planet.getOrePlants() + planet.getRarePlants(),
                        planet.getWorkforce(), pr, planet.getFuel() + planet.getOre() + planet.getRare());
                planet.setWorkforce(planet.getWorkforce() + Economy.workforceGrowth(gip, planet.getGipHighWater()));
                planet.setProductionRate(pr.add(Economy.productionRateGrowth(gip, planet.getGipHighWater())));
                planet.setGipHighWater(Math.max(planet.getGipHighWater(), gip));
                planet.setGip(gip);
                planet.setHomeDefense(Economy.homeDefense(planet.getWorkforce()));
                if (planet.getOwner() == null) {
                    planet.setPdu(Math.max(planet.getPdu(), planet.getHomeDefense()));
                }
            }
        }

        /** Step 8: +1 PP per effective PV 2, −1 per PV 0 (§6.34); PP spending comes with UC-017. */
        void politicalPoints() {
            for (EmpireTurnState state : states.values()) {
                int change = 0;
                for (EmpireTurnState other : states.values()) {
                    if (other == state) {
                        continue;
                    }
                    int pv = pv(state.getEmpire(), other.getEmpire());
                    change += pv == 2 ? 1 : pv == 0 ? -1 : 0;
                }
                state.setPoliticalPoints(state.getPoliticalPoints() + change);
            }
            states.values().forEach(this::spend);
        }

        /** Step 9: UC-022 on every planet with foreign ships in orbit. */
        void combat() {
            for (PlanetTurnState planet : planets.values()) {
                List<Fleet> present = fleetList.stream()
                        .filter(f -> f.getTurnsRemaining() == 0 && f.getDestinationPlanet() == planet.getPlanetNumber())
                        .filter(f -> f.getFighters() + f.getTransporters() > 0)
                        .sorted(Comparator.comparingInt(f -> f.getOwner() == null ? 0 : f.getOwner().getPlayerNumber()))
                        .toList();
                if (present.stream().allMatch(f -> same(f.getOwner(), planet.getOwner()))) {
                    continue;
                }
                fight(planet, present);
            }
            normalizeFleets();
        }

        private void fight(PlanetTurnState planet, List<Fleet> present) {
            Empire owner = planet.getOwner();
            List<Battle.Party> parties = present.stream().map(f -> new Battle.Party(stance(f.getOwner(), owner),
                    f.getFighters(), f.getTransporters(), fighterMorale(f.getOwner()), transporterMorale(f.getOwner()),
                    same(f.getOwner(), owner))).toList();

            CombatReport report = new CombatReport();
            report.setGame(game);
            report.setTurn(turn);
            report.setPlanetNumber(planet.getPlanetNumber());
            report.setOwner(owner);
            report.setPdu(planet.getPdu());

            if (parties.stream().noneMatch(p -> p.stance() == CombatStance.ATTACKS)) {
                // Main Flow step 2: a scouting report only
                for (int k = 0; k < parties.size(); k++) {
                    report.addCombatParticipant(participant(report, present.get(k), parties.get(k), null));
                }
                combats.save(report);
                return;
            }

            Battle.Result result = Battle.resolve(parties, planet.getPdu(), planet.getMorale(), random);
            report.setAttackStrength(result.attackStrength());
            report.setAttackingFighters(result.attackingFighters());
            report.setDefenseStrength(result.defenseStrength());
            report.setDefendingFighters(result.defendingFighters());
            report.setSuperiority(result.superiority());
            report.setLandingAttackStrength(result.landingAttackStrength());
            report.setLandingDefenseStrength(result.landingDefenseStrength());

            for (int k = 0; k < parties.size(); k++) {
                Fleet fleet = present.get(k);
                Battle.Loss loss = result.losses().get(k);
                report.addCombatParticipant(participant(report, fleet, parties.get(k), loss));
                fleet.setFighters(fleet.getFighters() - loss.fightersLost());
                fleet.setTransporters(fleet.getTransporters() - loss.transportersLost());
                if (loss.fled() > 0) {
                    fleet.setFighters(fleet.getFighters() - loss.fled());
                    flee(fleet.getOwner(), planet.getPlanetNumber(), loss.fled());
                }
                EmpireTurnState state = fleet.getOwner() == null ? null : states.get(fleet.getOwner().getId());
                if (state != null) { // BR-05; neutral fleets keep 100
                    state.setFighterMorale(Economy.shipMorale(state.getFighterMorale() + loss.fighterMoraleChange()));
                    state.setTransporterMorale(Economy.shipMorale(state.getTransporterMorale() + loss.transporterMoraleChange()));
                }
            }

            int pduLost = result.pduDestroyed();
            planet.setPdu(planet.getPdu() - pduLost);
            if (result.landed()) {
                // Step 9
                Empire conqueror = present.get(result.conqueror()).getOwner();
                planet.setOwner(conqueror);
                planet.setMorale(Economy.CONQUERED_MORALE);
                planet.setNeutralStrategy(conqueror == null ? strategies.forPlanet(game.getNeutralStrategy(), random) : null);
                report.setNewOwner(conqueror);
                report.setOutcome(CombatOutcome.CONQUERED);
                preemptiveRenames.getOrDefault(planet.getPlanetNumber(), List.of()).stream()
                        .filter(r -> same(r.getOrderSheet().getEmpire(), conqueror)).findFirst()
                        .ifPresent(r -> planet.setName(r.getNewName())); // UC-017 BR-03: the news already uses it
                publish(NewsCategory.OWNERSHIP_CHANGE, planet.getName() + " falls to "
                        + (conqueror == null ? "the neutrals" : ruler(conqueror)) + ".");
            } else if (result.landingAttackStrength() != null) {
                // Step 10, BR-09: repelled; PM% −1 per PDU destroyed, then the population revolts
                planet.setMorale(Math.max(0, planet.getMorale() - pduLost));
                pduLost += revolt(planet);
                if (planet.getPdu() == 0 && owner != null) {
                    becomeNeutral(planet);
                    report.setOutcome(CombatOutcome.BROKE_AWAY);
                    publish(NewsCategory.REVOLUTION, "Revolution on " + planet.getName() + "! The planet breaks away from "
                            + ruler(owner) + ".");
                }
            }
            report.setPduLost(pduLost);
            combats.save(report);
        }

        /** Step 7 of UC-022: to the home planet, or the nearest other own planet; neutral ships to the nearest neutral planet. */
        private void flee(Empire owner, int from, int fighters) {
            Integer refuge = null;
            if (owner != null) {
                EmpireTurnState state = states.get(owner.getId());
                if (state != null && state.getHomePlanetNumber() != from) {
                    refuge = state.getHomePlanetNumber();
                }
            }
            if (refuge == null) {
                refuge = planets.values().stream()
                        .filter(p -> p.getPlanetNumber() != from && same(p.getOwner(), owner))
                        .min(Comparator.<PlanetTurnState>comparingInt(p -> distance(from, p.getPlanetNumber()))
                                .thenComparingInt(PlanetTurnState::getPlanetNumber))
                        .map(PlanetTurnState::getPlanetNumber).orElse(null);
            }
            if (refuge != null) { // without a refuge the ships are lost
                fleetList.add(fleet(owner, from, refuge, distance(from, refuge) + 1, true, fighters, 0));
            }
        }

        /**
         * Step 10, UC-015 BR-03, BR-06 … BR-08: arrived cargo is unloaded where the planet's
         * owner has own FI in orbit; goods and ships (as TR) go to that owner, FUEL/ORE/RARE
         * only up to the storage. Other cargo waits in D+0.
         */
        void unloadCargo() {
            for (CargoShipment shipment : List.copyOf(shipments)) {
                PlanetTurnState planet = planets.get(shipment.getDestinationPlanet());
                Fleet orbit = shipment.getTurnsRemaining() == 0 && planet != null
                        ? orbit(planet.getOwner(), planet.getPlanetNumber(), false) : null;
                if (orbit == null || orbit.getFighters() == 0) {
                    continue;
                }
                CargoGood good = shipment.getCargoType().getGood();
                int stock = CargoLoading.amount(planet, good);
                int load = shipment.getShipCount() * shipment.getCargoType().getQuantityPerShip();
                int after = stock + load;
                if (CargoLoading.stored(good)) {
                    int storage = CargoLoading.amount(planet, CargoLoading.plantsFor(good)) * Economy.STORAGE_PER_PLANT;
                    after = Math.max(stock, Math.min(after, storage));
                }
                CargoLoading.setAmount(planet, good, after);
                orbit.setTransporters(orbit.getTransporters() + shipment.getShipCount());
                shipments.remove(shipment);
            }
        }

        void save() {
            cargo.saveAll(shipments);
            spies.saveAll(spyReports);
            planetStates.saveAll(planets.values());
            empireStates.saveAll(states.values());
            relations.saveAll(newRelations);
            normalizeFleets();
            fleets.saveAll(fleetList);
            turn.setNeutralNotes(neutralNotes.isEmpty() ? null : String.join("\n", neutralNotes));
        }

        /** Steps 11–13, UC-023, UC-019 steps 5–6. */
        Outcome finish() {
            List<GnpEntry> table = gnpTable.compute(game, turn);
            eliminate(table);
            closeVotes();
            Optional<EndReason> end = endReason(table);
            turn.setStatus(TurnStatus.EVALUATED);
            turn.setEvaluatedAt(now);
            game.setCurrentTurnNumber(turn.getTurnNumber());
            if (end.isPresent()) {
                endGame(end.get(), table);
                return new Outcome(game.getGameNumber(), turn.getTurnNumber(), true, null);
            }
            GameTurn next = new GameTurn();
            next.setGame(game);
            next.setTurnNumber(turn.getTurnNumber() + 1);
            next.setStatus(TurnStatus.OPEN);
            next.setOpenedAt(now);
            // UC-020 BR-02: the end of this evaluation plus the game's days between turns
            next.setDeadline(now.truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofDays(game.getTurnIntervalDays())));
            next.setRandomSeed(random.nextLong());
            turns.save(next);
            return new Outcome(game.getGameNumber(), turn.getTurnNumber(), false, next.getDeadline());
        }

        /** UC-023 Main Flow step 4, BR-03: no planets and no TR left. Their remaining FI are disbanded. */
        private void eliminate(List<GnpEntry> table) {
            for (GnpEntry entry : table) {
                if (entry.getPlanets() == 0 && entry.getTransporters() == 0) {
                    Empire empire = entry.getEmpire();
                    empire.setStatus(EmpireStatus.ELIMINATED);
                    fleets.deleteAll(fleets.findByTurnAndOwner(turn, empire));
                    publish(NewsCategory.ELIMINATION, ruler(empire) + " has been eliminated.");
                }
            }
        }

        /**
         * UC-019 steps 5–6 for the votes asked with the previous turn; requests made in this turn
         * (AF-1, AF-2) are announced, and everyone votes on them with the next orders.
         */
        private void closeVotes() {
            for (Vote vote : votes.findByGameAndStatus(game, VoteStatus.OPEN)) {
                if (vote.getOpenedInTurn() >= turn.getTurnNumber()) {
                    announce(vote);
                    continue;
                }
                // AF-3: only ballots count; empires eliminated in this evaluation no longer vote
                List<Integer> values = orders.values().stream()
                        .filter(s -> s.getEmpire().getStatus() == EmpireStatus.ACTIVE)
                        .flatMap(s -> s.getVoteBallots().stream())
                        .filter(b -> b.getVote().getId().equals(vote.getId())).map(VoteBallot::getBallotValue).toList();
                if (vote.getVoteType() == VoteType.EXTENSION) {
                    closeExtension(vote, values);
                } else if (vote.getVoteType() == VoteType.ABORT) {
                    closeAbort(vote, values);
                } else if (vote.getVoteType() == VoteType.GAME_LENGTH) {
                    // UC-019 BR-01: integer average; without ballots the middle of the range
                    int length = values.isEmpty() ? (vote.getMinValue() + vote.getMaxValue()) / 2
                            : values.stream().mapToInt(Integer::intValue).sum() / values.size();
                    game.setPlannedTurnCount(length);
                    close(vote, length);
                    publish(NewsCategory.VOTE, "The length of the game has been decided. It stays secret until the game ends.");
                } else if (vote.getVoteType() == VoteType.RULE_QUESTION) {
                    // UC-019 BR-05: a simple majority; the GM breaks a tie (TurnManagementService.breakTie)
                    long yes = values.stream().filter(v -> v == 1).count();
                    long no = values.size() - yes;
                    if (!values.isEmpty() && yes == no) {
                        vote.setStatus(VoteStatus.CLOSED); // no result until the GM decides
                        publish(NewsCategory.VOTE, "Rule question \"" + vote.getQuestion() + "\": tied " + yes + " to " + no
                                + ". The game master decides; until then the official rule applies.");
                        continue;
                    }
                    int result = yes > no ? 1 : 0;
                    close(vote, result);
                    RuleVariant variant = new RuleVariant();
                    variant.setGame(game);
                    variant.setVariantKey("RULE_QUESTION_" + vote.getId());
                    variant.setVariantValue(result == 1 ? "YES" : "NO");
                    variant.setDecidedInTurn(turn.getTurnNumber());
                    ruleVariants.save(variant);
                    String outcome = values.isEmpty() ? "no votes were cast, so the official rule stays"
                            : (result == 1 ? "accepted, " + yes + " to " + no : "rejected, " + no + " to " + yes);
                    publish(NewsCategory.VOTE, "Rule question \"" + vote.getQuestion() + "\": " + outcome + ".");
                }
            }
        }

        private void announce(Vote vote) {
            if (vote.getVoteType() == VoteType.EXTENSION) {
                publish(NewsCategory.VOTE, "An extension of the game has been requested. Every empire votes on it with "
                        + "the next orders: 0 to " + Economy.MAX_EXTENSION + " more turns.");
            } else if (vote.getVoteType() == VoteType.ABORT) {
                publish(NewsCategory.VOTE, "Ending the game has been proposed. The remaining empires vote on it with the "
                        + "next orders; if most of them agree, the game ends and the empire with the best GNP wins.");
            }
        }

        /**
         * BR-02, BR-03: rejected if most ballots say 0; otherwise the integer average of the
         * other ballots is added, up to turn 30. Only the decision is published (step 6).
         */
        private void closeExtension(Vote vote, List<Integer> values) {
            long zeros = values.stream().filter(v -> v == 0).count();
            List<Integer> more = values.stream().filter(v -> v > 0).toList();
            int planned = game.getPlannedTurnCount() == null ? Economy.MAX_GAME_LENGTH : game.getPlannedTurnCount();
            if (more.isEmpty() || zeros * 2 > values.size()) {
                close(vote, 0);
                publish(NewsCategory.VOTE, "The request to extend the game has been rejected.");
                return;
            }
            int extended = Math.min(Economy.MAX_GAME_LENGTH, planned + more.stream().mapToInt(Integer::intValue).sum() / more.size());
            close(vote, extended - planned);
            if (extended == planned) {
                publish(NewsCategory.VOTE, "The game cannot be extended: no game lasts longer than "
                        + Economy.MAX_GAME_LENGTH + " turns.");
                return;
            }
            game.setPlannedTurnCount(extended);
            publish(NewsCategory.VOTE, "The game has been extended.");
        }

        /** BR-04: more than half of the remaining empires must vote yes; not voting counts as no. */
        private void closeAbort(Vote vote, List<Integer> values) {
            long remaining = empireById.values().stream().filter(e -> e.getStatus() == EmpireStatus.ACTIVE).count();
            long yes = values.stream().filter(v -> v == 1).count();
            abortVoted = yes * 2 > remaining;
            close(vote, abortVoted ? 1 : 0);
            publish(NewsCategory.VOTE, abortVoted
                    ? "The remaining empires voted to end the game, " + yes + " of " + remaining + "."
                    : "The proposal to end the game has been rejected: " + yes + " of " + remaining + " remaining empires agreed.");
        }

        private void close(Vote vote, int result) {
            vote.setResult(result);
            vote.setStatus(VoteStatus.CLOSED);
        }

        /** UC-023 Main Flow steps 5–7 and AF-3. */
        private Optional<EndReason> endReason(List<GnpEntry> table) {
            List<GnpEntry> standing = table.stream().filter(e -> e.getEmpire().getStatus() != EmpireStatus.ELIMINATED).toList();
            if (planetVictor(standing).isPresent()) {
                return Optional.of(EndReason.PLANET_VICTORY);
            }
            if (standing.size() <= 1 || abortVoted) {
                return Optional.of(EndReason.MAJORITY_ABORT);
            }
            Integer planned = game.getPlannedTurnCount();
            if (planned != null && turn.getTurnNumber() >= planned) {
                return Optional.of(EndReason.TURN_LIMIT);
            }
            return Optional.empty();
        }

        /** More than 13 planets, or at least 13 now and at the end of the previous turn. */
        private Optional<Empire> planetVictor(List<GnpEntry> standing) {
            return standing.stream()
                    .filter(e -> e.getPlanets() > VICTORY_PLANETS || (e.getPlanets() >= VICTORY_PLANETS
                            && gnpEntries.findByTurnAndEmpire(previous, e.getEmpire())
                            .map(p -> p.getPlanets() >= VICTORY_PLANETS).orElse(false)))
                    .max(Comparator.comparingInt(GnpEntry::getPlanets))
                    .map(GnpEntry::getEmpire);
        }

        /** UC-023 AF-4. */
        private void endGame(EndReason reason, List<GnpEntry> table) {
            List<GnpEntry> standing = FinalStandings.standing(table);
            // BR-02, BR-04: a planet victory ranks above the GNP; only empires still in the game win
            Empire winner = reason == EndReason.PLANET_VICTORY ? planetVictor(standing).orElseThrow()
                    : standing.isEmpty() ? null : standing.getFirst().getEmpire();
            game.setStatus(GameStatus.ENDED);
            game.setEndedAt(now);
            game.setEndReason(reason);
            game.setWinner(winner);

            String text = "The war for the galaxy is over! " + switch (reason) {
                case PLANET_VICTORY -> ruler(winner) + " rules more than half of the galaxy, and no empire can stand against it.";
                case TURN_LIMIT -> "The last turn has been played, and the strongest economy carries the day.";
                case MAJORITY_ABORT -> abortVoted ? "The remaining empires have voted to lay down their arms."
                        : "Only one empire is left standing.";
                case GM_ABORT -> "The game master has ended the game.";
            } + (winner == null ? " No empire is left to celebrate."
                    : " Fireworks light up the skies, bells ring out on every planet, and the bards are already singing of "
                    + ruler(winner) + ", the victor of \"" + game.getName() + "\". Hail to the ruler of the galaxy!")
                    + " Final standings: " + finalStandings.record(game, reason, winner, standing, empireById.values(), this::ruler)
                    + ". The game lasted " + turn.getTurnNumber() + (turn.getTurnNumber() == 1 ? " turn." : " turns.");
            publish(NewsCategory.GAME_END, text);
            log.info("Game {} ended after turn {}. Winner: {}, because {}", game.getGameNumber(), turn.getTurnNumber(),
                    FinalStandings.describe(winner, winner == null ? null : ruler(winner)), winner == null
                            ? "no empire was left in the game"
                            : switch (reason) {
                                case PLANET_VICTORY -> "it rules more than half of the galaxy";
                                case TURN_LIMIT -> "it had the best GNP when the last turn was played";
                                case MAJORITY_ABORT -> abortVoted
                                        ? "it had the best GNP when the remaining empires voted to end the game"
                                        : "it was the only empire left";
                                case GM_ABORT -> "it had the best GNP when the game master ended the game";
                            });
        }

        // --- helpers ------------------------------------------------------------------------

        /** UC-022 Main Flow step 1: by the effective PV to the planet's owner. */
        private CombatStance stance(Empire fleetOwner, Empire planetOwner) {
            if (same(fleetOwner, planetOwner)) {
                return CombatStance.DEFENDS;
            }
            return switch (pv(fleetOwner, planetOwner)) {
                case 0 -> CombatStance.ATTACKS;
                case 2 -> CombatStance.DEFENDS;
                default -> CombatStance.NEUTRAL;
            };
        }

        /** Effective PV: the lower of both declared values; 1 to oneself, 0 to and from neutral. */
        private int pv(Empire a, Empire b) {
            if (same(a, b)) {
                return 1;
            }
            if (a == null || b == null) {
                return 0;
            }
            return Math.min(declared.getOrDefault(a.getId() + ">" + b.getId(), 1),
                    declared.getOrDefault(b.getId() + ">" + a.getId(), 1));
        }

        private int fighterMorale(Empire owner) {
            EmpireTurnState state = owner == null ? null : states.get(owner.getId());
            return state == null ? 100 : state.getFighterMorale();
        }

        private int transporterMorale(Empire owner) {
            EmpireTurnState state = owner == null ? null : states.get(owner.getId());
            return state == null ? 100 : state.getTransporterMorale();
        }

        /** A random 0 … HD PDU are destroyed, PM% −1 each (§7.5). */
        private int revolt(PlanetTurnState planet) {
            int lost = Math.min(planet.getPdu(), random.nextInt(planet.getHomeDefense() + 1));
            planet.setPdu(planet.getPdu() - lost);
            planet.setMorale(Math.max(0, planet.getMorale() - lost));
            return lost;
        }

        private void becomeNeutral(PlanetTurnState planet) {
            planet.setOwner(null);
            planet.setMorale(Economy.CONQUERED_MORALE);
            planet.setNeutralStrategy(strategies.forPlanet(game.getNeutralStrategy(), random)); // UC-026 BR-04
        }

        private CombatParticipant participant(CombatReport report, Fleet fleet, Battle.Party party, Battle.Loss loss) {
            CombatParticipant participant = new CombatParticipant();
            participant.setCombatReport(report);
            participant.setEmpire(fleet.getOwner());
            participant.setStance(party.stance());
            participant.setFighters(party.fighters());
            participant.setTransporters(party.transporters());
            if (loss != null) {
                participant.setFightersLost(loss.fightersLost());
                participant.setTransportersLost(loss.transportersLost());
                participant.setFledToHomePlanet(loss.fled());
            }
            return participant;
        }

        private Fleet orbit(Empire owner, int planet, boolean create) {
            Optional<Fleet> found = fleetList.stream()
                    .filter(f -> f.getTurnsRemaining() == 0 && f.getDestinationPlanet() == planet && same(f.getOwner(), owner))
                    .findFirst();
            if (found.isPresent() || !create) {
                return found.orElse(null);
            }
            Fleet fleet = fleet(owner, planet, planet, 0, false, 0, 0);
            fleetList.add(fleet);
            return fleet;
        }

        /** One row per owner, destination and stage (data model); empty fleets are dropped. */
        private void normalizeFleets() {
            Map<String, Fleet> merged = new LinkedHashMap<>();
            for (Fleet fleet : fleetList) {
                if (fleet.getFighters() + fleet.getTransporters() <= 0) {
                    continue;
                }
                String key = (fleet.getOwner() == null ? "N" : fleet.getOwner().getId()) + "/" + fleet.getDestinationPlanet()
                        + "/" + fleet.getTurnsRemaining() + "/" + fleet.isRetreat();
                Fleet into = merged.putIfAbsent(key, fleet);
                if (into != null) {
                    into.setFighters(into.getFighters() + fleet.getFighters());
                    into.setTransporters(into.getTransporters() + fleet.getTransporters());
                }
            }
            fleetList.clear();
            fleetList.addAll(merged.values());
        }

        private Fleet fleet(Empire owner, int origin, int destination, int turnsRemaining, boolean retreat,
                            int fighters, int transporters) {
            Fleet fleet = new Fleet();
            fleet.setGame(game);
            fleet.setTurn(turn);
            fleet.setOwner(owner);
            fleet.setOriginPlanet(origin);
            fleet.setDestinationPlanet(destination);
            fleet.setTurnsRemaining(turnsRemaining);
            fleet.setRetreat(retreat);
            fleet.setFighters(fighters);
            fleet.setTransporters(transporters);
            return fleet;
        }

        private PlanetTurnState copy(PlanetTurnState old) {
            PlanetTurnState state = new PlanetTurnState();
            state.setGame(game);
            state.setTurn(turn);
            state.setPlanetNumber(old.getPlanetNumber());
            state.setOwner(old.getOwner());
            state.setName(old.getName());
            state.setWorkforce(old.getWorkforce());
            state.setProductionRate(old.getProductionRate());
            state.setMorale(old.getMorale());
            state.setPdu(old.getPdu());
            state.setFuelPlants(old.getFuelPlants());
            state.setOrePlants(old.getOrePlants());
            state.setRarePlants(old.getRarePlants());
            state.setFighterYards(old.getFighterYards());
            state.setTransporterYards(old.getTransporterYards());
            state.setFuel(old.getFuel());
            state.setOre(old.getOre());
            state.setRare(old.getRare());
            state.setGipHighWater(old.getGipHighWater());
            state.setNeutralStrategy(old.getNeutralStrategy());
            state.setGip(old.getGip());
            state.setHomeDefense(old.getHomeDefense());
            return state;
        }

        private int distance(int from, int to) {
            return distance.getOrDefault(key(from, to), 0);
        }

        private String ruler(Empire empire) {
            EmpireTurnState state = states.get(empire.getId());
            return state != null ? state.getRulerName() : "Ruler " + empire.getPlayerNumber();
        }

        /**
         * UC-018 Main Flow step 7: press the GM did not reject goes into the Galactic Media of
         * this turn (UC-025 BR-04), and the queued secret messages come with this report.
         */
        void communicate() {
            // UC-018 and UC-025: press and editorials the game master did not reject (UC-025 BR-04)
            news.findByTurnAndReviewStatusOrderById(turn, ReviewStatus.PENDING).forEach(item -> {
                item.setReviewStatus(ReviewStatus.PUBLISHED);
                news.save(item);
            });
            messages.findByTurnAndDeliveredAtIsNull(turn).forEach(message -> {
                message.setDeliveredAt(now);
                messages.save(message);
            });
        }

        private void publish(NewsCategory category, String body) {
            NewsItem item = new NewsItem();
            item.setGame(game);
            item.setTurn(turn);
            item.setSource(NewsSource.SYSTEM);
            item.setCategory(category);
            item.setReviewStatus(ReviewStatus.PUBLISHED);
            item.setBody(body);
            news.save(item);
        }
    }

    private static final long NEUTRAL_SALT = 0x4E65757472616CL;

    private static long key(int from, int to) {
        return from * 100L + to;
    }

    private static boolean same(Empire a, Empire b) {
        return a == null ? b == null : b != null && Objects.equals(a.getId(), b.getId());
    }
}
