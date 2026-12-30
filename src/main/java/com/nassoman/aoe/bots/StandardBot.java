package com.nassoman.aoe.bots;

import com.nassoman.aoe.evaluation.Economy;
import com.nassoman.aoe.model.galaxy.CargoGood;
import com.nassoman.aoe.model.orders.PoliticalPointsAction;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.nassoman.aoe.model.vote.VoteType;
import com.nassoman.aoe.orders.BallotItem;
import com.nassoman.aoe.orders.CargoKind;
import com.nassoman.aoe.orders.CargoOrigin;
import com.nassoman.aoe.orders.DiplomacyRow;
import com.nassoman.aoe.orders.FlightOrbit;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetState;
import com.nassoman.aoe.orders.PlanetStock;
import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.orders.ProductionItem;
import com.nassoman.aoe.orders.ProductionPlan;
import com.nassoman.aoe.orders.ProductionPlanet;
import com.nassoman.aoe.report.TurnReport;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * The bots' way of playing to win (UC-034 BR-04): grow the economy, take the neutral planets
 * nearby, ally with distant empires and go to war with a weak neighbour when nothing else is
 * left to take. A {@link Style} tunes how bold and how thrifty a bot type is.
 */
abstract class StandardBot implements BotType {

    /**
     * @param margin         attack only with this much more strength than the estimated defence
     * @param garrison       share of the FI that stays at a planet
     * @param fightersPerTr  FI built per TR
     * @param shipShare      share of a planet's A spent on ships once the economy runs
     * @param maxWars        wars the bot starts on its own
     * @param extraPdu       PDU kept above HD
     * @param range          the farthest distance step the bot attacks
     * @param research       what spare PP go into
     * @param warFromTurn    the first turn the bot may start a war on its own
     * @param opportunist    starts wars even while neutral planets are still in reach
     */
    record Style(double margin, double garrison, int fightersPerTr, double shipShare, int maxWars, int extraPdu, int range,
                 PoliticalPointsAction research, int warFromTurn, boolean opportunist) {
    }

    /** Words that make a message an offer of friendship, or a threat (BR-04). */
    static final List<String> FRIENDLY = List.of("allian", "ally", "allie", "peace", "friend", "cooperat", "pact",
            "together", "truce", "trade");
    static final List<String> HOSTILE = List.of("war", "attack", "destroy", "surrender", "threat", "crush", "invade",
            "conquer", "die", "submit");

    abstract Style style();

    @Override
    public void play(BotTurn turn) {
        new Move(turn, style()).play();
    }

    /** One turn's thinking. */
    private static final class Move {

        private final BotTurn turn;
        private final Style style;
        private final TurnReport report;
        private final RandomGenerator random;
        private final Knowledge known;
        private final int me;
        private final int turnNumber;
        private final Map<Integer, String> rulers = new HashMap<>();
        private final Map<Integer, Integer> declaring = new HashMap<>();
        private final Set<Integer> friends = new HashSet<>();
        private final Set<Integer> enemies = new HashSet<>();
        private final Set<Integer> wars = new HashSet<>();
        private OrderSheetState sheet;

        Move(BotTurn turn, Style style) {
            this.turn = turn;
            this.style = style;
            this.report = turn.report();
            this.random = turn.random();
            this.sheet = turn.sheet();
            this.known = Knowledge.of(turn);
            this.me = report.playerNumber();
            this.turnNumber = sheet.turnNumber();
            report.relations().forEach(r -> rulers.put(r.playerNumber(), r.rulerName()));
            sheet.diplomacy().forEach(d -> declaring.put(d.playerNumber(), d.declaring()));
        }

        void play() {
            names();
            readMessages();
            diplomacy();
            votes();
            production();
            cargo();
            sheet = turn.refresh();
            flights();
            points();
            press();
        }

        // --- Names (BR-03: renaming in the first turn) ------------------------------------

        private void names() {
            if (!report.rulerName().equals("Ruler " + me) || sheet.special().orderedRuler() != null) {
                return;
            }
            Set<String> taken = new HashSet<>();
            rulers.values().forEach(r -> taken.add(r.toLowerCase(Locale.ROOT)));
            pick(BotWriting.RULERS, taken).ifPresent(name -> turn.rename(RenameTarget.RULER, null, name));
            pick(BotWriting.EMPIRES, Set.of()).ifPresent(name -> turn.rename(RenameTarget.EMPIRE, null, name));
        }

