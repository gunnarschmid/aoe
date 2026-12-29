package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.NewsSource;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.communication.SecretMessage;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.communication.SecretMessageRepository;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import com.nassoman.aoe.evaluation.Economy;
import com.nassoman.aoe.model.galaxy.CargoType;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.model.orders.CargoOrder;
import com.nassoman.aoe.model.orders.FlightOrder;
import com.nassoman.aoe.turns.TurnSchedule;
import com.nassoman.aoe.model.orders.ProductionOrder;
import com.nassoman.aoe.model.orders.HomePlanetOrder;
import com.nassoman.aoe.model.orders.PoliticalPointsAction;
import com.nassoman.aoe.model.orders.PoliticalPointsOrder;
import com.nassoman.aoe.model.orders.RelationOrder;
import com.nassoman.aoe.model.orders.RenameOrder;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.nassoman.aoe.bots.BotSeat;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.vote.Vote;
import com.nassoman.aoe.model.vote.VoteBallot;
import com.nassoman.aoe.model.vote.VoteStatus;
import com.nassoman.aoe.model.vote.VoteType;
import com.nassoman.aoe.repository.galaxy.CargoTypeRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.vote.VoteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * The order sheet of the current turn (UC-006): entering, submitting, revising and
 * withdrawing. Every change checks the deadline against the server time (BR-01).
 */
@Service
public class OrderSheetService {

    private static final Logger log = LoggerFactory.getLogger(OrderSheetService.class);

    private final GameRepository games;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    static final String NO_SHIPS = "Send at least one fighter or transporter.";
    static final String NOT_IN_ORBIT = "You have no ships in orbit at planet %d.";
    static final String SAME_PLANET = "Pick a destination other than the origin.";
    static final String TOO_MANY = "Only %d FI and %d TR are left in orbit at %s.";
    static final String NAME_TOO_LONG = "Names have at most " + SpecialOrders.MAX_NAME + " characters.";
    static final String NOT_ENOUGH_PP = "Not enough PP: %d of %d left.";
    static final String PRESS_TOO_LONG = "Press has at most " + PressOrders.MAX_LINES + " lines; this text has %d.";
    static final String SIGNATURE_TOO_LONG = "Signatures have at most " + PressOrders.MAX_SIGNATURE + " characters.";
    static final String OTHER_PLAYERS_NAME = "You cannot sign with another player's name.";
    static final String EMPTY_MESSAGE = "Write a message first.";
    static final String MESSAGE_TOO_LONG = "Messages have at most " + PressOrders.MAX_MESSAGE + " characters.";
    static final String NO_RECIPIENT = "Pick an empire that is still in the game.";
    static final String ALREADY_DELIVERED = "This message was already delivered.";
    static final String EXTENSION_NEXT = "Every empire votes on it with the next orders: 0 to "
            + Economy.MAX_EXTENSION + " more turns.";
    static final String EXTENSION_NOT_YET = "Extensions can be requested once the length of the game is decided, "
            + "after the first turn.";
    static final String EXTENSION_REQUESTED = "An extension has been requested this turn. Every empire votes on it "
            + "with the next orders.";
    static final String EXTENSION_OPEN = "The extension vote is open above.";
    static final String ABORT_NEXT = "The remaining empires vote on it with the next orders. If most of them agree, "
            + "the game ends and the empire with the best GNP wins.";
    static final String ABORT_REQUESTED = "Ending the game has been proposed this turn. The remaining empires vote "
            + "on it with the next orders.";
    static final String ABORT_OPEN = "The vote on ending the game is open above.";
    static final String ABORT_NOBODY_OUT = "Ending the game can only be proposed once an empire is out.";
    static final String ONE_STEP = "PV can only change by 1 per turn.";
    static final String NO_CARGO_SHIPS = "Load at least one cargo ship.";
    static final String NOT_AN_ORIGIN = "You cannot load cargo at planet %d: you need own FI and TR in orbit there.";

    private final OrderSheetRepository sheets;
    private final VoteRepository votes;
    private final AppUserRepository users;
    private final ProductionPlanets production;
    private final FlightPlanner flights;
    private final CargoPlanner cargo;
    private final CargoTypeRepository cargoTypes;
    private final DiplomacyPlanner diplomacy;
    private final SpecialPlanner special;
    private final PressPlanner press;
    private final NewsItemRepository news;
    private final SecretMessageRepository messages;
    private final TurnSchedule schedule;
    private final List<OrderCheck> checks;
    private final Clock clock;

