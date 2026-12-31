package com.nassoman.aoe.games;

import com.nassoman.aoe.evaluation.FinalStandings;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.EndReason;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.report.GnpEntry;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.report.GnpEntryRepository;
import com.nassoman.aoe.mail.Mailer;
import com.nassoman.aoe.model.game.EmpireStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;

import java.io.Serializable;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * UC-003: the game master ends a running game before a regular end condition is reached.
 * Regular endings are part of the evaluation (UC-023).
 */
@Service
public class GameEndService {

    private static final Logger log = LoggerFactory.getLogger(GameEndService.class);
    public static final int MAX_REASON = 500;
    static final String ALREADY_ENDED = "games.end.alreadyEnded";
    static final String NO_PERMISSION = "games.end.noPermission";
    static final String EVALUATING = "games.end.evaluating";
    public static final String REASON_REQUIRED = "games.end.reasonRequired";
    /** Takes {@link #MAX_REASON}; see {@link #reasonTooLong()}. */
    public static final String REASON_TOO_LONG = "games.end.reasonTooLong";
    static final String ENDED = "games.end.ended";
    static final String CANCELLED = "games.end.cancelled";

    /** Main Flow step 1. */
    public enum Choice {
        /** The GNP leader of the last evaluated turn wins; the result goes into the Hall of Fame. */
        WITH_RESULT,
        /** No winner, no Hall of Fame entries. */
        CANCEL
    }

    private final GameRepository games;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final GnpEntryRepository gnpEntries;
    private final FinalStandings standings;
    private final GameSetupService setup;
    private final Mailer mailer;
    private final String baseUrl;
    private final Clock clock;

    public GameEndService(GameRepository games, GameTurnRepository turns, EmpireRepository empires,
                          EmpireTurnStateRepository empireStates, GnpEntryRepository gnpEntries,
                          FinalStandings standings, GameSetupService setup, Mailer mailer,
                          @Value("${aoe.base-url}") String baseUrl, Optional<Clock> clock) {
        this.mailer = mailer;
        this.baseUrl = baseUrl;
        this.games = games;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.gnpEntries = gnpEntries;
        this.standings = standings;
        this.setup = setup;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    /** Main Flow step 1: why the game cannot be ended now (AF-2 … AF-4), or empty if it can. */
    @Transactional(readOnly = true)
    public Optional<String> check(int gameNumber, String username) {
        return blocker(gameNumber, username).map(key -> Texts.t(key));
    }

    /** The message for a reason that is too long, in the language in effect. */
    public static String reasonTooLong() {
        return Texts.t(REASON_TOO_LONG, MAX_REASON);
    }

    private Optional<String> blocker(int gameNumber, String username) {
        Optional<Game> game = games.findByGameNumber(gameNumber);
        if (game.isEmpty() || setup.role(gameNumber, username, false).filter(GameRole::canChange).isEmpty()) {
            return Optional.of(NO_PERMISSION); // AF-3, BR-01
        }
        if (game.get().getStatus() == GameStatus.ENDED) {
            return Optional.of(ALREADY_ENDED); // AF-2
        }
        if (game.get().getStatus() != GameStatus.ACTIVE) {
            return Optional.of(NO_PERMISSION); // BR-02: a game in set-up has not started
        }
        boolean evaluating = turns.findTopByGameOrderByTurnNumberDesc(game.get())
                .map(t -> t.getStatus() == TurnStatus.EVALUATING).orElse(false);
        return evaluating ? Optional.of(EVALUATING) : Optional.empty(); // AF-4, BR-02
    }

    /** Main Flow steps 2–6, AF-2 … AF-4, BR-01 … BR-04. */
    @Transactional
    public Result end(int gameNumber, String username, Choice choice, String reason) {
        Optional<String> blocked = blocker(gameNumber, username);
        if (blocked.isPresent()) {
            return new Result.Rejected(Texts.t(blocked.get()));
        }
        Game game = games.findByGameNumber(gameNumber).orElseThrow();
        String text = reason == null ? "" : reason.strip().replaceAll("\\s+", " ");
        if (text.isEmpty()) {
            return new Result.Rejected(Texts.t(REASON_REQUIRED));
        }
        if (text.length() > MAX_REASON) {
            return new Result.Rejected(reasonTooLong());
        }
        Optional<GameTurn> current = turns.findTopByGameOrderByTurnNumberDesc(game);
        if (current.isPresent() && current.get().getStatus() == TurnStatus.OPEN && turns.close(current.get().getId()) == 0) {
            return new Result.Rejected(Texts.t(EVALUATING)); // AF-4: an evaluation claimed the turn meanwhile
        }
        // Main Flow step 4, BR-03, BR-04: the open turn is closed, its sheets stay as they are and are never evaluated
        game = games.findByGameNumber(gameNumber).orElseThrow();
        GameTurn last = turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED).orElseThrow();
        Map<Long, String> rulers = empireStates.findByTurn(last).stream()
                .collect(Collectors.toMap(s -> s.getEmpire().getId(), EmpireTurnState::getRulerName));

        Instant now = clock.instant();
        game.setStatus(GameStatus.ENDED); // Main Flow step 3
        game.setEndedAt(now);
        game.setEndReason(EndReason.GM_ABORT);
        String sentence = text.matches(".*[.!?]$") ? text : text + ".";
        game.setEndMessage(sentence); // Main Flow step 5: beside the reports, which never change (UC-012 BR-05)
        if (choice == Choice.WITH_RESULT) {
            List<GnpEntry> standing = FinalStandings.standing(gnpEntries.findByTurnOrderByGnpPosition(last));
            Empire winner = standing.isEmpty() ? null : standing.getFirst().getEmpire();
            game.setWinner(winner);
            standings.record(game, EndReason.GM_ABORT, winner, standing, empires.findByGameOrderByPlayerNumber(game),
                    e -> rulers.getOrDefault(e.getId(), "Ruler " + e.getPlayerNumber())); // Main Flow step 6
            log.info("Game {} was ended by the game master after turn {}. Winner: {}, because {}. Game master's reason: {}",
                    gameNumber, last.getTurnNumber(),
                    FinalStandings.describe(winner, winner == null ? null
                            : rulers.getOrDefault(winner.getId(), "Ruler " + winner.getPlayerNumber())),
                    winner == null ? "no empire was left in the game" : "it had the best GNP", sentence);
        } else {
            game.setWinner(null);
            log.info("Game {} was cancelled by the game master after turn {}, without a result. Game master's reason: {}",
                    gameNumber, last.getTurnNumber(), sentence);
        }
        games.save(game);
        mailPlayers(game, choice, sentence, rulers); // Main Flow step 7
        return new Result.Done(Texts.t(choice == Choice.WITH_RESULT ? ENDED : CANCELLED));
    }

