package com.nassoman.aoe.bots;

import com.nassoman.aoe.i18n.Languages;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.mail.Mailer;
import com.nassoman.aoe.model.galaxy.PlanetCategory;
import com.nassoman.aoe.model.galaxy.PlanetDistance;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.orders.OrderIssue;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetState;
import com.nassoman.aoe.report.TurnReport;
import com.nassoman.aoe.report.TurnReportService;
import com.nassoman.aoe.repository.galaxy.PlanetDistanceRepository;
import com.nassoman.aoe.repository.galaxy.PlanetTemplateRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import java.util.Locale;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * UC-034 Main Flow steps 5–6 and AF-6: lets every bot of a game give its orders for the open
 * turn. Each bot reads only its own empire's reports and order sheet (BR-02) and gives orders
 * through the player's order service (BR-03).
 */
@Service
public class BotPlayer {

    /** BR-02: how many earlier reports a bot reads again each turn. */
    static final int MEMORY = 10;

    private static final Logger log = LoggerFactory.getLogger(BotPlayer.class);

    private final GameRepository games;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final OrderSheetRepository sheets;
    private final PlanetTemplateRepository planets;
    private final PlanetDistanceRepository distances;
    private final OrderSheetService orders;
    private final TurnReportService reports;
    private final BotTypes types;
    private final Mailer mailer;
    private final TransactionTemplate read;
    private final Duration timeLimit;
    private final String baseUrl;
    private final Clock clock;
    private volatile Map<Integer, BotTurn.RulebookPlanet> rulebook;
    private volatile Map<Integer, Map<Integer, Integer>> map;

    BotPlayer(GameRepository games, GameTurnRepository turns, EmpireRepository empires,
              EmpireTurnStateRepository empireStates, OrderSheetRepository sheets, PlanetTemplateRepository planets,
              PlanetDistanceRepository distances, OrderSheetService orders, TurnReportService reports, BotTypes types,
              Mailer mailer, PlatformTransactionManager transactions,
              @Value("${aoe.bots.time-limit:PT120S}") Duration timeLimit, @Value("${aoe.base-url}") String baseUrl,
              Optional<Clock> clock) {
        this.games = games;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.sheets = sheets;
        this.planets = planets;
        this.distances = distances;
        this.orders = orders;
        this.reports = reports;
        this.types = types;
        this.mailer = mailer;
        this.read = new TransactionTemplate(transactions);
        this.read.setReadOnly(true);
        this.timeLimit = timeLimit;
        this.baseUrl = baseUrl;
        this.clock = clock.orElseGet(Clock::systemUTC);
    }

    /** A bot seat that plays the open turn. */
    record Seat(long empireId, int gameNumber, String gameName, int playerNumber, String ruler, String botType,
                int turnNumber, String gmEmail, String gmName, String gmLanguage) {
    }

    /** Running games with at least one bot, e.g. to catch up after a restart. */
    public List<Integer> gamesWithBots() {
        return read.execute(status -> games.findByStatus(GameStatus.ACTIVE).stream()
                .filter(empires::existsByGameAndBotTypeIsNotNull).map(Game::getGameNumber).toList());
    }

    /**
     * Main Flow step 5: every active bot of the game whose orders for the open turn are not
     * submitted yet plays it, one after another (BR-10). An eliminated bot plays no more (AF-7).
     */
    public void playOpenTurn(int gameNumber) {
        List<Seat> seats = read.execute(status -> games.findByGameNumber(gameNumber)
                .filter(g -> g.getStatus() == GameStatus.ACTIVE)
                .flatMap(game -> turns.findTopByGameOrderByTurnNumberDesc(game).filter(t -> t.getStatus() == TurnStatus.OPEN)
                        .map(turn -> empires.findByGameOrderByPlayerNumber(game).stream()
                                .filter(e -> e.isBot() && e.getStatus() == EmpireStatus.ACTIVE)
                                .filter(e -> sheets.findByEmpireAndTurn(e, turn)
                                        .map(s -> s.getStatus() != OrderSheetStatus.SUBMITTED).orElse(true))
                                .map(e -> seat(game, turn, e)).toList()))
                .orElse(List.of()));
        seats.forEach(this::play);
    }

