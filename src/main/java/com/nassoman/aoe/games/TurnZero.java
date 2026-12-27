package com.nassoman.aoe.games;

import com.nassoman.aoe.evaluation.Economy;
import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.NewsSource;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.galaxy.PlanetCategory;
import com.nassoman.aoe.model.galaxy.PlanetTemplate;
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
import com.nassoman.aoe.model.vote.Vote;
import com.nassoman.aoe.model.vote.VoteStatus;
import com.nassoman.aoe.model.vote.VoteType;
import com.nassoman.aoe.model.waitinglist.HomePlanetPreference;
import com.nassoman.aoe.model.waitinglist.WaitingListEntry;
import com.nassoman.aoe.model.waitinglist.WaitingListStatus;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.report.GnpTable;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.galaxy.PlanetTemplateRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.game.PoliticalRelationRepository;
import com.nassoman.aoe.repository.vote.VoteRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.random.RandomGenerator;

/**
 * Builds the starting position of a game, "Auswertung Runde 0" (UC-011 Main Flow steps
 * 4–12, rulebook §8). Runs inside the caller's transaction.
 * <p>
 * All random decisions come from the game's seed, so a game's start can be reproduced.
 */
@Component
class TurnZero {

    /** BR-03: plants, stock piles and yards every planet starts with (§8). */
    static final int START_PLANTS = 3;
    static final int START_STOCK = 30;
    static final int START_FIGHTER_YARDS = 6;
    static final int START_TRANSPORTER_YARDS = 3;

    /** BR-04 (§4.42) */
    static final int HOME_MORALE = 150;
    static final int MORALE = 100;

    /** Main Flow step 9 */
    static final int START_SHIP_MORALE = 100;

    /** Main Flow step 10, BR-05 */
    static final int START_PV = 1;

    static final int MIN_GAME_LENGTH = 10;
    static final int MAX_GAME_LENGTH = com.nassoman.aoe.evaluation.Economy.MAX_GAME_LENGTH;
    static final String GAME_LENGTH_QUESTION = "How many turns should the game last?";

    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final PlanetTurnStateRepository planetStates;
    private final PoliticalRelationRepository relations;
    private final FleetRepository fleets;
    private final VoteRepository votes;
    private final NewsItemRepository news;
    private final PlanetTemplateRepository planets;
    private final NeutralStrategies strategies;
    private final GnpTable gnpTable;
    private final Clock clock;