    public OrderSheetService(GameRepository games, GameTurnRepository turns, EmpireRepository empires,
                             EmpireTurnStateRepository empireStates, OrderSheetRepository sheets, VoteRepository votes,
                             AppUserRepository users, ProductionPlanets production, FlightPlanner flights, CargoPlanner cargo,
                             CargoTypeRepository cargoTypes, DiplomacyPlanner diplomacy, SpecialPlanner special,
                             PressPlanner press, NewsItemRepository news, SecretMessageRepository messages,
                             TurnSchedule schedule, List<OrderCheck> checks, Optional<Clock> clock) {
        this.special = special;
        this.press = press;
        this.news = news;
        this.messages = messages;
        this.diplomacy = diplomacy;
        this.cargo = cargo;
        this.cargoTypes = cargoTypes;
        this.production = production;
        this.flights = flights;
        this.schedule = schedule;
        this.games = games;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.sheets = sheets;
        this.votes = votes;
        this.users = users;
        this.checks = checks;
        this.clock = clock.orElseGet(Clock::systemUTC);
    }

    /** The empire and turn a change applies to: an ACTIVE empire of the user in an ACTIVE game (AF-5). */
    private record Seat(Empire empire, GameTurn turn) {
    }

    /** The order sheet page; empty for anyone without an active empire in the running game (AF-5). */
    @Transactional(readOnly = true)
    public Optional<OrderSheetState> state(int gameNumber, String username) {
        return seat(gameNumber, username).map(this::state);
    }

    /** Main Flow steps 2–5. */
    @Transactional
    public OrderResult submit(int gameNumber, String username) {
        return change(gameNumber, username, seat -> {
            List<OrderIssue> errors = issues(seat).stream().filter(OrderIssue::blocking).toList();
            if (!errors.isEmpty()) {
                return new OrderResult.Blocked(errors); // AF-1
            }
            OrderSheet sheet = sheetFor(seat);
            sheet.setStatus(OrderSheetStatus.SUBMITTED);
            sheet.setSubmittedAt(Instant.now(clock)); // BR-05
            sheets.save(sheet);
            seat.empire().setConsecutiveNmr(0); // step 5
            empires.save(seat.empire());
            log.info("Player {} submitted orders for turn {} of game {}", seat.empire().getPlayerNumber(),
                    seat.turn().getTurnNumber(), gameNumber);
            return new OrderResult.Submitted();
        });
    }

    /**
     * UC-019 AF-1: asks for an EXTENSION vote. It is announced with the next report and voted on
     * in the next turn (opened_in_turn is this turn). Only one at a time, and only once the game
     * length is decided.
     */
    @Transactional
    public OrderResult requestExtension(int gameNumber, String username) {
        return change(gameNumber, username, seat -> {
            VoteRequests.Request request = requests(seat).extension();
            if (!request.possible()) {
                return new OrderResult.Rejected(request.note());
            }
            votes.save(request(seat, VoteType.EXTENSION, VoteRequests.EXTENSION_QUESTION, 0, Economy.MAX_EXTENSION));
            return new OrderResult.Saved(false);
        });
    }

    /** UC-019 AF-2, BR-04: asks for an ABORT vote once at least one empire is out. */
    @Transactional
    public OrderResult proposeAbort(int gameNumber, String username) {
        return change(gameNumber, username, seat -> {
            VoteRequests.Request request = requests(seat).abort();
            if (!request.possible()) {
                return new OrderResult.Rejected(request.visible() ? request.note() : ABORT_NOBODY_OUT);
            }
            votes.save(request(seat, VoteType.ABORT, VoteRequests.ABORT_QUESTION, 0, 1));
            return new OrderResult.Saved(false);
        });
    }

    private static Vote request(Seat seat, VoteType type, String question, int min, int max) {
        Vote vote = new Vote();
        vote.setGame(seat.empire().getGame());
        vote.setOpenedInTurn(seat.turn().getTurnNumber());
        vote.setVoteType(type);
        vote.setQuestion(question);
        vote.setMinValue(min);
        vote.setMaxValue(max);
        vote.setStatus(VoteStatus.OPEN);
        return vote;
    }

    private VoteRequests requests(Seat seat) {
        Game game = seat.empire().getGame();
        List<Vote> open = votes.findByGameAndStatus(game, VoteStatus.OPEN);
        int now = seat.turn().getTurnNumber();
        VoteRequests.Request extension = open.stream().filter(v -> v.getVoteType() == VoteType.EXTENSION).findFirst()
                .map(v -> new VoteRequests.Request(true, false, v.getOpenedInTurn() >= now ? EXTENSION_REQUESTED : EXTENSION_OPEN))
                .orElseGet(() -> game.getPlannedTurnCount() == null
                        ? new VoteRequests.Request(true, false, EXTENSION_NOT_YET)
                        : new VoteRequests.Request(true, true, EXTENSION_NEXT));
        boolean someoneOut = empires.findByGameOrderByPlayerNumber(game).stream()
                .anyMatch(e -> e.getStatus() != EmpireStatus.ACTIVE);
        VoteRequests.Request abort = !someoneOut ? new VoteRequests.Request(false, false, ABORT_NOBODY_OUT)
                : open.stream().filter(v -> v.getVoteType() == VoteType.ABORT).findFirst()
                .map(v -> new VoteRequests.Request(true, false, v.getOpenedInTurn() >= now ? ABORT_REQUESTED : ABORT_OPEN))
                .orElseGet(() -> new VoteRequests.Request(true, true, ABORT_NEXT));
        return new VoteRequests(extension, abort);
    }

