package com.nassoman.aoe.evaluation;

import com.nassoman.aoe.seats.SeatService;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.bots.BotRunner;
import com.nassoman.aoe.mail.Mailer;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.turns.TurnSchedule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.Serializable;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Starts evaluations (UC-021): by itself at the deadline or the early start (UC-020 BR-05,
 * BR-07), or when the game master asks for it. Each evaluation runs in its own transaction
 * (BR-02); an error rolls it back and leaves the turn open with its sheets locked (AF-1).
 */
@Service
public class TurnEvaluationService {

    static final int MAX_ERROR_LENGTH = 500;
    private static final DateTimeFormatter MAIL_TIME =
            DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm 'UTC'", Locale.ENGLISH).withZone(ZoneOffset.UTC);
    private static final Logger log = LoggerFactory.getLogger(TurnEvaluationService.class);

    /** The result of an attempt to evaluate a turn. */
    public sealed interface Result extends Serializable {

        record Evaluated(int turnNumber, boolean ended) implements Result {
        }

        /** AF-1 */
        record Failed(String message) implements Result {
        }

        /** Someone else started it first, or it was not open (UC-020 BR-07). */
        record NotStarted() implements Result {
        }
    }

    private final TurnEngine engine;
    private final GameRepository games;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final TurnSchedule schedule;
    private final Mailer mailer;
    private final BotRunner bots;
    private final TransactionTemplate transaction;
    private final String baseUrl;
    private final boolean schedulerEnabled;
    private final Clock clock;