        private Optional<String> pick(List<String> names, Set<String> taken) {
            List<String> free = names.stream().filter(n -> !taken.contains(n.toLowerCase(Locale.ROOT))).toList();
            return free.isEmpty() ? Optional.empty() : Optional.of(free.get(random.nextInt(free.size())));
        }

        // --- Messages and diplomacy (BR-04) -----------------------------------------------

        private final Map<Integer, String> replies = new HashMap<>();

        private void readMessages() {
            for (TurnReport.Message message : report.messages()) {
                Optional<Integer> sender = report.relations().stream()
                        .filter(r -> r.rulerName().equalsIgnoreCase(message.sender()) && r.playerNumber() != me)
                        .map(TurnReport.Relation::playerNumber).findFirst();
                if (sender.isEmpty()) {
                    continue; // an unknown sender cannot be answered
                }
                String text = message.body().toLowerCase(Locale.ROOT);
                boolean hostile = HOSTILE.stream().anyMatch(text::contains);
                boolean friendly = !hostile && FRIENDLY.stream().anyMatch(text::contains);
                if (friendly) {
                    friends.add(sender.get());
                    replies.put(sender.get(), BotWriting.acceptFriendship(report.empireName(), random));
                } else if (hostile) {
                    enemies.add(sender.get());
                    replies.put(sender.get(), BotWriting.answerThreat(report.empireName(), random));
                }
            }
        }

        private int pv(int player) {
            return report.relations().stream().filter(r -> r.playerNumber() == player)
                    .mapToInt(TurnReport.Relation::pv).findFirst().orElse(1);
        }

        private List<Integer> others() {
            Set<Integer> inGame = new HashSet<>();
            report.gnp().forEach(g -> inGame.add(g.playerNumber()));
            return sheet.diplomacy().stream().map(DiplomacyRow::playerNumber)
                    .filter(p -> p != me && (inGame.isEmpty() || inGame.contains(p))).toList();
        }

        private void diplomacy() {
            int recent = turnNumber - 3;
            for (int other : others()) {
                if (known.attackedSince(other, recent)) {
                    enemies.add(other);
                }
                if (pv(other) == 0 && declaring.getOrDefault(other, 1) == 0) {
                    wars.add(other);
                }
            }
            friends.removeAll(enemies);
            wars.removeIf(friends::contains);
            enemies.forEach(wars::add);
            if (wars.size() < style.maxWars && turnNumber >= style.warFromTurn
                    && (style.opportunist || nearestNeutral() > style.range)) {
                victim().ifPresent(wars::add);
            }
            for (int other : others()) {
                DiplomacyRow row = sheet.diplomacy().stream().filter(d -> d.playerNumber() == other).findFirst().orElseThrow();
                int want = wars.contains(other) ? 0 : 2;
                int next = row.declared() + Integer.signum(want - row.declared());
                if (next != row.declaring() && row.allowed(next) && affordable(other, next)) {
                    if (turn.relation(other, next) instanceof OrderResult.Saved) {
                        declaring.put(other, next);
                    }
                }
            }
            wars.removeIf(w -> declaring.getOrDefault(w, 1) != 0 && pv(w) != 0);
        }

        /** BR-07 of UC-017: PP below 0 make every planet revolt, so wars must stay affordable. */
        private boolean affordable(int other, int next) {
            if (next != 0 || pv(other) == 0) {
                return true;
            }
            long allies = report.relations().stream().filter(r -> r.playerNumber() != me && r.pv() == 2).count();
            long atWar = report.relations().stream().filter(r -> r.playerNumber() != me && r.pv() == 0).count();
            return report.status().politicalPoints() + allies - atWar - 1 >= 1;
        }

        /**
         * The neighbour with the most planets near the bot's, preferring the weak. Once chosen it
         * stays the victim: the bot already declares less to it than to anyone else.
         */
        private Optional<Integer> victim() {
            Map<Integer, Double> pressure = new HashMap<>();
            List<Integer> mine = ownPlanets();
            known.planets().forEach((planet, seen) -> {
                if (seen.owner() > 0 && seen.owner() != me && !friends.contains(seen.owner()) && !wars.contains(seen.owner())) {
                    int distance = mine.stream().mapToInt(p -> turn.distance(p, planet)).min().orElse(9);
                    if (distance <= style.range) {
                        pressure.merge(seen.owner(), 1.0 / (distance + 1), Double::sum);
                    }
                }
            });
            return pressure.entrySet().stream()
                    .filter(e -> others().contains(e.getKey()))
                    .min(Comparator.comparingInt((Map.Entry<Integer, Double> e) -> declaring.getOrDefault(e.getKey(), 1))
                            .thenComparing(Comparator.comparingDouble(
                                    (Map.Entry<Integer, Double> e) -> e.getValue() * (1 + gnpPosition(e.getKey()) / 8.0)).reversed()))
                    .map(Map.Entry::getKey);
        }