    /** AF-3: back to DRAFT; a draft at evaluation counts as NMR (BR-06). */
    @Transactional
    public OrderResult withdraw(int gameNumber, String username) {
        return change(gameNumber, username, seat -> {
            Optional<OrderSheet> sheet = sheets.findByEmpireAndTurn(seat.empire(), seat.turn())
                    .filter(s -> s.getStatus() == OrderSheetStatus.SUBMITTED);
            if (sheet.isEmpty()) {
                return new OrderResult.Rejected("Your orders are not submitted.");
            }
            sheet.get().setStatus(OrderSheetStatus.DRAFT);
            sheets.save(sheet.get());
            log.info("Player {} withdrew orders for turn {} of game {}", seat.empire().getPlayerNumber(),
                    seat.turn().getTurnNumber(), gameNumber);
            return new OrderResult.Withdrawn();
        });
    }

    /**
     * UC-019 Main Flow steps 2–4: the ballot for one open vote; null removes it.
     */
    @Transactional
    public OrderResult saveBallot(int gameNumber, String username, long voteId, Integer value) {
        return change(gameNumber, username, seat -> {
            Optional<Vote> vote = votes.findById(voteId)
                    .filter(v -> v.getGame().getId().equals(seat.empire().getGame().getId()))
                    .filter(v -> v.getStatus() == VoteStatus.OPEN && votable(v, seat.turn()));
            if (vote.isEmpty()) {
                return new OrderResult.Rejected("This vote is closed.");
            }
            if (value != null && (value < vote.get().getMinValue() || value > vote.get().getMaxValue())) {
                return new OrderResult.Rejected("Enter a value from " + vote.get().getMinValue()
                        + " to " + vote.get().getMaxValue() + ".");
            }
            OrderSheet sheet = sheetFor(seat);
            Optional<VoteBallot> ballot = sheet.getVoteBallots().stream()
                    .filter(b -> b.getVote().getId().equals(voteId)).findFirst();
            if (value == null) {
                ballot.ifPresent(sheet::removeVoteBallot);
            } else if (ballot.isPresent()) {
                ballot.get().setBallotValue(value);
            } else {
                VoteBallot created = new VoteBallot();
                created.setVote(vote.get());
                created.setBallotValue(value);
                sheet.addVoteBallot(created);
            }
            return changed(sheet);
        });
    }

    /**
     * UC-013 Main Flow steps 2–7: the production order of one planet; all zero removes it,
     * so only planets with orders keep a row.
     */
    @Transactional
    public OrderResult saveProduction(int gameNumber, String username, int planetNumber, Production amounts) {
        return change(gameNumber, username, seat -> {
            if (amounts.hasNegative()) {
                return new OrderResult.Rejected("Quantities must be 0 or more."); // BR-08
            }
            if (production.owned(seat.empire(), seat.turn()).stream().noneMatch(p -> p.getPlanetNumber() == planetNumber)) {
                return new OrderResult.Rejected("You do not own planet " + planetNumber + ".");
            }
            OrderSheet sheet = sheetFor(seat);
            Optional<ProductionOrder> order = sheet.getProductionOrders().stream()
                    .filter(o -> o.getPlanetNumber() == planetNumber).findFirst();
            if (amounts.isEmpty()) {
                order.ifPresent(sheet::removeProductionOrder);
            } else {
                ProductionOrder row = order.orElseGet(() -> {
                    ProductionOrder created = new ProductionOrder();
                    created.setPlanetNumber(planetNumber);
                    sheet.addProductionOrder(created);
                    return created;
                });
                ProductionPlanets.apply(row, amounts);
            }
            return changed(sheet);
        });
    }