    /**
     * Like the regular end (UC-021): every player still in the game or eliminated hears of it,
     * once the change is stored.
     */
    private void mailPlayers(Game game, Choice choice, String reason, Map<Long, String> rulers) {
        record Mail(String email, String username, Locale language) {
        }
        List<Mail> recipients = empires.findByGameOrderByPlayerNumber(game).stream()
                .filter(e -> e.getStatus() == EmpireStatus.ACTIVE || e.getStatus() == EmpireStatus.ELIMINATED)
                .map(Empire::getUser).filter(u -> u != null && u.isEnabled())
                .map(u -> new Mail(u.getEmail(), u.getUsername(), GameCreationService.languageOf(u))).toList();
        Empire winner = game.getWinner();
        String winnerName = winner == null ? null : rulers.getOrDefault(winner.getId(), "Ruler " + winner.getPlayerNumber());
        String report = baseUrl + "/games/" + game.getGameNumber() + (choice == Choice.WITH_RESULT ? "/standings" : "/report");
        List<Runnable> sends = recipients.stream().<Runnable>map(r -> () -> {
            Locale language = r.language(); // UC-036 BR-09
            String subject = Texts.t(language, "games.mail.ended.subject", game.getGameNumber());
            String result = choice == Choice.WITH_RESULT
                    ? (winnerName == null ? "" : Texts.t(language, "games.mail.ended.winner", winnerName) + " ")
                            + Texts.t(language, "games.mail.ended.standings")
                    : Texts.t(language, "games.mail.ended.cancelled");
            try {
                mailer.send(r.email(), subject, Texts.t(language, "games.mail.ended.body", r.username(),
                        game.getGameNumber(), game.getName(), reason, result, report));
            } catch (RuntimeException e) {
                log.warn("Could not send \"{}\"", subject, e);
            }
        }).toList();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                sends.forEach(Runnable::run);
            }
        });
    }

    public sealed interface Result extends Serializable {

        record Done(String message) implements Result {
        }

        record Rejected(String message) implements Result {
        }
    }
}