    TurnZero(GameTurnRepository turns, EmpireRepository empires, EmpireTurnStateRepository empireStates,
             PlanetTurnStateRepository planetStates, PoliticalRelationRepository relations, FleetRepository fleets,
             VoteRepository votes, NewsItemRepository news, PlanetTemplateRepository planets,
             NeutralStrategies strategies, GnpTable gnpTable, Optional<Clock> clock) {
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.planetStates = planetStates;
        this.relations = relations;
        this.fleets = fleets;
        this.votes = votes;
        this.news = news;
        this.planets = planets;
        this.strategies = strategies;
        this.gnpTable = gnpTable;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    /**
     * @param seated the chosen waiting entries, in waiting-list order
     * @param bots   one bot type per remaining seat (UC-034 Main Flow step 4)
     */
    void create(Game game, List<WaitingListEntry> seated, List<String> bots, Instant deadline, String strategy,
                List<String> ruleQuestions) {
        Instant now = Instant.now(clock);
        Random random = new Random(game.getRandomSeed());

        // Step 4
        // UC-034 Main Flow step 4: bots come after the players and take what is left, by lot.
        List<List<Integer>> preferences = new ArrayList<>(seated.stream().map(entry -> entry.getPreferences().stream()
                .sorted(Comparator.comparingInt(HomePlanetPreference::getPreferenceRank))
                .map(HomePlanetPreference::getPlanetNumber).toList()).toList());
        bots.forEach(bot -> preferences.add(List.of()));
        List<Integer> homePlanets = assignHomePlanets(preferences, random);

        // Step 5
        game.setStatus(GameStatus.ACTIVE);
        game.setCurrentTurnNumber(0);
        game.setStartedAt(now);
        game.setNeutralStrategy(strategy);

        // Step 6: player number = home planet number
        Map<Integer, Empire> byPlayer = new HashMap<>();
        for (int i = 0; i < preferences.size(); i++) {
            Empire empire = new Empire();
            empire.setGame(game);
            empire.setPlayerNumber(homePlanets.get(i));
            if (i < seated.size()) {
                empire.setUser(seated.get(i).getUser());
                seated.get(i).setStatus(WaitingListStatus.ASSIGNED);
            } else {
                empire.setBotType(bots.get(i - seated.size()));
            }
            empire.setStatus(EmpireStatus.ACTIVE);
            empire.setJoinedAt(now);
            byPlayer.put(empire.getPlayerNumber(), empires.save(empire));
        }

        // Step 7
        GameTurn turn0 = turn(game, 0, TurnStatus.EVALUATED, null, now, random);
        turn0.setEvaluatedAt(now);
        turns.save(turn0);
        turns.save(turn(game, 1, TurnStatus.OPEN, deadline, now, random));

        // Steps 8 and 11
        for (PlanetTemplate template : planets.findAllByOrderByPlanetNumber()) {
            Empire owner = template.getInitialOwnerPlayerNumber() == null ? null
                    : byPlayer.get(template.getInitialOwnerPlayerNumber());
            planetStates.save(planet(game, turn0, template, owner, random, strategy));
            if (template.getInitialFighters() > 0 || template.getInitialTransporters() > 0) {
                fleets.save(fleetInOrbit(game, turn0, template, owner));
            }
        }

        // Step 9
        List<Empire> all = byPlayer.values().stream().sorted(Comparator.comparingInt(Empire::getPlayerNumber)).toList();
        for (Empire empire : all) {
            EmpireTurnState state = new EmpireTurnState();
            state.setEmpire(empire);
            state.setTurn(turn0);
            state.setRulerName(defaultRulerName(empire.getPlayerNumber()));
            state.setEmpireName(defaultEmpireName(empire.getPlayerNumber()));
            state.setHomePlanetNumber(empire.getPlayerNumber());
            state.setPoliticalPoints(0);
            state.setFighterMorale(START_SHIP_MORALE);
            state.setTransporterMorale(START_SHIP_MORALE);
            empireStates.save(state);
        }

        // Step 10: every ordered pair; PV to neutral is not stored (BR-05)
        for (Empire from : all) {
            for (Empire to : all) {
                if (from != to) {
                    PoliticalRelation relation = new PoliticalRelation();
                    relation.setGame(game);
                    relation.setTurn(turn0);
                    relation.setFromEmpire(from);
                    relation.setToEmpire(to);
                    relation.setDeclaredValue(START_PV);
                    relations.save(relation);
                }
            }
        }

        // The GNP table of Turn 0 (UC-023), shown in the first turn report (UC-012)
        gnpTable.compute(game, turn0);

        // Step 12 and AF-3
        votes.save(vote(game, VoteType.GAME_LENGTH, GAME_LENGTH_QUESTION, MIN_GAME_LENGTH, MAX_GAME_LENGTH));
        ruleQuestions.forEach(question -> votes.save(vote(game, VoteType.RULE_QUESTION, question, 0, 1)));
        NewsItem item = new NewsItem();
        item.setGame(game);
        item.setTurn(turn0);
        item.setSource(NewsSource.SYSTEM);
        item.setCategory(NewsCategory.VOTE);
        item.setReviewStatus(ReviewStatus.PUBLISHED);
        item.setBody(welcomeNews(game, ruleQuestions.size()));
        news.save(item);
    }

    /**
     * Main Flow step 4, BR-10: in list order every player gets their most wanted home
     * planet that is still free. Players left without one get the remaining planets by lot.
     *
     * @param preferences per player in list order, most wanted first
     * @return the home planet per player, in the same order
     */
    static List<Integer> assignHomePlanets(List<List<Integer>> preferences, RandomGenerator random) {
        List<Integer> free = new ArrayList<>();
        for (int planet = 1; planet <= GameSetupService.EMPIRES; planet++) {
            free.add(planet);
        }
        List<Integer> assigned = new ArrayList<>(Collections.nCopies(preferences.size(), (Integer) null));
        for (int i = 0; i < preferences.size(); i++) {
            Optional<Integer> wanted = preferences.get(i).stream().filter(free::contains).findFirst();
            if (wanted.isPresent()) {
                assigned.set(i, wanted.get());
                free.remove(wanted.get());
            }
        }
        // By lot: shuffle what is left and hand it out in list order.
        for (int i = free.size() - 1; i > 0; i--) {
            Collections.swap(free, i, random.nextInt(i + 1));
        }
        for (int i = 0; i < assigned.size(); i++) {
            if (assigned.get(i) == null) {
                assigned.set(i, free.removeFirst());
            }
        }
        return assigned;
    }

    /** UC-012 shows these until the player renames them (UC-017); at most 15 characters. */
    static String defaultRulerName(int playerNumber) {
        return "Ruler " + playerNumber;
    }

    static String defaultEmpireName(int playerNumber) {
        return "Empire " + playerNumber;
    }

    static int homeDefense(int workforce) {
        return Economy.homeDefense(workforce);
    }

    static int gip(int plants, int workforce, BigDecimal productionRate, int stockPiles) {
        return Economy.gip(plants, workforce, productionRate, stockPiles);
    }

    private static GameTurn turn(Game game, int number, TurnStatus status, Instant deadline, Instant now, Random random) {
        GameTurn turn = new GameTurn();
        turn.setGame(game);
        turn.setTurnNumber(number);
        turn.setStatus(status);
        turn.setDeadline(deadline);
        turn.setOpenedAt(now);
        turn.setRandomSeed(random.nextLong());
        return turn;
    }

    private PlanetTurnState planet(Game game, GameTurn turn, PlanetTemplate template, Empire owner,
                                   RandomGenerator random, String strategy) {
        PlanetTurnState state = new PlanetTurnState();
        state.setGame(game);
        state.setTurn(turn);
        state.setPlanetNumber(template.getPlanetNumber());
        state.setOwner(owner);
        state.setName(template.getDefaultName());
        state.setWorkforce(template.getInitialWorkforce());
        state.setProductionRate(template.getInitialProductionRate());
        state.setMorale(template.getCategory() == PlanetCategory.HOME ? HOME_MORALE : MORALE);
        state.setPdu(template.getInitialPdu());
        state.setFuelPlants(START_PLANTS);
        state.setOrePlants(START_PLANTS);
        state.setRarePlants(START_PLANTS);
        state.setFighterYards(START_FIGHTER_YARDS);
        state.setTransporterYards(START_TRANSPORTER_YARDS);
        state.setFuel(START_STOCK);
        state.setOre(START_STOCK);
        state.setRare(START_STOCK);
        int gip = gip(3 * START_PLANTS, template.getInitialWorkforce(), template.getInitialProductionRate(), 3 * START_STOCK);
        state.setGip(gip);
        state.setGipHighWater(gip);
        state.setHomeDefense(homeDefense(template.getInitialWorkforce()));
        state.setNeutralStrategy(owner == null ? strategies.forPlanet(strategy, random) : null); // UC-026
        return state;
    }

    private static Fleet fleetInOrbit(Game game, GameTurn turn, PlanetTemplate template, Empire owner) {
        Fleet fleet = new Fleet();
        fleet.setGame(game);
        fleet.setTurn(turn);
        fleet.setOwner(owner);
        fleet.setFighters(template.getInitialFighters());
        fleet.setTransporters(template.getInitialTransporters());
        fleet.setOriginPlanet(template.getPlanetNumber());
        fleet.setDestinationPlanet(template.getPlanetNumber());
        fleet.setTurnsRemaining(0);
        return fleet;
    }

    private static Vote vote(Game game, VoteType type, String question, int min, int max) {
        Vote vote = new Vote();
        vote.setGame(game);
        vote.setOpenedInTurn(0);
        vote.setVoteType(type);
        vote.setQuestion(question);
        vote.setMinValue(min);
        vote.setMaxValue(max);
        vote.setStatus(VoteStatus.OPEN);
        return vote;
    }

    static String welcomeNews(Game game, int ruleQuestions) {
        String text = "Game " + game.getGameNumber() + ", \"" + game.getName() + "\", has begun. Eight empires rise from the ashes."
                + " With your first orders, vote on the length of the game: " + MIN_GAME_LENGTH + " to " + MAX_GAME_LENGTH + " turns.";
        if (ruleQuestions == 1) {
            text += " The game master also asks you to vote on a rule question.";
        } else if (ruleQuestions > 1) {
            text += " The game master also asks you to vote on " + ruleQuestions + " rule questions.";
        }
        return text;
    }
}
