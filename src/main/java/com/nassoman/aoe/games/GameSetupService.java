package com.nassoman.aoe.games;

import com.nassoman.aoe.games.StartGameResult.Field;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.bots.BotRunner;
import com.nassoman.aoe.bots.BotTypes;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.galaxy.PlanetTemplate;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.waitinglist.HomePlanetPreference;
import com.nassoman.aoe.model.waitinglist.WaitingListEntry;
import com.nassoman.aoe.waitinglist.GameWishes;
import com.nassoman.aoe.model.waitinglist.WaitingListStatus;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.repository.galaxy.PlanetTemplateRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.waitinglist.WaitingListEntryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The game master fills a game from the waiting list and starts it (UC-011).
 */
@Service
public class GameSetupService {

    /** BR-01 */
    public static final int EMPIRES = 8;

    /** Vote.question is at most 500 characters (AF-3). */
    public static final int MAX_QUESTION_LENGTH = 500;

    static final String CHOOSE_EIGHT = "Choose exactly " + EMPIRES + " seats: players and bots.";
    static final String NO_DEADLINE = "Enter the first deadline.";
    static final String DEADLINE_IN_PAST = "The deadline must be in the future.";
    static final String BAD_INTERVAL = "Enter 1 to 28 days.";
    static final String QUESTION_TOO_LONG = "At most " + MAX_QUESTION_LENGTH + " characters per question.";

    private static final Logger log = LoggerFactory.getLogger(GameSetupService.class);

    private final GameRepository games;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final AppUserRepository users;
    private final WaitingListEntryRepository entries;
    private final PlanetTemplateRepository planets;
    private final NeutralStrategies strategies;
    private final TurnZero turnZero;
    private final BotTypes botTypes;
    private final BotRunner bots;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public GameSetupService(GameRepository games, GameTurnRepository turns, EmpireRepository empires,
                            EmpireTurnStateRepository empireStates, AppUserRepository users,
                            WaitingListEntryRepository entries, PlanetTemplateRepository planets,
                            NeutralStrategies strategies, TurnZero turnZero, BotTypes botTypes, BotRunner bots,
                            PlatformTransactionManager transactionManager, Optional<Clock> clock) {
        this.games = games;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.users = users;
        this.entries = entries;
        this.planets = planets;
        this.strategies = strategies;
        this.turnZero = turnZero;
        this.botTypes = botTypes;
        this.bots = bots;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock.orElse(Clock.systemUTC());
    }

    /** BR-08, BR-09: empty means "not found" for this user. */
    @Transactional(readOnly = true)
    public Optional<GameRole> role(int gameNumber, String username, boolean admin) {
        Optional<Game> game = games.findByGameNumber(gameNumber);
        if (game.isEmpty() || username == null) {
            return Optional.empty();
        }
        if (admin) {
            return Optional.of(GameRole.ADMIN_READ_ONLY);
        }
        String key = AppUser.usernameKey(username);
        return key.equals(game.get().getGameMaster().getUsernameKey()) ? Optional.of(GameRole.GAME_MASTER) : Optional.empty();
    }

    /** "My games as game master", newest first. */
    @Transactional(readOnly = true)
    public List<GameSummary> gamesRunBy(String username) {
        return users.findByUsernameKey(AppUser.usernameKey(username)).map(user ->
                games.findByGameMasterOrderByGameNumber(user).stream()
                        .sorted(Comparator.comparingInt(Game::getGameNumber).reversed())
                        .map(game -> new GameSummary(game.getGameNumber(), game.getName(), game.getStatus(), user.getUsername()))
                        .toList()).orElse(List.of());
    }

    /** UC-023 AF-4: how an ended game ended, e.g. "Turn limit reached. Winner: Ruler 3 (Charlie)". */
    /** UC-023 AF-4 for an ended game, e.g. "Turn limit reached. Winner: Ruler 3 (Charlie)"; else null. */
    public String result(Game game) {
        return result(game, Optional.empty());
    }

