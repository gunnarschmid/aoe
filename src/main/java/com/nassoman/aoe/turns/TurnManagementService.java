package com.nassoman.aoe.turns;

import com.nassoman.aoe.games.GameRole;
import com.nassoman.aoe.games.GameSettings;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.NewsSource;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import com.nassoman.aoe.turns.TurnOverview.EmpireOrders;
import com.nassoman.aoe.ui.BrowserTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The game master's turn management (UC-020): the deadline, the game settings and the
 * submission status of the open turn. Starting the evaluation comes with UC-021.
 */
@Service
public class TurnManagementService {

    public static final int MAX_REASON_LENGTH = 500;

    static final String DEADLINE_IN_PAST = "The deadline must be in the future.";
    static final String NO_DEADLINE = "Enter the deadline.";
    static final String REASON_TOO_LONG = "At most " + MAX_REASON_LENGTH + " characters.";
    static final String BAD_INTERVAL = "Enter 1 to 28 days.";

    private static final Logger log = LoggerFactory.getLogger(TurnManagementService.class);

    private final GameSetupService games;
    private final GameRepository gameRepository;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final OrderSheetRepository sheets;
    private final NewsItemRepository news;
    private final TurnSchedule schedule;
    private final Clock clock;

    TurnManagementService(GameSetupService games, GameRepository gameRepository, GameTurnRepository turns,
                          EmpireRepository empires, EmpireTurnStateRepository empireStates, OrderSheetRepository sheets,
                          NewsItemRepository news, TurnSchedule schedule, Optional<Clock> clock) {
        this.games = games;
        this.gameRepository = gameRepository;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.sheets = sheets;
        this.news = news;
        this.schedule = schedule;
        this.clock = clock.orElseGet(Clock::systemUTC);
    }

