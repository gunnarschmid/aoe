package com.nassoman.aoe.turns;

import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.games.GameRole;
import com.nassoman.aoe.games.GameSettings;
import com.nassoman.aoe.bots.BotTypes;
import com.nassoman.aoe.games.EmpireSummary;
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
import com.nassoman.aoe.repository.game.RuleVariantRepository;
import com.nassoman.aoe.model.game.RuleVariant;
import com.nassoman.aoe.model.vote.Vote;
import com.nassoman.aoe.model.vote.VoteStatus;
import com.nassoman.aoe.model.vote.VoteType;
import com.nassoman.aoe.repository.vote.VoteRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import com.nassoman.aoe.repository.report.CombatReportRepository;
import com.nassoman.aoe.turns.TurnOverview.EmpireOrders;
import com.nassoman.aoe.i18n.NewsText;
import com.nassoman.aoe.i18n.Texts;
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

    /** Text keys of the messages (UC-036). */
    static final String DEADLINE_IN_PAST = "turns.error.deadlineInPast";
    static final String NO_DEADLINE = "turns.error.noDeadline";
    static final String REASON_TOO_LONG = "turns.error.reasonTooLong";
    static final String BAD_INTERVAL = "turns.error.badInterval";
    static final String TIE_DECIDED = "turns.error.tieDecided";

    private static final Logger log = LoggerFactory.getLogger(TurnManagementService.class);

    private final GameSetupService games;
    private final GameRepository gameRepository;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final OrderSheetRepository sheets;
    private final NewsItemRepository news;
    private final TurnSchedule schedule;
    private final CombatReportRepository combats;
    private final TurnEvaluationService evaluation;
    private final VoteRepository votes;
    private final RuleVariantRepository ruleVariants;
    private final BotTypes botTypes;
    private final Clock clock;

    TurnManagementService(GameSetupService games, GameRepository gameRepository, GameTurnRepository turns,
                          EmpireRepository empires, EmpireTurnStateRepository empireStates, OrderSheetRepository sheets,
                          NewsItemRepository news, TurnSchedule schedule, CombatReportRepository combats,
                          TurnEvaluationService evaluation, VoteRepository votes, RuleVariantRepository ruleVariants,
                          BotTypes botTypes, Optional<Clock> clock) {
        this.botTypes = botTypes;
        this.votes = votes;
        this.ruleVariants = ruleVariants;
        this.games = games;
        this.gameRepository = gameRepository;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.sheets = sheets;
        this.news = news;
        this.schedule = schedule;
        this.combats = combats;
        this.evaluation = evaluation;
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
                        empire.getUser() != null ? empire.getUser().displayName()
                                : empire.isBot() ? EmpireSummary.botLabel(botTypes.label(empire.getBotType())) : "", // UC-034 BR-05
                        empire.getStatus() == EmpireStatus.ACTIVE,
                        sheet.map(s -> s.getStatus() == OrderSheetStatus.SUBMITTED
                                ? EmpireOrders.Status.SUBMITTED : EmpireOrders.Status.DRAFT).orElse(EmpireOrders.Status.NONE),
                        sheet.filter(s -> s.getStatus() == OrderSheetStatus.SUBMITTED).map(OrderSheet::getSubmittedAt).orElse(null));
            }).toList();
            return new TurnOverview(game.getGameNumber(), game.getName(), turn.getTurnNumber(), turn.getStatus(),
                    turn.getDeadline(), schedule.earlyStart(game, turn).orElse(null), game.getTurnIntervalDays(),
                    game.isEarlyEvaluation(), rows, role.get().canChange(), turn.getEvaluationError(),
                    schedule.allOrdersIn(game, turn), report.filter(t -> t.getTurnNumber() > 0).map(this::lastEvaluation).orElse(null),
                    ties(game));
        });
    }

    /** UC-019 BR-05: rule questions that closed tied and wait for the GM. */
    private List<TurnOverview.Tie> ties(Game game) {
        return votes.findByGameOrderByOpenedInTurn(game).stream().filter(TurnManagementService::tied)
                .map(v -> new TurnOverview.Tie(v.getId(), v.getQuestion())).toList();
    }

    private static boolean tied(Vote vote) {
        return vote.getVoteType() == VoteType.RULE_QUESTION && vote.getStatus() == VoteStatus.CLOSED && vote.getResult() == null;
    }

    /**
     * UC-019 BR-05: the GM decides a tied rule question. The result is stored as a RuleVariant
     * and announced in the Galactic Media of the report the players are reading.
     */
    @Transactional
    public TurnChange breakTie(int gameNumber, String username, long voteId, boolean accept) {
        if (!mayChange(gameNumber, username)) {
            return new TurnChange.NotFound();
        }
        Optional<OpenTurn> open = changeableTurn(gameNumber);
        if (open.isEmpty()) {
            return new TurnChange.TurnClosed();
        }
        Game game = open.get().game();
        Optional<Vote> vote = votes.findById(voteId).filter(v -> v.getGame().getId().equals(game.getId()))
                .filter(TurnManagementService::tied);
        if (vote.isEmpty()) {
            return new TurnChange.Invalid(Texts.t(TIE_DECIDED));
        }
        vote.get().setResult(accept ? 1 : 0);
        RuleVariant variant = new RuleVariant();
        variant.setGame(game);
        variant.setVariantKey("RULE_QUESTION_" + voteId);
        variant.setVariantValue(accept ? "YES" : "NO");
        variant.setDecidedInTurn(game.getCurrentTurnNumber());
        ruleVariants.save(variant);
        announce(game, NewsCategory.VOTE, "news.turns.tie", vote.get().getQuestion(),
                NewsText.text(accept ? "news.turns.tie.accepted" : "news.turns.tie.official"));
        return new TurnChange.Saved();
    }

    private TurnOverview.LastEvaluation lastEvaluation(GameTurn turn) {
        List<NewsItem> items = news.findByTurnAndReviewStatusOrderById(turn, ReviewStatus.PUBLISHED).stream()
                .filter(n -> n.getSource() == NewsSource.SYSTEM).toList();
        return new TurnOverview.LastEvaluation(turn.getTurnNumber(), turn.getEvaluatedAt(),
                (int) combats.findByTurnOrderByPlanetNumber(turn).stream().filter(c -> c.getAttackStrength() != null).count(),
                count(items, NewsCategory.OWNERSHIP_CHANGE), count(items, NewsCategory.REVOLT) + count(items, NewsCategory.REVOLUTION),
                count(items, NewsCategory.SHORTAGE), count(items, NewsCategory.NMR), items.stream().map(n -> NewsText.render(n, Texts.locale())).toList(),
                turn.getNeutralNotes() == null ? List.of() : List.of(turn.getNeutralNotes().split("\n"))); // UC-027
    }

    private static int count(List<NewsItem> items, NewsCategory category) {
        return (int) items.stream().filter(n -> n.getCategory() == category).count();
    }

    /**
     * UC-020 AF-2 step 4 ("Evaluate now", once all orders are in) and UC-021 AF-1 ("Evaluate
     * turn", after a failed evaluation). Not transactional: the evaluation runs in its own.
     *
     * @return empty if the user may not start it, or the turn cannot be started now
     */
    public Optional<TurnEvaluationService.Result> evaluate(int gameNumber, String username) {
        if (!mayChange(gameNumber, username)) {
            return Optional.empty(); // BR-04
        }
        Optional<OpenTurn> open = openTurn(gameNumber).filter(o -> o.turn().getStatus() == TurnStatus.OPEN);
        if (open.isEmpty()) {
            return Optional.empty();
        }
        GameTurn turn = open.get().turn();
        boolean retry = turn.getEvaluationFailedAt() != null;
        if (!retry && !schedule.allOrdersIn(open.get().game(), turn)) {
            return Optional.empty();
        }
        log.info("Game {} turn {} started by its game master", gameNumber, turn.getTurnNumber());
        return Optional.of(evaluation.evaluate(turn.getId(), retry));
    }

    /**
     * Main Flow steps 2–4 and AF-1. A later deadline needs a reason and is announced in the
     * Galactic Media (BR-03); an earlier one is announced without a reason.
     *
     * @param zone the game master's time zone; since UC-036 each reader sees the announced deadline
     *             in their own zone, so it is no longer part of the text
     */
    @Transactional
    public TurnChange changeDeadline(int gameNumber, String username, Instant deadline, String reason, ZoneId zone) {
        if (!mayChange(gameNumber, username)) {
            return new TurnChange.NotFound(); // BR-04
        }
        Optional<OpenTurn> open = changeableTurn(gameNumber);
        if (open.isEmpty()) {
            return new TurnChange.TurnClosed();
        }
        if (deadline == null) {
            return new TurnChange.Invalid(Texts.t(NO_DEADLINE));
        }
        if (!deadline.isAfter(Instant.now(clock))) {
            return new TurnChange.Invalid(Texts.t(DEADLINE_IN_PAST)); // step 3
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
            return new TurnChange.Invalid(Texts.t(REASON_TOO_LONG, MAX_REASON_LENGTH));
        }
        String when = NewsText.time(deadline); // UC-036: each reader sees it in their own time zone and language
        turn.setDeadline(deadline);
        if (later) {
            announce(open.get().game(), "news.turns.postponed", turn.getTurnNumber(), when, why);
        } else if (why.isEmpty()) {
            announce(open.get().game(), "news.turns.movedForward", turn.getTurnNumber(), when);
        } else {
            announce(open.get().game(), "news.turns.movedForwardReason", turn.getTurnNumber(), when, why);
        }
        log.info("Deadline of game {} turn {} changed by its game master", gameNumber, turn.getTurnNumber());
        return new TurnChange.Saved();
    }

    /** AF-3: the days between turns apply from the next turn on; both changes are announced. */
    @Transactional
    public TurnChange changeSettings(int gameNumber, String username, Integer days, boolean earlyEvaluation) {
        if (!mayChange(gameNumber, username)) {
            return new TurnChange.NotFound(); // BR-04
        }
        Optional<OpenTurn> open = changeableTurn(gameNumber);
        if (open.isEmpty()) {
            return new TurnChange.TurnClosed();
        }
        if (days == null || days < GameSettings.MIN_DAYS || days > GameSettings.MAX_DAYS) {
            return new TurnChange.Invalid(Texts.t(BAD_INTERVAL));
        }
        Game game = open.get().game();
        if (days != game.getTurnIntervalDays()) {
            game.setTurnIntervalDays(days);
            announce(game, "news.turns.interval", days);
        }
        if (earlyEvaluation != game.isEarlyEvaluation()) {
            game.setEarlyEvaluation(earlyEvaluation);
            announce(game, earlyEvaluation ? "news.turns.earlyOn" : "news.turns.earlyOff");
        }
        return new TurnChange.Saved();
    }

    private boolean mayChange(int gameNumber, String username) {
        return games.role(gameNumber, username, false).filter(GameRole::canChange).isPresent();
    }

    private record OpenTurn(Game game, GameTurn turn) {
    }

    /** The current turn while it is open or being evaluated. */
    private Optional<OpenTurn> openTurn(int gameNumber) {
        return gameRepository.findByGameNumber(gameNumber).filter(g -> g.getStatus() == GameStatus.ACTIVE)
                .flatMap(game -> turns.findTopByGameOrderByTurnNumberDesc(game)
                        .filter(t -> t.getStatus() != TurnStatus.EVALUATED).map(t -> new OpenTurn(game, t)));
    }

    /** Changes need an open turn that is not being evaluated. */
    private Optional<OpenTurn> changeableTurn(int gameNumber) {
        return openTurn(gameNumber).filter(o -> o.turn().getStatus() == TurnStatus.OPEN);
    }

    private String ruler(Empire empire, Optional<GameTurn> report) {
        return report.flatMap(t -> empireStates.findByEmpireAndTurn(empire, t)).map(EmpireTurnState::getRulerName)
                .orElseGet(() -> Texts.t("turns.ruler", empire.getPlayerNumber()));
    }

    /**
     * BR-03, AF-3: published with the last evaluated turn, so players see it in the report
     * they are reading now.
     */
    private void announce(Game game, String key, Object... args) {
        announce(game, NewsCategory.SCHEDULE, key, args);
    }

    /** UC-036 BR-07: written by the system on the GM's behalf, so stored as a message in every language. */
    private void announce(Game game, NewsCategory category, String key, Object... args) {
        GameTurn report = turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED).orElseThrow();
        NewsItem item = new NewsItem();
        item.setGame(game);
        item.setTurn(report);
        item.setSource(NewsSource.GAME_MASTER);
        item.setCategory(category);
        item.setReviewStatus(ReviewStatus.PUBLISHED);
        NewsText.apply(item, key, args);
        news.save(item);
    }
}