    private String result(Game game, Optional<GameTurn> turn0) {
        if (game.getStatus() != GameStatus.ENDED || game.getEndReason() == null) {
            return null;
        }
        String reason = switch (game.getEndReason()) {
            case TURN_LIMIT -> "Turn limit reached";
            case PLANET_VICTORY -> "Planet victory";
            case MAJORITY_ABORT -> "Only one empire left";
            case GM_ABORT -> "Ended by the game master";
        };
        Empire winner = game.getWinner();
        if (winner == null) {
            return reason + ".";
        }
        String ruler = turns.findByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED).stream()
                .flatMap(t -> empireStates.findByEmpireAndTurn(winner, t).stream()).findFirst()
                .map(EmpireTurnState::getRulerName).orElse("Ruler " + winner.getPlayerNumber());
        return reason + ". Winner: " + ruler + (winner.getUser() == null ? "" : " (" + winner.getUser().displayName() + ")");
    }

    @Transactional(readOnly = true)
    public Optional<GameOverview> overview(int gameNumber) {
        return games.findByGameNumber(gameNumber).map(game -> {
            Map<Integer, String> planetNames = planetNames();
            Optional<GameTurn> turn0 = turns.findByGameAndTurnNumber(game, 0);
            Optional<GameTurn> latest = turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED);
            List<EmpireSummary> seats = empires.findByGameOrderByPlayerNumber(game).stream().map(empire -> {
                String ruler = latest.flatMap(t -> empireStates.findByEmpireAndTurn(empire, t))
                        .or(() -> turn0.flatMap(t -> empireStates.findByEmpireAndTurn(empire, t)))
                        .map(EmpireTurnState::getRulerName).orElse("");
                AppUser user = empire.getUser();
                String bot = empire.getBotType(); // UC-034 BR-05
                return new EmpireSummary(empire.getPlayerNumber(), planetNames.get(empire.getPlayerNumber()),
                        user != null ? user.displayName() : bot != null ? EmpireSummary.botLabel(botTypes.label(bot)) : "", ruler,
                        empire.getStatus(), empire.getConsecutiveNmr(), user != null && !user.isEnabled(),
                        empire.getOfferedEntry() == null ? null : empire.getOfferedEntry().getUser().displayName(),
                        empire.getOfferedAt(), bot);
            }).toList();
            Instant deadline = turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.OPEN)
                    .map(GameTurn::getDeadline).orElse(null);
            String strategy = strategies.label(game.getNeutralStrategy());
            Optional<GameTurn> open = turns.findTopByGameOrderByTurnNumberDesc(game)
                    .filter(t -> t.getStatus() == TurnStatus.OPEN || t.getStatus() == TurnStatus.EVALUATING);
            return new GameOverview(game.getGameNumber(), game.getName(), game.getStatus(), game.getCurrentTurnNumber(),
                    open.map(GameTurn::getTurnNumber).orElse(null),
                    open.filter(t -> t.getStatus() == TurnStatus.EVALUATING).isPresent(), game.getGameMaster().displayName(), strategy, deadline, game.getTurnIntervalDays(),
                    game.isEarlyEvaluation(), result(game, turn0), seats);
        });
    }

    /**
     * Main Flow step 1: the players who can get a seat, in waiting-list order, without
     * the game master's own entry (BR-07). The first eight are the proposal.
     */
    @Transactional(readOnly = true)
    public List<SetupCandidate> candidates(int gameNumber) {
        Game game = games.findByGameNumber(gameNumber).orElseThrow();
        List<WaitingListEntry> waiting = waitingWithoutGameMaster(game);
        List<SetupCandidate> candidates = new ArrayList<>();
        for (WaitingListEntry entry : waiting) {
            candidates.add(new SetupCandidate(entry.getId(), candidates.size() + 1, entry.getUser().getUsername(),
                    entry.getPreferences().stream()
                            .sorted(Comparator.comparingInt(HomePlanetPreference::getPreferenceRank))
                            .map(HomePlanetPreference::getPlanetNumber).toList(),
                    new GameWishes(entry.getTurnIntervalWish(), entry.getEarlyEvaluationWish())));
        }
        return candidates;
    }

    /**
     * Main Flow steps 3–12. Everything happens in one transaction: on any failure the game
     * stays in SETUP and the waiting list is unchanged (Postconditions).
     *
     * @param entryIds      the waiting entries of the chosen players
     * @param strategy      a registered strategy key or {@link NeutralStrategies#RANDOM}
     * @param ruleQuestions AF-3; blank ones are ignored
     */
    public StartGameResult start(int gameNumber, String username, List<Long> entryIds, Instant deadline,
                                 String strategy, List<String> ruleQuestions) {
        return start(gameNumber, username, entryIds, deadline, strategy, ruleQuestions, GameSettings.DEFAULT);
    }

    /** Main Flow steps 3–12 with the game settings the game master decided (BR-13). */
    public StartGameResult start(int gameNumber, String username, List<Long> entryIds, Instant deadline,
                                 String strategy, List<String> ruleQuestions, GameSettings settings) {
        return start(gameNumber, username, entryIds, deadline, strategy, ruleQuestions, settings, List.of());
    }

    /**
     * UC-034 Main Flow steps 1–4: as above, with bots in the seats the players leave free.
     *
     * @param botSeats one bot type key per bot seat; players and bots make exactly eight (UC-034 BR-01)
     */
    public StartGameResult start(int gameNumber, String username, List<Long> entryIds, Instant deadline,
                                 String strategy, List<String> ruleQuestions, GameSettings settings, List<String> botSeats) {
        Map<Field, String> errors = new EnumMap<>(Field.class);
        List<Long> ids = entryIds == null ? List.of() : entryIds;
        List<String> botKeys = botSeats == null ? List.of() : List.copyOf(botSeats);
        Set<Long> chosen = new HashSet<>(ids);
        if (chosen.size() != ids.size() || chosen.size() + botKeys.size() != EMPIRES) {
            errors.put(Field.PLAYERS, CHOOSE_EIGHT);
        }
        if (!botKeys.stream().allMatch(botTypes::exists)) {
            throw new IllegalArgumentException("Unknown bot type in " + botKeys); // AF-8
        }
        if (deadline == null) {
            errors.put(Field.DEADLINE, NO_DEADLINE);
        } else if (!deadline.isAfter(Instant.now(clock))) {
            errors.put(Field.DEADLINE, DEADLINE_IN_PAST); // AF-2
        }
        if (settings == null || !settings.validDays()) {
            errors.put(Field.TURN_INTERVAL, BAD_INTERVAL); // AF-2
        }
        List<String> questions = (ruleQuestions == null ? List.<String>of() : ruleQuestions).stream()
                .filter(Objects::nonNull).map(String::strip).filter(q -> !q.isEmpty()).toList();
        if (questions.stream().anyMatch(q -> q.length() > MAX_QUESTION_LENGTH)) {
            errors.put(Field.RULE_QUESTIONS, QUESTION_TOO_LONG);
        }
        if (!strategies.isOption(strategy)) {
            throw new IllegalArgumentException("Unknown neutral strategy " + strategy);
        }
        if (!errors.isEmpty()) {
            return new StartGameResult.Invalid(errors);
        }
        try {
            return transaction.execute(status -> {
                Game game = games.findByGameNumber(gameNumber).orElseThrow();
                if (role(game, username) != GameRole.GAME_MASTER) {
                    throw new IllegalStateException("Only the game master of game " + gameNumber + " can start it");
                }
                if (game.getStatus() != GameStatus.SETUP) {
                    return new StartGameResult.AlreadyStarted();
                }
                // In list order, so that earlier players win preference conflicts (BR-10).
                List<WaitingListEntry> seated = waitingWithoutGameMaster(game).stream()
                        .filter(entry -> chosen.contains(entry.getId())).toList();
                if (seated.size() != chosen.size()) {
                    return new StartGameResult.ListChanged(); // withdrawn, assigned elsewhere, or BR-07
                }
                game.setTurnIntervalDays(settings.turnIntervalDays()); // step 5
                game.setEarlyEvaluation(settings.earlyEvaluation());
                turnZero.create(game, seated, botKeys, deadline, strategy, questions);
                log.info("Game {} started by its game master with {} players and {} bots", gameNumber, seated.size(),
                        botKeys.size());
                if (!botKeys.isEmpty()) {
                    bots.playAfterCommit(gameNumber); // UC-034 Main Flow step 5
                }
                return new StartGameResult.Started(gameNumber);
            });
        } catch (DataIntegrityViolationException e) {
            // Two tabs started the game at the same time: the unique turn number stopped the second.
            return new StartGameResult.AlreadyStarted();
        }
    }

    private GameRole role(Game game, String username) {
        return username != null && AppUser.usernameKey(username).equals(game.getGameMaster().getUsernameKey())
                ? GameRole.GAME_MASTER : null;
    }

    private List<WaitingListEntry> waitingWithoutGameMaster(Game game) {
        Long gameMasterId = game.getGameMaster().getId();
        return entries.findByListTypeAndStatusOrderByListPosition(WaitingListType.NEW_GAME, WaitingListStatus.WAITING)
                .stream()
                .filter(entry -> !entry.getUser().getId().equals(gameMasterId))
                .filter(entry -> entry.getUser().isEnabled()) // UC-032 BR-04: disabled accounts wait
                .sorted(Comparator.comparingInt(WaitingListEntry::getListPosition).thenComparing(WaitingListEntry::getId))
                .toList();
    }

    private Map<Integer, String> planetNames() {
        return planets.findAllByOrderByPlanetNumber().stream()
                .collect(Collectors.toMap(PlanetTemplate::getPlanetNumber, PlanetTemplate::getDefaultName));
    }

    /** The planet name for a number, for the views. */
    @Transactional(readOnly = true)
    public Function<Integer, String> planetLabel() {
        Map<Integer, String> names = planetNames();
        return number -> number + " " + names.getOrDefault(number, "?");
    }
}