    /**
     * UC-014 Main Flow steps 2–7: one more flight order from an orbit. Several orders from
     * the same orbit are allowed (BR-06), as long as the ships are there (AF-1).
     */
    @Transactional
    public OrderResult addFlight(int gameNumber, String username, int origin, int destination, int fighters,
                                 int transporters) {
        return change(gameNumber, username, seat -> {
            if (fighters < 0 || transporters < 0 || fighters + transporters == 0) {
                return new OrderResult.Rejected(NO_SHIPS);
            }
            Optional<OrderSheet> existing = sheets.findByEmpireAndTurn(seat.empire(), seat.turn());
            Optional<FlightOrbit> orbit = flights.of(seat.empire(), seat.turn(), existing).orbit(origin);
            if (orbit.isEmpty()) {
                return new OrderResult.Rejected(NOT_IN_ORBIT.formatted(origin)); // BR-01
            }
            if (destination == origin) {
                return new OrderResult.Rejected(SAME_PLANET); // AF-2
            }
            if (orbit.get().destinations().stream().noneMatch(d -> d.planet() == destination)) {
                return new OrderResult.Rejected("There is no planet " + destination + ".");
            }
            if (fighters > orbit.get().fightersLeft() || transporters > orbit.get().transportersLeft()) {
                return new OrderResult.Rejected(TOO_MANY.formatted(orbit.get().fightersLeft(),
                        orbit.get().transportersLeft(), orbit.get().label())); // AF-1
            }
            OrderSheet sheet = sheetFor(seat);
            FlightOrder order = new FlightOrder();
            order.setOriginPlanet(origin);
            order.setDestinationPlanet(destination);
            order.setFighters(fighters);
            order.setTransporters(transporters);
            sheet.addFlightOrder(order);
            return changed(sheet);
        });
    }

    /** UC-014: takes back one flight order; its ships are available again. */
    @Transactional
    public OrderResult removeFlight(int gameNumber, String username, long flightId) {
        return change(gameNumber, username, seat -> {
            Optional<OrderSheet> sheet = sheets.findByEmpireAndTurn(seat.empire(), seat.turn());
            Optional<FlightOrder> order = sheet.stream().flatMap(s -> s.getFlightOrders().stream())
                    .filter(o -> o.getId() == flightId).findFirst();
            if (order.isEmpty()) {
                return new OrderResult.Rejected("This flight order no longer exists.");
            }
            sheet.get().removeFlightOrder(order.get());
            return changed(sheet.get());
        });
    }

    /**
     * UC-015 Main Flow steps 2–6: one more cargo order. An order that cannot be loaded in
     * full is kept with a warning (AF-1); only planets with own FI and TR are origins (AF-2).
     */
    @Transactional
    public OrderResult addCargo(int gameNumber, String username, int origin, String cargoType, int ships,
                                int destination) {
        return change(gameNumber, username, seat -> {
            if (ships < 1) {
                return new OrderResult.Rejected(NO_CARGO_SHIPS);
            }
            Optional<OrderSheet> existing = sheets.findByEmpireAndTurn(seat.empire(), seat.turn());
            Optional<CargoOrigin> from = cargo.of(seat.empire(), seat.turn(), existing).origin(origin);
            if (from.isEmpty()) {
                return new OrderResult.Rejected(NOT_AN_ORIGIN.formatted(origin));
            }
            if (destination == origin) {
                return new OrderResult.Rejected(SAME_PLANET);
            }
            if (from.get().destinations().stream().noneMatch(d -> d.planet() == destination)) {
                return new OrderResult.Rejected("There is no planet " + destination + ".");
            }
            Optional<CargoType> type = cargoTypes.findById(cargoType);
            if (type.isEmpty()) {
                return new OrderResult.Rejected("There is no cargo type " + cargoType + ".");
            }
            OrderSheet sheet = sheetFor(seat);
            CargoOrder order = new CargoOrder();
            order.setOriginPlanet(origin);
            order.setCargoType(type.get());
            order.setShipCount(ships);
            order.setDestinationPlanet(destination);
            sheet.addCargoOrder(order);
            return changed(sheet);
        });
    }

    /**
     * UC-016 Main Flow steps 2–5: the PV the empire declares to another empire. The value it
     * already declares removes the order (BR-04); more than one step is rejected (AF-1).
     */
    @Transactional
    public OrderResult saveRelation(int gameNumber, String username, int playerNumber, int value) {
        return change(gameNumber, username, seat -> {
            Optional<OrderSheet> existing = sheets.findByEmpireAndTurn(seat.empire(), seat.turn());
            Optional<DiplomacyRow> row = diplomacy.of(seat.empire(), seat.turn(), existing).stream()
                    .filter(r -> r.playerNumber() == playerNumber).findFirst();
            if (row.isEmpty()) {
                return new OrderResult.Rejected("There is no other empire " + playerNumber + "."); // AF-2
            }
            if (value < 0 || value > 2) {
                return new OrderResult.Rejected("PV is 0, 1 or 2."); // BR-01
            }
            if (!row.get().allowed(value)) {
                return new OrderResult.Rejected(ONE_STEP); // AF-1, BR-03
            }
            Empire target = empires.findByGameAndPlayerNumber(seat.empire().getGame(), playerNumber).orElseThrow();
            OrderSheet sheet = sheetFor(seat);
            Optional<RelationOrder> order = DiplomacyPlanner.order(sheet, target);
            if (value == row.get().declared()) {
                order.ifPresent(sheet::removeRelationOrder);
            } else if (order.isPresent()) {
                order.get().setNewValue(value);
            } else {
                RelationOrder created = new RelationOrder();
                created.setTargetEmpire(target);
                created.setNewValue(value);
                sheet.addRelationOrder(created);
            }
            return changed(sheet);
        });
    }