    TurnEvaluationService(TurnEngine engine, GameRepository games, GameTurnRepository turns, EmpireRepository empires,
                          EmpireTurnStateRepository empireStates, TurnSchedule schedule, Mailer mailer, BotRunner bots, PlatformTransactionManager transactions,
                          @Value("${aoe.base-url}") String baseUrl,
                          @Value("${aoe.evaluation.scheduler-enabled:true}") boolean schedulerEnabled,
                          Optional<Clock> clock) {
        this.engine = engine;
        this.games = games;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.schedule = schedule;
        this.mailer = mailer;
        this.bots = bots;
        this.transaction = new TransactionTemplate(transactions);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW); // BR-02: never joins a caller's transaction
        this.baseUrl = baseUrl;
        this.schedulerEnabled = schedulerEnabled;
        this.clock = clock.orElseGet(Clock::systemUTC);
    }

    /** UC-020 BR-07: checked once a minute. */
    @Scheduled(fixedDelayString = "${aoe.evaluation.check-interval:PT1M}", initialDelayString = "${aoe.evaluation.check-interval:PT1M}")
    void scheduled() {
        if (schedulerEnabled) {
            startDue();
        }
    }

    /**
     * Trigger: evaluates every open turn whose deadline or early start has come. A turn
     * whose evaluation failed waits for the game master (AF-1).
     *
     * @return the turns evaluated
     */
    public List<Result> startDue() {
        Instant now = Instant.now(clock);
        List<Long> due = transaction.execute(status -> games.findByStatus(GameStatus.ACTIVE).stream()
                .flatMap(game -> turns.findTopByGameOrderByTurnNumberDesc(game)
                        .filter(t -> t.getStatus() == TurnStatus.OPEN && t.getEvaluationFailedAt() == null)
                        .filter(t -> {
                            Instant start = schedule.evaluationStart(game, t);
                            return start != null && !start.isAfter(now);
                        }).stream())
                .map(GameTurn::getId).toList());
        if (!due.isEmpty()) {
            log.info("{} turn(s) due for evaluation", due.size());
        }
        return due.stream().map(id -> evaluate(id, false)).toList();
    }

    /**
     * Main Flow, AF-1.
     *
     * @param retry also evaluates a turn whose last evaluation failed
     */
    public Result evaluate(long turnId, boolean retry) {
        record Claimed(int gameNumber, int turnNumber) {
        }
        Claimed claimed = transaction.execute(status -> turns.claim(turnId, retry) == 0 ? null
                : turns.findById(turnId).map(t -> new Claimed(t.getGame().getGameNumber(), t.getTurnNumber())).orElse(null));
        if (claimed == null) {
            log.debug("Evaluation of turn id {} not started: it is not open or already being evaluated", turnId);
            return new Result.NotStarted();
        }
        log.info("Evaluation of turn {} of game {} started{}", claimed.turnNumber(), claimed.gameNumber(),
                retry ? " (retry)" : "");
        long startedAt = System.nanoTime();
        TurnEngine.Outcome outcome;
        try {
            outcome = transaction.execute(status -> engine.evaluate(turnId));
        } catch (RuntimeException e) {
            log.error("Evaluation of turn {} of game {} failed after {} ms and was rolled back", claimed.turnNumber(),
                    claimed.gameNumber(), (System.nanoTime() - startedAt) / 1_000_000, e);
            String message = describe(e);
            transaction.executeWithoutResult(status -> {
                GameTurn turn = turns.findById(turnId).orElseThrow();
                turn.setStatus(TurnStatus.OPEN);
                turn.setEvaluationFailedAt(Instant.now(clock));
                turn.setEvaluationError(message);
            });
            mailGameMaster(turnId, message);
            return new Result.Failed(message);
        }
        log.info("Evaluation of turn {} of game {} finished in {} ms{}", outcome.turnNumber(), outcome.gameNumber(),
                (System.nanoTime() - startedAt) / 1_000_000,
                outcome.ended() ? "; the game has ended" : "; orders for turn " + (outcome.turnNumber() + 1) + " are due by "
                        + outcome.nextDeadline());
        mailPlayers(outcome);
        if (!outcome.ended()) {
            mailMissedTurns(outcome);
            playBots(outcome.gameNumber());
        }
        return new Result.Evaluated(outcome.turnNumber(), outcome.ended());
    }

    private static String describe(RuntimeException e) {
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return message.length() > MAX_ERROR_LENGTH ? message.substring(0, MAX_ERROR_LENGTH - 1) + "…" : message;
    }

    /** Step 13: every player hears that the new report is ready. */
    private void mailPlayers(TurnEngine.Outcome outcome) {
        record Recipient(String email, String ruler) {
        }
        List<Recipient> recipients = transaction.execute(status -> {
            Game game = games.findByGameNumber(outcome.gameNumber()).orElseThrow();
            return empires.findByGameOrderByPlayerNumber(game).stream()
                    .filter(e -> e.getStatus() == EmpireStatus.ACTIVE || e.getStatus() == EmpireStatus.ELIMINATED)
                    .map(Empire::getUser).filter(u -> u != null && u.isEnabled())
                    .map(u -> new Recipient(u.getEmail(), u.getUsername())).toList();
        });
        String gameName = transaction.execute(status -> games.findByGameNumber(outcome.gameNumber()).orElseThrow().getName());
        String report = baseUrl + "/games/" + outcome.gameNumber() + "/report";
        String subject = outcome.ended()
                ? "Ashes of Empire: game " + outcome.gameNumber() + " has ended"
                : "Ashes of Empire: turn " + outcome.turnNumber() + " of game " + outcome.gameNumber() + " is evaluated";
        for (Recipient recipient : recipients) {
            String body = "Hello " + recipient.ruler() + ",\n\n"
                    + (outcome.ended()
                    ? "Game " + outcome.gameNumber() + ", \"" + gameName + "\", has ended with turn " + outcome.turnNumber()
                            + ". The final standings are in the report:\n" + report + "\n"
                    : "The report for turn " + outcome.turnNumber() + " of game " + outcome.gameNumber() + ", \"" + gameName
                            + "\", is ready:\n" + report + "\n\nOrders for turn " + (outcome.turnNumber() + 1)
                            + " are due by " + MAIL_TIME.format(outcome.nextDeadline()) + ".\n");
            send(recipient.email(), subject, body);
        }
    }

    /** UC-034 Main Flow step 5: the bots give their orders for the turn that has just opened. */
    private void playBots(int gameNumber) {
        Boolean hasBots = transaction.execute(status -> games.findByGameNumber(gameNumber)
                .map(empires::existsByGameAndBotTypeIsNotNull).orElse(false));
        if (Boolean.TRUE.equals(hasBots)) {
            bots.playAfterCommit(gameNumber);
        }
    }

    /** UC-024 Main Flow step 2: the GM hears once when a player has missed two turns in a row. */
    private void mailMissedTurns(TurnEngine.Outcome outcome) {
        record Notice(String email, String name, String gameName, List<String> rulers) {
        }
        Notice notice = transaction.execute(status -> {
            Game game = games.findByGameNumber(outcome.gameNumber()).orElseThrow();
            GameTurn turn = turns.findByGameAndTurnNumber(game, outcome.turnNumber()).orElseThrow();
            List<String> rulers = empires.findByGameAndStatus(game, EmpireStatus.ACTIVE).stream()
                    .filter(e -> e.getConsecutiveNmr() == SeatService.MISSED_TURNS)
                    .map(e -> empireStates.findByEmpireAndTurn(e, turn).map(EmpireTurnState::getRulerName)
                            .orElse("Ruler " + e.getPlayerNumber()) + " (player " + e.getPlayerNumber() + ")")
                    .toList();
            return new Notice(game.getGameMaster().getEmail(), game.getGameMaster().getUsername(), game.getName(), rulers);
        });
        if (notice.rulers().isEmpty()) {
            return;
        }
        send(notice.email(), "Ashes of Empire: players missed " + SeatService.MISSED_TURNS + " turns in game "
                        + outcome.gameNumber(),
                "Hello " + notice.name() + ",\n\nThese players of game " + outcome.gameNumber() + ", \"" + notice.gameName()
                        + "\", sent no orders for " + SeatService.MISSED_TURNS + " turns in a row:\n\n"
                        + String.join("\n", notice.rulers().stream().map(r -> "- " + r).toList())
                        + "\n\nYou can remove them and offer their seats to stand-by players on the game page:\n"
                        + baseUrl + "/games/" + outcome.gameNumber() + "/admin\n");
    }

    /** AF-1 */
    private void mailGameMaster(long turnId, String message) {
        record Notice(String email, String name, int gameNumber, String gameName, int turnNumber) {
        }
        Notice notice = transaction.execute(status -> {
            GameTurn turn = turns.findById(turnId).orElseThrow();
            Game game = turn.getGame();
            return new Notice(game.getGameMaster().getEmail(), game.getGameMaster().getUsername(), game.getGameNumber(),
                    game.getName(), turn.getTurnNumber());
        });
        send(notice.email(), "Ashes of Empire: the evaluation of game " + notice.gameNumber() + " failed",
                "Hello " + notice.name() + ",\n\nThe evaluation of turn " + notice.turnNumber() + " of game "
                        + notice.gameNumber() + ", \"" + notice.gameName() + "\", failed and was rolled back:\n\n"
                        + message + "\n\nThe order sheets stay locked. It is not started again by itself; retry with "
                        + "\"Evaluate turn\" on the turn management page:\n" + baseUrl + "/games/" + notice.gameNumber()
                        + "/turn\n");
    }

    private void send(String to, String subject, String body) {
        try {
            mailer.send(to, subject, body);
        } catch (RuntimeException e) {
            log.warn("Could not send \"{}\"", subject, e); // the evaluation itself stands
        }
    }
}