        private int gnpPosition(int player) {
            return report.gnp().stream().filter(g -> g.playerNumber() == player).mapToInt(TurnReport.Gnp::position)
                    .findFirst().orElse(4);
        }

        private List<Integer> ownPlanets() {
            return report.planets().stream().map(TurnReport.Planet::number).toList();
        }

        private int nearestNeutral() {
            List<Integer> mine = ownPlanets();
            return known.planets().entrySet().stream().filter(e -> e.getValue().owner() == 0)
                    .mapToInt(e -> mine.stream().mapToInt(p -> turn.distance(p, e.getKey())).min().orElse(9))
                    .min().orElse(9);
        }

        // --- Votes (UC-019) ---------------------------------------------------------------

        private void votes() {
            int position = gnpPosition(me);
            for (BallotItem ballot : sheet.ballots()) {
                int value = switch (ballot.type()) {
                    case GAME_LENGTH -> position <= 2 ? ballot.min() + (ballot.max() - ballot.min()) / 4
                            : position >= 6 ? ballot.max() : (ballot.min() + ballot.max()) / 2;
                    case EXTENSION -> position <= 2 ? ballot.min() : ballot.max();
                    case ABORT -> ballot.min();
                    case RULE_QUESTION -> ballot.min() + random.nextInt(ballot.max() - ballot.min() + 1);
                };
                if (ballot.value() == null || ballot.value() != value) {
                    turn.ballot(ballot.voteId(), value);
                }
            }
        }

        // --- Production (UC-013) ----------------------------------------------------------

        private void production() {
            Map<Integer, TurnReport.Planet> planets = new HashMap<>();
            report.planets().forEach(p -> planets.put(p.number(), p));
            for (ProductionPlanet planet : sheet.production()) {
                turn.checkTime();
                TurnReport.Planet seen = planets.get(planet.number());
                if (seen == null) {
                    continue;
                }
                Production wanted = plan(planet.stock(), seen, planet.number() == sheet.special().homePlanet());
                Production built = ProductionPlan.of(planet.stock(), wanted).built();
                if (!built.isEmpty() && !built.equals(planet.ordered())) {
                    turn.production(planet.number(), built);
                }
            }
        }