    /** UC-017 Main Flow step 2, BR-01: any owned planet; the current one removes the order. */
    @Transactional
    public OrderResult saveHomePlanet(int gameNumber, String username, int planet) {
        return change(gameNumber, username, seat -> {
            SpecialOrders now = special.of(seat.empire(), seat.turn(), sheets.findByEmpireAndTurn(seat.empire(), seat.turn()));
            if (now.ownPlanets().stream().noneMatch(p -> p.number() == planet)) {
                return new OrderResult.Rejected("You do not own planet " + planet + ".");
            }
            OrderSheet sheet = sheetFor(seat);
            if (planet == now.homePlanet()) {
                sheet.setHomePlanetOrder(null);
            } else if (sheet.getHomePlanetOrder() != null) {
                sheet.getHomePlanetOrder().setPlanetNumber(planet);
            } else {
                HomePlanetOrder order = new HomePlanetOrder();
                order.setPlanetNumber(planet);
                sheet.setHomePlanetOrder(order);
            }
            return changed(sheet);
        });
    }

    /**
     * UC-017 Main Flow step 3: a new name for the ruler, the empire or a planet (planet is
     * null unless the target is PLANET). An empty name or the current one removes the order;
     * more than 15 characters is rejected (AF-2). Planets not owned get a pre-emptive rename
     * (AF-3).
     */
    @Transactional
    public OrderResult saveName(int gameNumber, String username, RenameTarget target, Integer planet, String name) {
        return change(gameNumber, username, seat -> {
            String value = name == null ? "" : name.strip();
            if (value.length() > SpecialOrders.MAX_NAME) {
                return new OrderResult.Rejected(NAME_TOO_LONG);
            }
            SpecialOrders now = special.of(seat.empire(), seat.turn(), sheets.findByEmpireAndTurn(seat.empire(), seat.turn()));
            String current;
            if (target == RenameTarget.PLANET) {
                Optional<PlanetChoice> choice = planet == null ? Optional.empty() : now.planet(planet);
                if (choice.isEmpty()) {
                    return new OrderResult.Rejected("There is no planet " + planet + ".");
                }
                current = choice.get().name();
            } else {
                current = target == RenameTarget.RULER ? now.ruler() : now.empire();
            }
            Integer planetNumber = target == RenameTarget.PLANET ? planet : null;
            OrderSheet sheet = sheetFor(seat);
            Optional<RenameOrder> order = sheet.getRenameOrders().stream()
                    .filter(r -> r.getTarget() == target && Objects.equals(r.getPlanetNumber(), planetNumber)).findFirst();
            if (value.isEmpty() || value.equals(current)) {
                order.ifPresent(sheet::removeRenameOrder);
            } else if (order.isPresent()) {
                if (!value.equals(order.get().getNewName())) {
                    order.get().setRejected(false); // UC-025 AF-2: a new name is reviewed again
                }
                order.get().setNewName(value);
            } else {
                RenameOrder created = new RenameOrder();
                created.setTarget(target);
                created.setPlanetNumber(planetNumber);
                created.setNewName(value);
                sheet.addRenameOrder(created);
            }
            return changed(sheet);
        });
    }

    /**
     * UC-017 Main Flow steps 4–7: one more PP spending. Spying costs 7 PP on any planet, PR
     * research needs an own planet; the total may not exceed the PP available (AF-1, BR-07).
     */
    @Transactional
    public OrderResult addPoints(int gameNumber, String username, PoliticalPointsAction action, Integer planet,
                                 int points) {
        return change(gameNumber, username, seat -> {
            SpecialOrders now = special.of(seat.empire(), seat.turn(), sheets.findByEmpireAndTurn(seat.empire(), seat.turn()));
            int cost = action == PoliticalPointsAction.SPY ? Economy.SPY_COST : points;
            if (cost < 1) {
                return new OrderResult.Rejected("Spend at least 1 PP.");
            }
            boolean needsPlanet = action == PoliticalPointsAction.SPY || action == PoliticalPointsAction.RESEARCH_PR;
            if (needsPlanet && (planet == null || now.planet(planet).isEmpty())) {
                return new OrderResult.Rejected("Pick a planet.");
            }
            if (action == PoliticalPointsAction.RESEARCH_PR && !now.planet(planet).orElseThrow().own()) {
                return new OrderResult.Rejected("PR research needs a planet you own.");
            }
            if (cost > now.left()) {
                return new OrderResult.Rejected(NOT_ENOUGH_PP.formatted(Math.max(0, now.left()), now.politicalPoints()));
            }
            OrderSheet sheet = sheetFor(seat);
            PoliticalPointsOrder order = new PoliticalPointsOrder();
            order.setAction(action);
            order.setPlanetNumber(needsPlanet ? planet : null);
            order.setPoints(cost);
            sheet.addPoliticalPointsOrder(order);
            return changed(sheet);
        });
    }