    private Seat seat(Game game, GameTurn turn, Empire empire) {
        String ruler = turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED)
                .flatMap(t -> empireStates.findByEmpireAndTurn(empire, t)).map(EmpireTurnState::getRulerName)
                .orElse("Ruler " + empire.getPlayerNumber());
        return new Seat(empire.getId(), game.getGameNumber(), game.getName(), empire.getPlayerNumber(), ruler,
                empire.getBotType(), turn.getTurnNumber(), game.getGameMaster().getEmail(), game.getGameMaster().getUsername(),
                game.getGameMaster().getLanguage());
    }

    private void play(Seat seat) {
        BotSeat.actAs(seat.empireId(), () -> {
            Instant limit = Instant.now(clock).plus(timeLimit);
            try {
                BotType type = types.find(seat.botType())
                        .orElseThrow(() -> new IllegalStateException("There is no bot type " + seat.botType()));
                Optional<BotTurn> turn = open(seat, limit);
                if (turn.isEmpty()) {
                    return;
                }
                type.play(turn.get());
                OrderResult result = turn.get().submit();
                if (result instanceof OrderResult.Blocked blocked) {
                    fail(seat, "its orders have errors: " + blocked.errors().stream().map(OrderIssue::message)
                            .collect(Collectors.joining(" ")), null);
                    return;
                }
                log.info("Bot {} gave its orders for turn {} of game {} as player {}", seat.botType(), seat.turnNumber(),
                        seat.gameNumber(), seat.playerNumber());
            } catch (BotTurn.Closed e) {
                log.info("Bot of player {} in game {} stopped: the turn closed", seat.playerNumber(), seat.gameNumber());
            } catch (BotTurn.TimeUp e) {
                fail(seat, "it took longer than " + timeLimit.toSeconds() + " seconds", e);
            } catch (RuntimeException e) {
                fail(seat, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(), e);
            }
        });
    }

    private Optional<BotTurn> open(Seat seat, Instant limit) {
        Optional<OrderSheetState> sheet = orders.state(seat.gameNumber(), null).filter(OrderSheetState::editable);
        Optional<TurnReport> latest = reports.report(seat.gameNumber(), null, null).filter(TurnReport::participating);
        if (sheet.isEmpty() || latest.isEmpty()) {
            return Optional.empty();
        }
        List<TurnReport> history = latest.get().turns().stream()
                .filter(t -> t < latest.get().turnNumber() && t >= latest.get().turnNumber() - MEMORY)
                .map(t -> reports.report(seat.gameNumber(), null, t)).flatMap(Optional::stream)
                .filter(TurnReport::participating).toList();
        long seed = ((long) seat.gameNumber() * 1_000_003L + seat.playerNumber()) * 1_000_033L + seat.turnNumber(); // BR-08
        return Optional.of(new BotTurn(orders, seat.gameNumber(), latest.get(), history, sheet.get(), rulebook(), map(),
                new Random(seed), clock, limit));
    }

    /** AF-6: what was saved still counts; the game master hears about it (BR-12). */
    private void fail(Seat seat, String reason, RuntimeException e) {
        log.error("Bot {} of player {} in game {} failed in turn {}: {}", seat.botType(), seat.playerNumber(),
                seat.gameNumber(), seat.turnNumber(), reason, e);
        boolean saved = false;
        try {
            saved = orders.state(seat.gameNumber(), null).map(s -> s.status() != null).orElse(false)
                    && orders.submit(seat.gameNumber(), null) instanceof OrderResult.Submitted;
        } catch (RuntimeException submitFailed) {
            log.warn("Could not submit what the bot of player {} in game {} saved", seat.playerNumber(), seat.gameNumber(),
                    submitFailed);
        }
        // UC-036 BR-09: in the game master's language
        Locale lang = Optional.ofNullable(Languages.of(seat.gmLanguage())).orElse(Languages.ENGLISH);
        String body = Texts.t(lang, "mail.botFailed.body", seat.gmName(), seat.ruler(), seat.playerNumber(), seat.gameNumber(),
                seat.gameName(), seat.turnNumber(), reason,
                Texts.t(lang, saved ? "mail.botFailed.saved" : "mail.botFailed.none"),
                baseUrl + "/games/" + seat.gameNumber() + "/admin");
        try {
            mailer.send(seat.gmEmail(), Texts.t(lang, "mail.botFailed.subject", seat.gameNumber()), body);
        } catch (RuntimeException mailFailed) {
            log.warn("Could not tell the game master of game {} about the failed bot", seat.gameNumber(), mailFailed);
        }
    }

    private Map<Integer, BotTurn.RulebookPlanet> rulebook() {
        if (rulebook == null) {
            rulebook = read.execute(status -> planets.findAllByOrderByPlanetNumber().stream()
                    .collect(Collectors.toMap(p -> p.getPlanetNumber(), p -> new BotTurn.RulebookPlanet(p.getPlanetNumber(),
                            p.getDefaultName(), p.getCategory() == PlanetCategory.HOME, p.getInitialOwnerPlayerNumber(),
                            p.getInitialWorkforce(), p.getInitialProductionRate().doubleValue(), p.getInitialPdu(),
                            p.getInitialFighters(), p.getInitialTransporters()))));
        }
        return rulebook;
    }

    private Map<Integer, Map<Integer, Integer>> map() {
        if (map == null) {
            map = read.execute(status -> {
                Map<Integer, Map<Integer, Integer>> all = new HashMap<>();
                for (PlanetDistance d : distances.findAll()) {
                    all.computeIfAbsent(d.getFromPlanet(), k -> new HashMap<>()).put(d.getToPlanet(), d.getDistance());
                }
                return all;
            });
        }
        return map;
    }
}