        private Production plan(PlanetStock stock, TurnReport.Planet planet, boolean home) {
            EnumMap<ProductionItem, Integer> amounts = new EnumMap<>(ProductionItem.class);
            int a = stock.workforce();
            double pr = planet.productionRate().doubleValue();

            // PDU: never below HD, which would let the planet revolt (UC-021 step 6), so the PDU missing up to HD
            // come first, whatever they cost; a freshly conquered planet has none left. Only the PDU above HD
            // stay within 40 % of the workforce.
            int cost = ProductionItem.PDU.workforce();
            int missing = Math.max(0, stock.homeDefense() - stock.pdu());
            int wanted = Math.max(0, stock.homeDefense() + style.extraPdu + (known.threatened(planet.number()) ? 2 : 0)
                    + (home ? 1 : 0) - stock.pdu());
            int pdu = Math.min(Math.min(wanted, Math.max(missing, (int) (a * 0.4) / cost)), a / cost);
            amounts.put(ProductionItem.PDU, pdu);
            a -= pdu * ProductionItem.PDU.workforce();

            // Ships, in the bot's ratio, as far as yards, goods and the ship budget go.
            double share = turnNumber <= 3 ? style.shipShare / 2 : style.shipShare;
            int budget = (int) (a * share);
            int fuel = stock.fuel();
            int ore = stock.ore();
            int rare = stock.rare();
            int fi = 0;
            int tr = 0;
            boolean progress = true;
            while (progress) {
                progress = false;
                boolean wantTr = tr * style.fightersPerTr < fi;
                for (ProductionItem item : wantTr ? List.of(ProductionItem.TR, ProductionItem.FI)
                        : List.of(ProductionItem.FI, ProductionItem.TR)) {
                    int yards = item == ProductionItem.FI ? stock.fighterYards() - fi : stock.transporterYards() - tr;
                    if (yards > 0 && budget >= item.workforce() && fuel >= item.fuel() && ore >= item.ore()
                            && rare >= item.rare()) {
                        budget -= item.workforce();
                        fuel -= item.fuel();
                        ore -= item.ore();
                        rare -= item.rare();
                        if (item == ProductionItem.FI) {
                            fi++;
                        } else {
                            tr++;
                        }
                        progress = true;
                        break;
                    }
                }
            }
            amounts.put(ProductionItem.FI, fi);
            amounts.put(ProductionItem.TR, tr);
            a -= fi * ProductionItem.FI.workforce() + tr * ProductionItem.TR.workforce();

            // The rest builds the economy: plants for what the yards need, then more yards.
            int fp = planet.fuelPlants();
            int op = planet.orePlants();
            int rp = planet.rarePlants();
            int fy = stock.fighterYards();
            int ty = stock.transporterYards();
            int fyCap = 8 + 2 * turnNumber;
            for (int guard = 0; guard < 400 && a >= ProductionItem.OP.workforce(); guard++) {
                double rareGap = (3.0 * fy + ty) - rp * pr;
                double fuelGap = (fy + 2.0 * ty) - fp * pr;
                double oreGap = (fy + 3.0 * ty) - op * pr;
                ProductionItem next;
                if (rareGap >= fuelGap && rareGap >= oreGap && rareGap > 0) {
                    next = ProductionItem.RP;
                } else if (fuelGap >= oreGap && fuelGap > 0) {
                    next = ProductionItem.FP;
                } else if (oreGap > 0) {
                    next = ProductionItem.OP;
                } else if (fy < fyCap && rare >= 3 * fy) {
                    next = ProductionItem.FY;
                } else if (ty * style.fightersPerTr < fy) {
                    next = ProductionItem.TY;
                } else {
                    next = List.of(ProductionItem.RP, ProductionItem.FP, ProductionItem.OP).get(guard % 3);
                }
                if (a < next.workforce()) {
                    next = ProductionItem.OP; // the cheapest
                    if (a < next.workforce()) {
                        break;
                    }
                }
                a -= next.workforce();
                amounts.merge(next, 1, Integer::sum);
                switch (next) {
                    case FP -> fp++;
                    case OP -> op++;
                    case RP -> rp++;
                    case FY -> fy++;
                    case TY -> ty++;
                    default -> { }
                }
            }
            return Production.of(amounts);
        }

        // --- Cargo (UC-015) ---------------------------------------------------------------

        /** Rare elements piling up where no yard uses them go to a planet with yards. */
        private void cargo() {
            Map<Integer, TurnReport.Planet> planets = new HashMap<>();
            report.planets().forEach(p -> planets.put(p.number(), p));
            Optional<CargoKind> rareKind = sheet.cargo().kinds().stream().filter(k -> k.good() == CargoGood.RARE)
                    .max(Comparator.comparingInt(CargoKind::perShip));
            if (rareKind.isEmpty()) {
                return;
            }
            for (CargoOrigin origin : sheet.cargo().origins()) {
                TurnReport.Planet from = planets.get(origin.planet());
                int rare = origin.goods().getOrDefault(CargoGood.RARE, 0);
                if (from == null || from.fighterYards() > 0 || rare < 40) {
                    continue;
                }
                Optional<TurnReport.Planet> to = report.planets().stream()
                        .filter(p -> p.number() != origin.planet() && p.fighterYards() > 0 && p.rare() < 3 * p.fighterYards())
                        .filter(p -> origin.destinations().stream().anyMatch(d -> d.planet() == p.number() && d.distance() <= 1))
                        .findFirst();
                int ships = Math.min(sheet.cargo().transportersLeft(origin.planet()) / 2, rare / rareKind.get().perShip());
                if (to.isPresent() && ships > 0) {
                    turn.cargo(origin.planet(), rareKind.get().code(), ships, to.get().number());
                }
            }
        }

        // --- Flights (UC-014) -------------------------------------------------------------

        private record Force(int fighters, int transporters) {
        }

        private record Target(int planet, int distance, int fighters, int transporters, double score) {
        }