    /** UC-017: takes back one PP spending. */
    @Transactional
    public OrderResult removePoints(int gameNumber, String username, long id) {
        return change(gameNumber, username, seat -> {
            Optional<OrderSheet> sheet = sheets.findByEmpireAndTurn(seat.empire(), seat.turn());
            Optional<PoliticalPointsOrder> order = sheet.stream().flatMap(s -> s.getPoliticalPointsOrders().stream())
                    .filter(o -> o.getId() == id).findFirst();
            if (order.isEmpty()) {
                return new OrderResult.Rejected("This order no longer exists.");
            }
            sheet.get().removePoliticalPointsOrder(order.get());
            return changed(sheet.get());
        });
    }

    /** UC-015: takes back one cargo order. */
    @Transactional
    public OrderResult removeCargo(int gameNumber, String username, long cargoId) {
        return change(gameNumber, username, seat -> {
            Optional<OrderSheet> sheet = sheets.findByEmpireAndTurn(seat.empire(), seat.turn());
            Optional<CargoOrder> order = sheet.stream().flatMap(s -> s.getCargoOrders().stream())
                    .filter(o -> o.getId() == cargoId).findFirst();
            if (order.isEmpty()) {
                return new OrderResult.Rejected("This cargo order no longer exists.");
            }
            sheet.get().removeCargoOrder(order.get());
            return changed(sheet.get());
        });
    }

    /**
     * Any change to the sheet's orders (AF-2): a submitted sheet stays submitted and
     * submitted_at moves to the time of the change. Section use cases call this after
     * changing their orders.
     */
    OrderResult changed(OrderSheet sheet) {
        boolean submitted = sheet.getStatus() == OrderSheetStatus.SUBMITTED;
        if (submitted) {
            sheet.setSubmittedAt(Instant.now(clock));
        }
        sheets.save(sheet);
        log.atLevel(sheet.getEmpire().getBotType() == null ? Level.INFO : Level.DEBUG) // a bot changes many orders per turn
                .log("Player {} updated {} orders for turn {} of game {}", sheet.getEmpire().getPlayerNumber(),
                        submitted ? "submitted" : "draft", sheet.getTurn().getTurnNumber(),
                        sheet.getTurn().getGame().getGameNumber());
        return new OrderResult.Saved(submitted);
    }

    /**
     * UC-018 Main Flow steps 1, 2, 5 and 6: the press of this turn, stored unpublished. An empty
     * text removes it; more than 8 lines is rejected (AF-1); the signature is the player's own
     * name or a pseudonym, never another player's name (BR-02). Press is not part of the order
     * sheet, so a submitted sheet stays submitted.
     */
    @Transactional
    public OrderResult savePress(int gameNumber, String username, String body, String signature) {
        return change(gameNumber, username, seat -> {
            String text = body == null ? "" : body.stripTrailing();
            String sign = signature == null ? "" : signature.strip();
            int lines = PressOrders.lines(text);
            if (lines > PressOrders.MAX_LINES) {
                return new OrderResult.Rejected(PRESS_TOO_LONG.formatted(lines));
            }
            if (sign.length() > PressOrders.MAX_SIGNATURE) {
                return new OrderResult.Rejected(SIGNATURE_TOO_LONG);
            }
            if (othersNames(seat).contains(sign.toLowerCase(Locale.ROOT))) {
                return new OrderResult.Rejected(OTHER_PLAYERS_NAME);
            }
            Optional<NewsItem> existing = press.press(seat.empire(), seat.turn());
            if (text.isBlank()) {
                existing.ifPresent(news::delete);
                return new OrderResult.Saved(false);
            }
            NewsItem item = existing.orElseGet(() -> {
                NewsItem created = new NewsItem();
                created.setGame(seat.empire().getGame());
                created.setTurn(seat.turn());
                created.setSource(NewsSource.PLAYER);
                created.setCategory(NewsCategory.PRESS);
                created.setAuthorEmpire(seat.empire());
                created.setReviewStatus(ReviewStatus.PENDING);
                return created;
            });
            String signed = sign.isEmpty() ? null : sign;
            if (item.getReviewStatus() == ReviewStatus.REJECTED
                    && (!text.equals(item.getBody()) || !Objects.equals(signed, item.getSignature()))) {
                item.setReviewStatus(ReviewStatus.PENDING); // UC-025 AF-1: a changed text is reviewed again
                item.setRejectionReason(null);
            }
            item.setBody(text);
            item.setSignature(signed);
            news.save(item);
            return new OrderResult.Saved(false);
        });
    }