    /**
     * Main Flow step 1. Empty for users who are neither the game master nor the admin
     * (BR-04 and UC-011 BR-09), and for games without an open turn.
     */
    @Transactional(readOnly = true)
    public Optional<TurnOverview> overview(int gameNumber, String username, boolean admin) {
        Optional<GameRole> role = games.role(gameNumber, username, admin);
        if (role.isEmpty()) {
            return Optional.empty();
        }
        return openTurn(gameNumber).map(open -> {
            Game game = open.game();
            GameTurn turn = open.turn();
            Optional<GameTurn> report = turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED);
            Map<Long, OrderSheet> byEmpire = sheets.findByTurn(turn).stream()
                    .collect(Collectors.toMap(s -> s.getEmpire().getId(), Function.identity()));
            List<EmpireOrders> rows = empires.findByGameOrderByPlayerNumber(game).stream().map(empire -> {
                Optional<OrderSheet> sheet = Optional.ofNullable(byEmpire.get(empire.getId()));
                return new EmpireOrders(empire.getPlayerNumber(), ruler(empire, report),
                        empire.getUser() == null ? "" : empire.getUser().getUsername(),
                        empire.getStatus() == EmpireStatus.ACTIVE,
                        sheet.map(s -> s.getStatus() == OrderSheetStatus.SUBMITTED
                                ? EmpireOrders.Status.SUBMITTED : EmpireOrders.Status.DRAFT).orElse(EmpireOrders.Status.NONE),
                        sheet.filter(s -> s.getStatus() == OrderSheetStatus.SUBMITTED).map(OrderSheet::getSubmittedAt).orElse(null));
            }).toList();
            return new TurnOverview(game.getGameNumber(), game.getName(), turn.getTurnNumber(), turn.getDeadline(),
                    schedule.earlyStart(game, turn).orElse(null), game.getTurnIntervalDays(), game.isEarlyEvaluation(),
                    rows, role.get().canChange());
        });
    }

    /**
     * Main Flow steps 2–4 and AF-1. A later deadline needs a reason and is announced in the
     * Galactic Media (BR-03); an earlier one is announced without a reason.
     *
     * @param zone the game master's time zone, used for the announcement
     */
    @Transactional
    public TurnChange changeDeadline(int gameNumber, String username, Instant deadline, String reason, ZoneId zone) {
        if (!mayChange(gameNumber, username)) {
            return new TurnChange.NotFound(); // BR-04
        }
        Optional<OpenTurn> open = openTurn(gameNumber);
        if (open.isEmpty()) {
            return new TurnChange.TurnClosed();
        }
        if (deadline == null) {
            return new TurnChange.Invalid(NO_DEADLINE);
        }
        if (!deadline.isAfter(Instant.now(clock))) {
            return new TurnChange.Invalid(DEADLINE_IN_PAST); // step 3
        }
        GameTurn turn = open.get().turn();
        if (deadline.equals(turn.getDeadline())) {
            return new TurnChange.Saved();
        }
        boolean later = turn.getDeadline() == null || deadline.isAfter(turn.getDeadline());
        String why = reason == null ? "" : reason.strip();
        if (later && why.isEmpty()) {
            return new TurnChange.ReasonNeeded(); // AF-1
        }
        if (why.length() > MAX_REASON_LENGTH) {
            return new TurnChange.Invalid(REASON_TOO_LONG);
        }
        String when = BrowserTime.format(deadline, zone) + " (" + zone.getId() + ")";
        String text = later
                ? "The deadline for turn " + turn.getTurnNumber() + " has been postponed to " + when + ". Reason: " + why
                : "The deadline for turn " + turn.getTurnNumber() + " has been moved forward to " + when + "."
                        + (why.isEmpty() ? "" : " Reason: " + why);
        turn.setDeadline(deadline);
        announce(open.get().game(), text);
        log.info("Deadline of game {} turn {} changed by its game master", gameNumber, turn.getTurnNumber());
        return new TurnChange.Saved();
    }

    /** AF-3: the days between turns apply from the next turn on; both changes are announced. */
    @Transactional
    public TurnChange changeSettings(int gameNumber, String username, Integer days, boolean earlyEvaluation) {
        if (!mayChange(gameNumber, username)) {
            return new TurnChange.NotFound(); // BR-04
        }
        Optional<OpenTurn> open = openTurn(gameNumber);
        if (open.isEmpty()) {
            return new TurnChange.TurnClosed();
        }
        if (days == null || days < GameSettings.MIN_DAYS || days > GameSettings.MAX_DAYS) {
            return new TurnChange.Invalid(BAD_INTERVAL);
        }
        Game game = open.get().game();
        if (days != game.getTurnIntervalDays()) {
            game.setTurnIntervalDays(days);
            announce(game, "From the next turn on, turns are evaluated every " + (days == 1 ? "day." : days + " days."));
        }
        if (earlyEvaluation != game.isEarlyEvaluation()) {
            game.setEarlyEvaluation(earlyEvaluation);
            announce(game, earlyEvaluation
                    ? "Turns are now evaluated early when all orders are in: one hour after the last change."
                    : "Turns are no longer evaluated early. They are evaluated at the deadline.");
        }
        return new TurnChange.Saved();
    }

    private boolean mayChange(int gameNumber, String username) {
        return games.role(gameNumber, username, false).filter(GameRole::canChange).isPresent();
    }

    private record OpenTurn(Game game, GameTurn turn) {
    }

    private Optional<OpenTurn> openTurn(int gameNumber) {
        return gameRepository.findByGameNumber(gameNumber).filter(g -> g.getStatus() == GameStatus.ACTIVE)
                .flatMap(game -> turns.findTopByGameOrderByTurnNumberDesc(game)
                        .filter(t -> t.getStatus() == TurnStatus.OPEN).map(t -> new OpenTurn(game, t)));
    }

    private String ruler(Empire empire, Optional<GameTurn> report) {
        return report.flatMap(t -> empireStates.findByEmpireAndTurn(empire, t)).map(EmpireTurnState::getRulerName)
                .orElse("Ruler " + empire.getPlayerNumber());
    }

    /**
     * BR-03, AF-3: published with the last evaluated turn, so players see it in the report
     * they are reading now.
     */
    private void announce(Game game, String text) {
        GameTurn report = turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED).orElseThrow();
        NewsItem item = new NewsItem();
        item.setGame(game);
        item.setTurn(report);
        item.setSource(NewsSource.GAME_MASTER);
        item.setCategory(NewsCategory.SCHEDULE);
        item.setReviewStatus(ReviewStatus.PUBLISHED);
        item.setBody(text);
        news.save(item);
    }
}