        private void flights() {
            int fm = Math.max(50, report.status().fighterMorale());
            int tm = Math.max(50, report.status().transporterMorale());
            Map<Integer, Force> free = new HashMap<>();
            for (FlightOrbit orbit : sheet.flights().orbits()) {
                boolean home = orbit.planet() == sheet.special().homePlanet();
                double keep = style.garrison * (home ? 1.5 : 1) * (known.threatened(orbit.planet()) ? 2 : 1);
                int garrison = Math.max(2, (int) Math.ceil(orbit.fighters() * Math.min(1, keep)));
                free.put(orbit.planet(), new Force(Math.max(0, orbit.fightersLeft() - garrison), orbit.transportersLeft()));
            }
            Set<Integer> attacked = new HashSet<>();
            while (true) {
                turn.checkTime();
                Optional<Target> best = targets(free, fm, tm, attacked).stream().max(Comparator.comparingDouble(Target::score));
                if (best.isEmpty()) {
                    break;
                }
                attacked.add(best.get().planet());
                launch(best.get(), free);
            }
            stage(free);
        }

        private List<Target> targets(Map<Integer, Force> free, int fm, int tm, Set<Integer> attacked) {
            List<Target> targets = new ArrayList<>();
            for (Map.Entry<Integer, Knowledge.Seen> entry : known.planets().entrySet()) {
                int planet = entry.getKey();
                Knowledge.Seen seen = entry.getValue();
                if (seen.owner() == me || attacked.contains(planet) || !(seen.owner() == 0 || wars.contains(seen.owner()))) {
                    continue;
                }
                for (int distance = 0; distance <= style.range; distance++) {
                    int arrival = turnNumber + distance;
                    int fighters = 0;
                    int transporters = 0;
                    for (FlightOrbit orbit : sheet.flights().orbits()) {
                        Force force = free.getOrDefault(orbit.planet(), new Force(0, 0));
                        int step = distance;
                        if (orbit.destinations().stream().anyMatch(d -> d.planet() == planet && d.distance() == step)) {
                            fighters += force.fighters();
                            transporters += force.transporters();
                        }
                    }
                    int age = Math.max(0, arrival - seen.turn());
                    boolean neutral = seen.owner() == 0;
                    int morale = Math.min(250, seen.morale() + 10 * age);
                    double defenders = seen.fighters() + (neutral ? 1.2 : 3.0) * age + (neutral && seen.turn() == 0 ? 4 : 0);
                    double defence = Math.max(1, defenders) * 100 * Math.max(1, morale / 100.0);
                    double pdu = seen.pdu() + (neutral ? 0.2 : 0.5) * age;
                    int activeFi = (int) Math.ceil(style.margin * defence / fm);
                    double ad = Math.min(2.5, (double) activeFi * fm / defence); // UC-022 step 5
                    int needTr = (int) Math.ceil(1.15 * pdu * morale / (tm * ad)) + 1; // step 8: TR × TM% × AD > PDU × PM%
                    int needFi = activeFi + (needTr + 4) / 5; // step 3: escorts do not fight
                    if (fighters >= needFi && transporters >= needTr) {
                        BotTurn.RulebookPlanet rulebook = turn.rulebook().get(planet);
                        double value = 50 + rulebook.workforce() * rulebook.productionRate() + (neutral ? 0 : 40)
                                + (rulebook.home() ? 40 : 0);
                        targets.add(new Target(planet, distance, needFi, needTr,
                                value / (needFi + 2.0 * needTr + 1) / (1 + 0.5 * distance)));
                        break;
                    }
                }
            }
            return targets;
        }

        /** Sends the forces from the planets at the target's distance, the biggest first. */
        private void launch(Target target, Map<Integer, Force> free) {
            int fighters = target.fighters();
            int transporters = target.transporters();
            List<FlightOrbit> origins = sheet.flights().orbits().stream()
                    .filter(o -> o.destinations().stream().anyMatch(d -> d.planet() == target.planet() && d.distance() == target.distance()))
                    .sorted(Comparator.comparingInt((FlightOrbit o) -> free.get(o.planet()).fighters()).reversed())
                    .toList();
            for (FlightOrbit origin : origins) {
                Force force = free.get(origin.planet());
                int fi = Math.min(fighters, force.fighters());
                int tr = Math.min(transporters, force.transporters());
                if (fi + tr == 0) {
                    continue;
                }
                if (turn.flight(origin.planet(), target.planet(), fi, tr) instanceof OrderResult.Saved) {
                    free.put(origin.planet(), new Force(force.fighters() - fi, force.transporters() - tr));
                    fighters -= fi;
                    transporters -= tr;
                }
                if (fighters <= 0 && transporters <= 0) {
                    break;
                }
            }
        }