    /** BR-02: the rulers' names and user names of the other players, in lower case. */
    private Set<String> othersNames(Seat seat) {
        Set<String> names = new HashSet<>();
        Map<Integer, String> rulers = press.rulers(seat.empire(), seat.turn());
        for (Empire other : empires.findByGameOrderByPlayerNumber(seat.empire().getGame())) {
            if (!other.getId().equals(seat.empire().getId())) {
                names.add(PressPlanner.ruler(rulers, other).toLowerCase(Locale.ROOT));
                if (other.getUser() != null) {
                    names.add(other.getUser().getUsername().toLowerCase(Locale.ROOT));
                }
            }
        }
        return names;
    }

    /**
     * UC-018 Main Flow steps 3–6: a secret message to another empire still in the game (AF-3),
     * queued for the next report or, if express, delivered at once (AF-2, BR-04).
     */
    @Transactional
    public OrderResult sendMessage(int gameNumber, String username, int recipient, String body, boolean showSender,
                                   boolean express) {
        return change(gameNumber, username, seat -> {
            String text = body == null ? "" : body.strip();
            if (text.isEmpty()) {
                return new OrderResult.Rejected(EMPTY_MESSAGE);
            }
            if (text.length() > PressOrders.MAX_MESSAGE) {
                return new OrderResult.Rejected(MESSAGE_TOO_LONG);
            }
            Optional<Empire> to = empires.findByGameAndPlayerNumber(seat.empire().getGame(), recipient)
                    .filter(e -> e.getStatus() == EmpireStatus.ACTIVE && !e.getId().equals(seat.empire().getId()));
            if (to.isEmpty()) {
                return new OrderResult.Rejected(NO_RECIPIENT);
            }
            SecretMessage message = new SecretMessage();
            message.setGame(seat.empire().getGame());
            message.setTurn(seat.turn());
            message.setSenderEmpire(seat.empire());
            message.setRecipientEmpire(to.get());
            message.setBody(text);
            message.setShowSender(showSender);
            message.setExpress(express);
            message.setDeliveredAt(express ? Instant.now(clock) : null);
            messages.save(message);
            return new OrderResult.Saved(false);
        });
    }

    /** A queued message can be taken back until the deadline; an express one is already delivered. */
    @Transactional
    public OrderResult removeMessage(int gameNumber, String username, long messageId) {
        return change(gameNumber, username, seat -> {
            Optional<SecretMessage> message = messages.findById(messageId)
                    .filter(m -> m.getSenderEmpire().getId().equals(seat.empire().getId())
                            && m.getTurn().getId().equals(seat.turn().getId()));
            if (message.isEmpty()) {
                return new OrderResult.NotFound();
            }
            if (message.get().getDeliveredAt() != null) {
                return new OrderResult.Rejected(ALREADY_DELIVERED);
            }
            messages.delete(message.get());
            return new OrderResult.Saved(false);
        });
    }

    private OrderResult change(int gameNumber, String username, Function<Seat, OrderResult> action) {
        Optional<Seat> seat = seat(gameNumber, username);
        if (seat.isEmpty()) {
            return new OrderResult.NotFound();
        }
        if (!editable(seat.get().turn())) {
            return new OrderResult.Locked(seat.get().turn().getTurnNumber()); // AF-4
        }
        return action.apply(seat.get());
    }

    /** BR-01: the turn is OPEN and its deadline has not passed (server time). */
    private boolean editable(GameTurn turn) {
        return schedule.ordersOpen(turn.getGame(), turn);
    }

    /** BR-04: one sheet per empire and turn, created with the first change. */
    private OrderSheet sheetFor(Seat seat) {
        return sheets.findByEmpireAndTurn(seat.empire(), seat.turn()).orElseGet(() -> {
            OrderSheet sheet = new OrderSheet();
            sheet.setEmpire(seat.empire());
            sheet.setTurn(seat.turn());
            sheet.setStatus(OrderSheetStatus.DRAFT);
            return sheet;
        });
    }

    /** The user's empire, or while a bot plays (UC-034 BR-03) the bot's own empire. */
    private Optional<Seat> seat(int gameNumber, String username) {
        Optional<Game> game = games.findByGameNumber(gameNumber).filter(g -> g.getStatus() == GameStatus.ACTIVE);
        if (game.isEmpty()) {
            return Optional.empty();
        }
        Optional<Empire> mine = BotSeat.acting().isPresent()
                ? BotSeat.acting().flatMap(empires::findById)
                        .filter(e -> e.isBot() && e.getGame().getId().equals(game.get().getId()))
                : Optional.ofNullable(username).flatMap(name -> users.findByUsernameKey(AppUser.usernameKey(name)))
                        .flatMap(user -> empires.findByGameAndUser(game.get(), user));
        return mine.filter(e -> e.getStatus() == EmpireStatus.ACTIVE)
                .flatMap(empire -> turns.findTopByGameOrderByTurnNumberDesc(game.get())
                        .filter(t -> t.getStatus() != TurnStatus.EVALUATED)
                        .map(turn -> new Seat(empire, turn)));
    }

