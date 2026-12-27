package com.nassoman.aoe.bots;

import com.nassoman.aoe.model.orders.PoliticalPointsAction;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetState;
import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.report.TurnReport;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * One bot's turn (UC-034 Main Flow steps 5–6): what its player would see, and the player's
 * orders. A bot learns about the game only from here (BR-02) and acts only through these
 * orders, which run the same checks as a player's (BR-03).
 */
public final class BotTurn {

    /**
     * A planet of the rulebook's planet table: the same in every game, so every player knows
     * it (UC-034 BR-02). It describes the start of a game, not the game as it is now.
     */
    public record RulebookPlanet(int number, String name, boolean home, Integer initialOwner, int workforce,
                                 double productionRate, int pdu, int fighters, int transporters) {
    }

    /** BR-10: the bot ran out of time. */
    static final class TimeUp extends RuntimeException {
        TimeUp() {
            super("The bot exceeded its time limit");
        }
    }

    /** The turn closed while the bot was playing; it stops quietly. */
    static final class Closed extends RuntimeException {
        Closed() {
            super("The turn is no longer open for orders");
        }
    }

    private final OrderSheetService orders;
    private final int gameNumber;
    private final TurnReport report;
    private final List<TurnReport> history;
    private final Map<Integer, RulebookPlanet> rulebook;
    private final Map<Integer, Map<Integer, Integer>> distances;
    private final RandomGenerator random;
    private final Clock clock;
    private final Instant timeLimit;
    private OrderSheetState sheet;

    BotTurn(OrderSheetService orders, int gameNumber, TurnReport report, List<TurnReport> history, OrderSheetState sheet,
            Map<Integer, RulebookPlanet> rulebook, Map<Integer, Map<Integer, Integer>> distances, RandomGenerator random,
            Clock clock, Instant timeLimit) {
        this.orders = orders;
        this.gameNumber = gameNumber;
        this.report = report;
        this.history = List.copyOf(history);
        this.sheet = sheet;
        this.rulebook = Map.copyOf(rulebook);
        this.distances = Map.copyOf(distances);
        this.random = random;
        this.clock = clock;
        this.timeLimit = timeLimit;
    }

    /** The latest turn report of the empire, as its player reads it. */
    public TurnReport report() {
        return report;
    }

    /** Earlier reports of the empire, oldest first (BR-02: what the bot saw before). */
    public List<TurnReport> history() {
        return history;
    }

    /** The order sheet of the open turn as its player sees it, with the orders given so far. */
    public OrderSheetState sheet() {
        return sheet;
    }

    /** Reads the order sheet again, e.g. to see the ships left after flights. */
    public OrderSheetState refresh() {
        checkTime();
        sheet = orders.state(gameNumber, null).orElseThrow(Closed::new);
        if (!sheet.editable()) {
            throw new Closed();
        }
        return sheet;
    }

    public Map<Integer, RulebookPlanet> rulebook() {
        return rulebook;
    }

    /** The distance step of the public galaxy map (0 = D … 3 = D+3); 0 for the same planet. */
    public int distance(int from, int to) {
        return from == to ? 0 : distances.getOrDefault(from, Map.of()).getOrDefault(to, Integer.MAX_VALUE);
    }

    /** BR-08: seeded by game, seat and turn. */
    public RandomGenerator random() {
        return random;
    }

    /** BR-10: call in long calculations; ends the bot's turn when its time is up. */
    public void checkTime() {
        if (Instant.now(clock).isAfter(timeLimit)) {
            throw new TimeUp();
        }
    }

    public OrderResult production(int planet, Production amounts) {
        checkTime();
        return checked(orders.saveProduction(gameNumber, null, planet, amounts));
    }

    public OrderResult flight(int origin, int destination, int fighters, int transporters) {
        checkTime();
        return checked(orders.addFlight(gameNumber, null, origin, destination, fighters, transporters));
    }

    public OrderResult cargo(int origin, String cargoType, int ships, int destination) {
        checkTime();
        return checked(orders.addCargo(gameNumber, null, origin, cargoType, ships, destination));
    }

    public OrderResult relation(int playerNumber, int value) {
        checkTime();
        return checked(orders.saveRelation(gameNumber, null, playerNumber, value));
    }

    public OrderResult rename(RenameTarget target, Integer planet, String name) {
        checkTime();
        return checked(orders.saveName(gameNumber, null, target, planet, name));
    }

    public OrderResult points(PoliticalPointsAction action, Integer planet, int points) {
        checkTime();
        return checked(orders.addPoints(gameNumber, null, action, planet, points));
    }

    public OrderResult ballot(long voteId, Integer value) {
        checkTime();
        return checked(orders.saveBallot(gameNumber, null, voteId, value));
    }

    public OrderResult press(String body, String signature) {
        checkTime();
        return checked(orders.savePress(gameNumber, null, body, signature));
    }

    public OrderResult message(int recipient, String body) {
        checkTime();
        return checked(orders.sendMessage(gameNumber, null, recipient, body, true, false));
    }

    /** Submits without the time check: after a failure, what was saved still counts (AF-6). */
    OrderResult submit() {
        return orders.submit(gameNumber, null);
    }

    private static OrderResult checked(OrderResult result) {
        if (result instanceof OrderResult.Locked || result instanceof OrderResult.NotFound) {
            throw new Closed();
        }
        return result;
    }
}