        /**
         * Idle ships gather at one own planet, the hub: the one closest to what there is to take,
         * and among those the one with the most ships. Together they can take what none could alone.
         */
        private void stage(Map<Integer, Force> free) {
            List<Integer> mine = ownPlanets();
            Map<Integer, Integer> front = new HashMap<>();
            for (int planet : mine) {
                front.put(planet, known.planets().entrySet().stream()
                        .filter(e -> e.getValue().owner() == 0 || wars.contains(e.getValue().owner()))
                        .mapToInt(e -> turn.distance(planet, e.getKey())).min().orElse(9));
            }
            Optional<Integer> hub = mine.stream().min(Comparator.comparingInt((Integer p) -> front.get(p))
                    .thenComparing(Comparator.comparingInt((Integer p) -> free.getOrDefault(p, new Force(0, 0)).fighters())
                            .reversed()));
            if (hub.isEmpty()) {
                return;
            }
            for (FlightOrbit orbit : sheet.flights().orbits()) {
                Force force = free.getOrDefault(orbit.planet(), new Force(0, 0));
                if (orbit.planet() == hub.get() || force.fighters() < 3) {
                    continue;
                }
                orbit.destinations().stream().filter(d -> d.planet() == hub.get() && d.distance() <= 1).findFirst()
                        .ifPresent(d -> turn.flight(orbit.planet(), d.planet(), force.fighters(), force.transporters()));
            }
        }

        // --- Political points (UC-017) ----------------------------------------------------

        private void points() {
            long allies = report.relations().stream().filter(r -> r.playerNumber() != me && r.pv() == 2).count();
            long atWar = report.relations().stream().filter(r -> r.playerNumber() != me && r.pv() == 0).count();
            int spare = (int) (sheet.special().left() + allies - atWar - 3); // what may go without risking a revolt
            if (spare >= Economy.SPY_COST) {
                Optional<Integer> stale = known.planets().entrySet().stream()
                        .filter(e -> e.getValue().owner() != me && turnNumber - e.getValue().turn() >= 3)
                        .filter(e -> ownPlanets().stream().anyMatch(p -> turn.distance(p, e.getKey()) <= 1))
                        .min(Comparator.comparingInt(e -> e.getValue().turn())).map(Map.Entry::getKey);
                if (stale.isPresent() && turn.points(PoliticalPointsAction.SPY, stale.get(),
                        Economy.SPY_COST) instanceof OrderResult.Saved) {
                    spare -= Economy.SPY_COST;
                }
            }
            if (spare >= 3) {
                Integer planet = style.research == PoliticalPointsAction.RESEARCH_PR
                        ? report.planets().stream().max(Comparator.comparingInt(TurnReport.Planet::workforce))
                                .map(TurnReport.Planet::number).orElse(null)
                        : null;
                if (style.research != PoliticalPointsAction.RESEARCH_PR || planet != null) {
                    turn.points(style.research, planet, spare);
                }
            }
        }

        // --- Press and messages (UC-018, BR-09) -------------------------------------------

        private void press() {
            replies.forEach(turn::message);
            if (turnNumber == 2) {
                others().stream().filter(o -> !wars.contains(o) && !replies.containsKey(o))
                        .sorted(Comparator.comparingInt(this::closeness).reversed()).limit(2)
                        .forEach(o -> turn.message(o, BotWriting.offerFriendship(report.empireName(), random)));
            }
            Optional<String> text = Optional.empty();
            if (turnNumber == 1) {
                text = Optional.of(BotWriting.greeting(name(sheet.special().orderedEmpire(), report.empireName()), random));
            } else if (!known.wonPlanets().isEmpty() && random.nextInt(3) == 0) {
                text = Optional.of(BotWriting.victory(report.empireName(), random));
            } else if (!wars.isEmpty() && random.nextInt(5) == 0) {
                text = Optional.of(BotWriting.warCry(report.empireName(), random));
            }
            text.ifPresent(body -> turn.press(body, name(sheet.special().orderedRuler(), report.rulerName())));
        }

        private static String name(String ordered, String current) {
            return ordered == null ? current : ordered;
        }

        /** How far the other empire's known planets are from the bot's: farther is safer to befriend. */
        private int closeness(int other) {
            List<Integer> mine = ownPlanets();
            return known.planets().entrySet().stream().filter(e -> e.getValue().owner() == other)
                    .mapToInt(e -> mine.stream().mapToInt(p -> turn.distance(p, e.getKey())).min().orElse(9))
                    .min().orElse(9);
        }
    }
}