    private List<OrderIssue> issues(Seat seat) {
        Optional<OrderSheet> sheet = sheets.findByEmpireAndTurn(seat.empire(), seat.turn());
        return checks.stream().flatMap(c -> c.check(seat.empire(), seat.turn(), sheet).stream()).toList();
    }

    private OrderSheetState state(Seat seat) {
        return state(seat, editable(seat.turn()), issues(seat));
    }

    /**
     * UC-007 Main Flow step 5: an empire's order sheet as its player sees it, read-only, for the
     * game's own game master (BR-01, BR-02). Drafts are included. Issues are checked for the
     * current turn only. Empty for anyone else, a game in set-up, or a turn without orders yet.
     *
     * @param turnNumber the turn; null for the current (latest) one
     */
    @Transactional(readOnly = true)
    public Optional<OrderSheetState> stateForGameMaster(int gameNumber, String username, int playerNumber, Integer turnNumber) {
        Optional<Game> game = games.findByGameNumber(gameNumber).filter(g -> g.getStatus() != GameStatus.SETUP)
                .filter(g -> username != null && g.getGameMaster().getUsernameKey().equals(AppUser.usernameKey(username)));
        Optional<Empire> empire = game.flatMap(g -> empires.findByGameOrderByPlayerNumber(g).stream()
                .filter(e -> e.getPlayerNumber() == playerNumber).findFirst());
        Optional<GameTurn> turn = game.flatMap(g -> turnNumber == null ? turns.findTopByGameOrderByTurnNumberDesc(g)
                : turns.findByGameAndTurnNumber(g, turnNumber)).filter(t -> t.getTurnNumber() > 0);
        if (empire.isEmpty() || turn.isEmpty()) {
            return Optional.empty();
        }
        Seat seat = new Seat(empire.get(), turn.get());
        boolean current = turn.get().getStatus() == TurnStatus.OPEN || turn.get().getStatus() == TurnStatus.EVALUATING;
        return Optional.of(state(seat, false, current ? issues(seat) : List.of()));
    }

    /** UC-007 Main Flow step 5: the turns with orders to look at, newest first (turn 0 has none). */
    @Transactional(readOnly = true)
    public List<Integer> orderTurns(int gameNumber) {
        return games.findByGameNumber(gameNumber).map(g -> turns.findByGameOrderByTurnNumber(g).stream()
                .map(GameTurn::getTurnNumber).filter(n -> n > 0).sorted(Comparator.reverseOrder()).toList()).orElse(List.of());
    }

    private OrderSheetState state(Seat seat, boolean editable, List<OrderIssue> issues) {
        Game game = seat.empire().getGame();
        Optional<OrderSheet> sheet = sheets.findByEmpireAndTurn(seat.empire(), seat.turn());
        CargoPlan loading = cargo.of(seat.empire(), seat.turn(), sheet);
        List<BallotItem> ballots = votes.findByGameAndStatus(game, VoteStatus.OPEN).stream()
                .filter(v -> votable(v, seat.turn()))
                .sorted(Comparator.comparing((Vote v) -> v.getVoteType() != VoteType.GAME_LENGTH).thenComparing(Vote::getId))
                .map(v -> new BallotItem(v.getId(), v.getVoteType(), v.getQuestion(), v.getMinValue(), v.getMaxValue(),
                        sheet.stream().flatMap(s -> s.getVoteBallots().stream())
                                .filter(b -> b.getVote().getId().equals(v.getId()))
                                .map(VoteBallot::getBallotValue).findFirst().orElse(null)))
                .toList();
        String ruler = turns.findByGameOrderByTurnNumber(game).reversed().stream()
                .map(t -> empireStates.findByEmpireAndTurn(seat.empire(), t)).flatMap(Optional::stream)
                .map(EmpireTurnState::getRulerName).findFirst().orElse("Ruler " + seat.empire().getPlayerNumber());
        return new OrderSheetState(game.getGameNumber(), game.getName(), ruler, seat.empire().getPlayerNumber(),
                seat.turn().getTurnNumber(), seat.turn().getDeadline(),
                schedule.earlyStart(game, seat.turn()).orElse(null), sheet.map(OrderSheet::getStatus).orElse(null),
                sheet.map(OrderSheet::getSubmittedAt).orElse(null), editable,
                production.of(seat.empire(), seat.turn(), sheet, loading), flights.of(seat.empire(), seat.turn(), sheet, loading),
                loading, diplomacy.of(seat.empire(), seat.turn(), sheet), special.of(seat.empire(), seat.turn(), sheet),
                press.of(seat.empire(), seat.turn()), ballots, requests(seat), issues);
    }

    /** A vote asked in a turn is voted on in the next one (AF-1, AF-2). */
    private static boolean votable(Vote vote, GameTurn turn) {
        return vote.getOpenedInTurn() < turn.getTurnNumber();
    }
}
