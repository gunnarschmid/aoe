package com.nassoman.aoe.seats;

import com.nassoman.aoe.games.EmpireSummary;
import com.nassoman.aoe.games.GameRole;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.bots.BotRunner;
import com.nassoman.aoe.bots.BotTypes;
import com.nassoman.aoe.i18n.Languages;
import com.nassoman.aoe.i18n.NewsText;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.mail.Mailer;
import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.NewsSource;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListEntry;
import com.nassoman.aoe.model.waitinglist.WaitingListStatus;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.SeatDepartureRepository;
import com.nassoman.aoe.model.game.SeatDeparture;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import com.nassoman.aoe.repository.report.GnpEntryRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.waitinglist.WaitingListEntryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Seats that change hands (UC-024): players who miss turns or leave, and stand-by players
 * who take their place.
 */
@Service
public class SeatService {

    /** BR-01 */
    public static final int MISSED_TURNS = EmpireSummary.MISSED_TURNS_FOR_REMOVAL;

    /** Text keys (UC-036). */
    static final String NOT_REMOVABLE = "seats.error.notRemovable";
    static final String NOT_OFFERABLE = "seats.error.notOfferable";
    static final String NO_STANDBY = "seats.noStandby";
    static final String EVALUATING = "seats.error.evaluating";
    static final String NO_OFFER = "seats.error.noOffer";
    static final String NOT_WITHDRAWABLE = "seats.error.notWithdrawable";
    static final String NOT_GIVABLE = "seats.error.notGivable";
    static final String NOT_A_BOT = "seats.error.notABot";
    static final String NO_BOT_TYPE = "seats.error.noBotType";

    /** Galactic Media keys (UC-036 BR-07): a departure is "{0} {1}", who left and what becomes of the empire. */
    static final String DEPARTURE = "news.seats.departure";
    static final String WAITS = "news.seats.waits";
    static final String TAKEN_OVER = "news.seats.takenOver";

    /** How long a stand-by player has to answer an offer before it passes on (2026-12-24). */
    public static final Duration OFFER_VALIDITY = Duration.ofDays(7);

    private static final Logger log = LoggerFactory.getLogger(SeatService.class);

    private final GameRepository games;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final PlanetTurnStateRepository planets;
    private final FleetRepository fleets;
    private final GnpEntryRepository gnp;
    private final SeatDepartureRepository departures;
    private final OrderSheetRepository sheets;
    private final NewsItemRepository news;
    private final WaitingListEntryRepository entries;
    private final AppUserRepository users;
    private final GameSetupService roles;
    private final Mailer mailer;
    private final BotTypes botTypes;
    private final BotRunner bots;
    private final String baseUrl;
    private final Clock clock;

    SeatService(GameRepository games, GameTurnRepository turns, EmpireRepository empires,
                EmpireTurnStateRepository empireStates, PlanetTurnStateRepository planets, FleetRepository fleets,
                GnpEntryRepository gnp, SeatDepartureRepository departures, OrderSheetRepository sheets, NewsItemRepository news,
                WaitingListEntryRepository entries, AppUserRepository users, GameSetupService roles, Mailer mailer,
                BotTypes botTypes, BotRunner bots, @Value("${aoe.base-url}") String baseUrl, Optional<Clock> clock) {
        this.games = games;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.planets = planets;
        this.fleets = fleets;
        this.gnp = gnp;
        this.departures = departures;
        this.sheets = sheets;
        this.news = news;
        this.entries = entries;
        this.users = users;
        this.roles = roles;
        this.mailer = mailer;
        this.botTypes = botTypes;
        this.bots = bots;
        this.baseUrl = baseUrl;
        this.clock = clock.orElseGet(Clock::systemUTC);
    }

    // --- The game master (Main Flow steps 2–4) ---------------------------------------------

    /** Step 2, BR-01, BR-07: a seat the GM may take away from its player. */
    public static boolean removable(Empire empire) {
        return empire.getStatus() == EmpireStatus.ACTIVE && !empire.isBot() // UC-034: a bot is removed with AF-3 there
                && (empire.getConsecutiveNmr() >= MISSED_TURNS || empire.getUser() == null || !empire.getUser().isEnabled());
    }

    /** Step 3: the GM confirms the removal; the seat is offered to the first stand-by player (step 4). */
    @Transactional
    public SeatResult remove(int gameNumber, String username, int playerNumber) {
        Optional<Empire> empire = gmSeat(gameNumber, username, playerNumber);
        if (empire.isEmpty()) {
            return new SeatResult.NotFound();
        }
        if (!removable(empire.get())) {
            return new SeatResult.Rejected(Texts.t(NOT_REMOVABLE, MISSED_TURNS));
        }
        if (evaluating(empire.get().getGame())) {
            return new SeatResult.Rejected(Texts.t(EVALUATING));
        }
        String ruler = ruler(empire.get());
        boolean disabled = empire.get().getUser() != null && !empire.get().getUser().isEnabled()
                && empire.get().getConsecutiveNmr() < MISSED_TURNS;
        vacate(empire.get(), SeatDeparture.Reason.REMOVED, removal(ruler, disabled), NewsText.text(WAITS));
        return new SeatResult.Done(Texts.t(offerNext(empire.get(), null) ? "seats.removedOffered" : "seats.removedNoStandby"));
    }

    private static String removal(String ruler, boolean disabled) {
        return disabled ? NewsText.text("news.seats.removedDisabled", ruler)
                : NewsText.text("news.seats.removed", ruler, MISSED_TURNS);
    }

    // --- Bots (UC-034) -------------------------------------------------------------------------

    /**
     * UC-034 AF-1: a vacant seat goes to a bot. An open offer is withdrawn without passing on;
     * the stand-by player moves to the end of the list, as in UC-024 AF-5.
     */
    @Transactional
    public SeatResult giveToBot(int gameNumber, String username, int playerNumber, String botType) {
        Optional<Empire> empire = gmSeat(gameNumber, username, playerNumber);
        if (empire.isEmpty()) {
            return new SeatResult.NotFound();
        }
        if (!botTypes.exists(botType)) {
            return new SeatResult.Rejected(Texts.t(NO_BOT_TYPE)); // AF-8
        }
        if (empire.get().getStatus() != EmpireStatus.VACANT) {
            return new SeatResult.Rejected(Texts.t(NOT_GIVABLE));
        }
        if (evaluating(empire.get().getGame())) {
            return new SeatResult.Rejected(Texts.t(EVALUATING)); // AF-5
        }
        WaitingListEntry offered = empire.get().getOfferedEntry();
        if (offered != null) {
            withdraw(empire.get(), offered);
        }
        String ruler = ruler(empire.get());
        seatBot(empire.get(), botType);
        publish(empire.get().getGame(), TAKEN_OVER, ruler); // step 4, BR-05
        return new SeatResult.Done(Texts.t("seats.botSeat", botTypes.label(botType)));
    }

    /** UC-034 AF-2: a player the GM may remove (BR-01, BR-07) is replaced by a bot at once. */
    @Transactional
    public SeatResult replaceWithBot(int gameNumber, String username, int playerNumber, String botType) {
        Optional<Empire> empire = gmSeat(gameNumber, username, playerNumber);
        if (empire.isEmpty()) {
            return new SeatResult.NotFound();
        }
        if (!botTypes.exists(botType)) {
            return new SeatResult.Rejected(Texts.t(NO_BOT_TYPE));
        }
        if (!removable(empire.get())) {
            return new SeatResult.Rejected(Texts.t(NOT_REMOVABLE, MISSED_TURNS));
        }
        if (evaluating(empire.get().getGame())) {
            return new SeatResult.Rejected(Texts.t(EVALUATING));
        }
        String ruler = ruler(empire.get());
        boolean disabled = empire.get().getUser() != null && !empire.get().getUser().isEnabled()
                && empire.get().getConsecutiveNmr() < MISSED_TURNS;
        vacate(empire.get(), SeatDeparture.Reason.REMOVED, removal(ruler, disabled), NewsText.text("news.seats.newRuler"));
        seatBot(empire.get(), botType);
        return new SeatResult.Done(Texts.t("seats.removedBot", botTypes.label(botType)));
    }

    /** UC-034 AF-3: the bot leaves; the seat is offered to the first stand-by player. */
    @Transactional
    public SeatResult removeBot(int gameNumber, String username, int playerNumber) {
        Optional<Empire> empire = gmSeat(gameNumber, username, playerNumber);
        if (empire.isEmpty()) {
            return new SeatResult.NotFound();
        }
        if (!empire.get().isBot() || empire.get().getStatus() != EmpireStatus.ACTIVE) {
            return new SeatResult.Rejected(Texts.t(NOT_A_BOT));
        }
        if (evaluating(empire.get().getGame())) {
            return new SeatResult.Rejected(Texts.t(EVALUATING));
        }
        empire.get().setBotType(null);
        vacate(empire.get(), SeatDeparture.Reason.LEFT, NewsText.text("news.seats.left", ruler(empire.get())),
                NewsText.text(WAITS));
        return new SeatResult.Done(Texts.t(offerNext(empire.get(), null) ? "seats.botLeftOffered" : "seats.botLeftNoStandby"));
    }

    /** UC-034 AF-4: the new type gives the open turn's orders again. */
    @Transactional
    public SeatResult changeBotType(int gameNumber, String username, int playerNumber, String botType) {
        Optional<Empire> empire = gmSeat(gameNumber, username, playerNumber);
        if (empire.isEmpty()) {
            return new SeatResult.NotFound();
        }
        if (!botTypes.exists(botType)) {
            return new SeatResult.Rejected(Texts.t(NO_BOT_TYPE));
        }
        if (!empire.get().isBot() || empire.get().getStatus() != EmpireStatus.ACTIVE) {
            return new SeatResult.Rejected(Texts.t(NOT_A_BOT));
        }
        if (evaluating(empire.get().getGame())) {
            return new SeatResult.Rejected(Texts.t(EVALUATING));
        }
        if (!botType.equals(empire.get().getBotType())) {
            dropOpenSheet(empire.get());
            empire.get().setBotType(botType);
            bots.playAfterCommit(gameNumber);
        }
        return new SeatResult.Done(Texts.t("seats.botSeat", botTypes.label(botType)));
    }

    /** UC-024 AF-5: the offer ends; the stand-by player moves to the end of the list and hears about it. */
    private void withdraw(Empire empire, WaitingListEntry entry) {
        Game game = empire.getGame();
        clearOffer(empire);
        toEndOfStandby(entry);
        AppUser user = entry.getUser();
        mail(user, "seats.mail.withdrawn", new Object[] {game.getGameNumber()},
                user.getUsername(), game.getGameNumber(), game.getName());
    }

    private void seatBot(Empire empire, String botType) {
        empire.setBotType(botType);
        empire.setStatus(EmpireStatus.ACTIVE);
        empire.setConsecutiveNmr(0);
        empire.setJoinedAt(Instant.now(clock));
        empires.saveAndFlush(empire);
        bots.playAfterCommit(empire.getGame().getGameNumber()); // Main Flow step 5 for the open turn
    }

    private void dropOpenSheet(Empire empire) {
        turns.findTopByGameAndStatusOrderByTurnNumberDesc(empire.getGame(), TurnStatus.OPEN)
                .flatMap(turn -> sheets.findByEmpireAndTurn(empire, turn)).ifPresent(sheets::delete);
    }

    /** Step 4 again, for a vacant seat without an offer (after AF-2 or AF-3). */
    @Transactional
    public SeatResult offer(int gameNumber, String username, int playerNumber) {
        Optional<Empire> empire = gmSeat(gameNumber, username, playerNumber);
        if (empire.isEmpty()) {
            return new SeatResult.NotFound();
        }
        if (empire.get().getStatus() != EmpireStatus.VACANT || empire.get().getOfferedEntry() != null) {
            return new SeatResult.Rejected(Texts.t(NOT_OFFERABLE));
        }
        return offerNext(empire.get(), null) ? new SeatResult.Done(Texts.t("seats.offered"))
                : new SeatResult.Rejected(Texts.t(NO_STANDBY));
    }

    /** The GM takes an open offer back; it passes to the next stand-by player at once (2026-12-24). */
    @Transactional
    public SeatResult withdrawOffer(int gameNumber, String username, int playerNumber) {
        Optional<Empire> empire = gmSeat(gameNumber, username, playerNumber);
        if (empire.isEmpty()) {
            return new SeatResult.NotFound();
        }
        if (empire.get().getStatus() != EmpireStatus.VACANT || empire.get().getOfferedEntry() == null) {
            return new SeatResult.Rejected(Texts.t(NOT_WITHDRAWABLE));
        }
        WaitingListEntry entry = empire.get().getOfferedEntry();
        withdraw(empire.get(), entry);
        return new SeatResult.Done(Texts.t(offerNext(empire.get(), entry) ? "seats.withdrawnOffered" : "seats.withdrawnNoStandby"));
    }

    /**
     * Offers not answered within {@link #OFFER_VALIDITY} pass on, as if declined (2026-12-24).
     *
     * @return the number of expired offers
     */
    @Transactional
    public int expireOffers() {
        List<Empire> expired = empires.findByOfferedAtBefore(Instant.now(clock).minus(OFFER_VALIDITY));
        for (Empire empire : expired) {
            WaitingListEntry entry = empire.getOfferedEntry();
            Game game = empire.getGame();
            clearOffer(empire);
            toEndOfStandby(entry);
            mail(entry.getUser(), "seats.mail.expired", new Object[] {game.getGameNumber()},
                    entry.getUser().getUsername(), game.getGameNumber(), game.getName(), OFFER_VALIDITY.toDays());
            reofferOrTell(empire, entry, "seats.mail.what.expired", OFFER_VALIDITY.toDays());
            log.info("The offer of seat {} in game {} expired", empire.getPlayerNumber(), game.getGameNumber());
        }
        return expired.size();
    }

    /**
     * UC-032: the admin disabled the account. A seat offered to it passes on at once; the entry
     * keeps its place on the stand-by list (UC-032 BR-04).
     */
    @Transactional
    public void accountDisabled(AppUser user) {
        entries.findByUserAndListTypeAndStatus(user, WaitingListType.STANDBY, WaitingListStatus.WAITING)
                .ifPresent(entry -> empires.findByOfferedEntry(entry).ifPresent(empire -> {
                    clearOffer(empire);
                    reofferOrTell(empire, entry, "seats.mail.what.disabled");
                }));
    }

    private void toEndOfStandby(WaitingListEntry entry) {
        entry.setListPosition(entries.findTopByListTypeOrderByListPositionDesc(WaitingListType.STANDBY)
                .map(WaitingListEntry::getListPosition).orElse(0) + 1);
    }

    private static boolean expired(Empire empire, Instant now) {
        return empire.getOfferedAt() != null && empire.getOfferedAt().isBefore(now.minus(OFFER_VALIDITY));
    }

    private Optional<Empire> gmSeat(int gameNumber, String username, int playerNumber) {
        return roles.role(gameNumber, username, false).filter(GameRole::canChange)
                .flatMap(role -> games.findByGameNumber(gameNumber)).filter(g -> g.getStatus() == GameStatus.ACTIVE)
                .flatMap(game -> empires.findByGameAndPlayerNumber(game, playerNumber));
    }

    // --- The player (AF-1) -------------------------------------------------------------------

    /** AF-1, BR-02: the player leaves at any time, without a reason. */
    @Transactional
    public SeatResult leave(int gameNumber, String username) {
        Optional<Empire> empire = user(username).flatMap(user -> games.findByGameNumber(gameNumber)
                        .filter(g -> g.getStatus() == GameStatus.ACTIVE)
                        .flatMap(game -> empires.findByGameAndUser(game, user)))
                .filter(e -> e.getStatus() == EmpireStatus.ACTIVE);
        if (empire.isEmpty()) {
            return new SeatResult.NotFound();
        }
        if (evaluating(empire.get().getGame())) {
            return new SeatResult.Rejected(Texts.t(EVALUATING));
        }
        Game game = empire.get().getGame();
        String ruler = ruler(empire.get());
        vacate(empire.get(), SeatDeparture.Reason.LEFT, NewsText.text("news.seats.left", ruler), NewsText.text(WAITS));
        boolean offered = offerNext(empire.get(), null);
        mail(game.getGameMaster(), offered ? "seats.mail.left.offered" : "seats.mail.left.vacant",
                new Object[] {ruler, game.getGameNumber()},
                ruler, empire.get().getPlayerNumber(), game.getGameNumber(), game.getName(), gamePage(game));
        return new SeatResult.Done(Texts.t("seats.leftGame"));
    }

    // --- The stand-by player (steps 5–6, AF-2) -----------------------------------------------

    /** Step 5: the seat offered to this user, if any. */
    @Transactional(readOnly = true)
    public Optional<SeatOffer> offerFor(String username) {
        return standbyEntry(username).flatMap(empires::findByOfferedEntry)
                .filter(e -> !expired(e, Instant.now(clock))).map(this::describe);
    }

    /** Step 6, BR-03: the user takes the seat. */
    @Transactional
    public SeatResult accept(String username, int gameNumber) {
        Optional<WaitingListEntry> entry = standbyEntry(username);
        Optional<Empire> empire = entry.flatMap(empires::findByOfferedEntry)
                .filter(e -> e.getGame().getGameNumber() == gameNumber && e.getGame().getStatus() == GameStatus.ACTIVE)
                .filter(e -> !expired(e, Instant.now(clock)));
        if (empire.isEmpty()) {
            return new SeatResult.Rejected(Texts.t(NO_OFFER));
        }
        Empire seat = empire.get();
        if (!eligible(entry.get().getUser(), seat.getGame())) { // BR-04, BR-06, checked again
            clearOffer(seat);
            offerNext(seat, entry.get());
            return new SeatResult.Rejected(Texts.t(NO_OFFER));
        }
        String ruler = ruler(seat);
        clearOffer(seat);
        seat.setUser(entry.get().getUser());
        seat.setStatus(EmpireStatus.ACTIVE);
        seat.setConsecutiveNmr(0);
        seat.setJoinedAt(Instant.now(clock));
        entry.get().setStatus(WaitingListStatus.ASSIGNED);
        publish(seat.getGame(), TAKEN_OVER, ruler);
        Game game = seat.getGame();
        mail(game.getGameMaster(), "seats.mail.newPlayer", new Object[] {game.getGameNumber()},
                entry.get().getUser().getUsername(), ruler, seat.getPlayerNumber(), game.getGameNumber(), game.getName());
        return new SeatResult.Done(Texts.t("seats.welcome", ruler));
    }

    /** AF-2: back to the end of the stand-by list; the next stand-by player gets the offer. */
    @Transactional
    public SeatResult decline(String username, int gameNumber) {
        Optional<WaitingListEntry> entry = standbyEntry(username);
        Optional<Empire> empire = entry.flatMap(empires::findByOfferedEntry)
                .filter(e -> e.getGame().getGameNumber() == gameNumber);
        if (empire.isEmpty()) {
            return new SeatResult.Rejected(Texts.t(NO_OFFER));
        }
        clearOffer(empire.get());
        toEndOfStandby(entry.get());
        reofferOrTell(empire.get(), entry.get(), "seats.mail.what.declined");
        return new SeatResult.Done(Texts.t("seats.declined"));
    }

    /** A stand-by player left the list while a seat was offered to them: as AF-2, without the new place. */
    @Transactional
    public void withdrawn(WaitingListEntry entry) {
        empires.findByOfferedEntry(entry).ifPresent(empire -> {
            clearOffer(empire);
            reofferOrTell(empire, entry, "seats.mail.what.left");
        });
    }

    /** @param what the key of what the stand-by player did, with its parameters */
    private void reofferOrTell(Empire empire, WaitingListEntry previous, String what, Object... whatArgs) {
        if (!offerNext(empire, previous)) { // AF-3
            Game game = empire.getGame();
            AppUser gm = game.getGameMaster();
            String did = Texts.t(language(gm), what, whatArgs);
            mail(gm, "seats.mail.vacant", new Object[] {game.getGameNumber()},
                    previous.getUser().getUsername(), did, ruler(empire), empire.getPlayerNumber(), game.getGameNumber(),
                    gamePage(game));
        }
    }

    // --- Internals ---------------------------------------------------------------------------

    /** Step 3 and AF-1: no user, VACANT, and the draft of the open turn is dropped. */
    private void vacate(Empire empire, SeatDeparture.Reason reason, String who, String then) {
        Game game = empire.getGame();
        if (empire.getUser() != null) {
            departures.save(new SeatDeparture(empire, empire.getUser(), reason, Instant.now(clock)));
        }
        dropOpenSheet(empire);
        empire.setUser(null);
        empire.setStatus(EmpireStatus.VACANT);
        publish(game, DEPARTURE, who, then);
    }

    /**
     * Step 4: the first stand-by player who may take the seat (BR-03, BR-04, BR-06), other than
     * {@code skip}. Returns false if there is none (AF-3).
     */
    private boolean offerNext(Empire empire, WaitingListEntry skip) {
        Optional<WaitingListEntry> next = entries
                .findByListTypeAndStatusOrderByListPosition(WaitingListType.STANDBY, WaitingListStatus.WAITING).stream()
                .filter(e -> skip == null || !e.getId().equals(skip.getId()))
                .filter(e -> eligible(e.getUser(), empire.getGame()))
                .filter(e -> empires.findByOfferedEntry(e).isEmpty())
                .findFirst();
        if (next.isEmpty()) {
            return false;
        }
        empire.setOfferedEntry(next.get());
        empire.setOfferedAt(Instant.now(clock));
        empires.saveAndFlush(empire); // the unique offered entry guards against a second offer at the same time
        AppUser user = next.get().getUser();
        mail(user, "seats.mail.offer", new Object[] {empire.getGame().getGameNumber()},
                user.getUsername(), empire.getGame().getGameNumber(), empire.getGame().getName(), baseUrl + "/");
        return true;
    }

    /**
     * BR-04, BR-06: an enabled player who neither plays in nor runs this game, and never left
     * or lost a seat in it.
     */
    private boolean eligible(AppUser user, Game game) {
        return user.isEnabled() && user.getRole() == Role.USER
                && !Objects.equals(game.getGameMaster().getId(), user.getId())
                && empires.findByGameAndUser(game, user).isEmpty()
                && !departures.existsByEmpireGameAndUser(game, user);
    }

    private void clearOffer(Empire empire) {
        empire.setOfferedEntry(null);
        empire.setOfferedAt(null);
        empires.saveAndFlush(empire);
    }

    private boolean evaluating(Game game) {
        return turns.findTopByGameOrderByTurnNumberDesc(game).map(t -> t.getStatus() == TurnStatus.EVALUATING).orElse(false);
    }

    private SeatOffer describe(Empire empire) {
        Game game = empire.getGame();
        Optional<GameTurn> latest = turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED);
        Optional<EmpireTurnState> state = latest.flatMap(t -> empireStates.findByEmpireAndTurn(empire, t));
        List<Fleet> own = latest.map(t -> fleets.findByTurnAndOwner(t, empire)).orElse(List.of());
        int planetCount = latest.map(t -> (int) planets.findByTurnOrderByPlanetNumber(t).stream()
                .filter(p -> p.getOwner() != null && p.getOwner().getId().equals(empire.getId())).count()).orElse(0);
        Integer position = latest.filter(t -> t.getTurnNumber() > 0).flatMap(t -> gnp.findByTurnAndEmpire(t, empire))
                .map(e -> e.getGnpPosition()).orElse(null);
        GameTurn open = turns.findTopByGameOrderByTurnNumberDesc(game).orElseThrow();
        return new SeatOffer(game.getGameNumber(), game.getName(), empire.getPlayerNumber(), ruler(empire),
                state.map(EmpireTurnState::getEmpireName).orElse(""), open.getTurnNumber(), open.getDeadline(), planetCount,
                own.stream().mapToInt(Fleet::getFighters).sum(), own.stream().mapToInt(Fleet::getTransporters).sum(),
                state.map(EmpireTurnState::getPoliticalPoints).orElse(0), position, empire.getOfferedAt());
    }

    /** The ruler's name at the end of the latest evaluated turn. */
    private String ruler(Empire empire) {
        return turns.findTopByGameAndStatusOrderByTurnNumberDesc(empire.getGame(), TurnStatus.EVALUATED)
                .flatMap(t -> empireStates.findByEmpireAndTurn(empire, t)).map(EmpireTurnState::getRulerName)
                .orElseGet(() -> Texts.t("seats.ruler", empire.getPlayerNumber()));
    }

    /** Published with the latest evaluated turn, so the players see it in the report they are reading. */
    private void publish(Game game, String key, Object... args) {
        GameTurn report = turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED).orElseThrow();
        NewsItem item = new NewsItem();
        item.setGame(game);
        item.setTurn(report);
        item.setSource(NewsSource.SYSTEM);
        item.setCategory(NewsCategory.PLAYER_CHANGE);
        item.setReviewStatus(ReviewStatus.PUBLISHED);
        NewsText.apply(item, key, args); // UC-036 BR-07
        news.save(item);
    }

    private Optional<WaitingListEntry> standbyEntry(String username) {
        return user(username).flatMap(u -> entries.findByUserAndListTypeAndStatus(u, WaitingListType.STANDBY,
                WaitingListStatus.WAITING));
    }

    private Optional<AppUser> user(String username) {
        return username == null ? Optional.empty() : users.findByUsernameKey(AppUser.usernameKey(username));
    }

    private String gamePage(Game game) {
        return baseUrl + "/games/" + game.getGameNumber() + "/admin";
    }

    /** UC-036 BR-09: the recipient's language, English if they have none. */
    private static Locale language(AppUser user) {
        Locale language = user == null ? null : Languages.of(user.getLanguage());
        return language != null ? language : Languages.ENGLISH;
    }

    /**
     * A mail in the recipient's language (UC-036 BR-09): {@code key + ".subject"} with
     * {@code subjectArgs}, {@code key + ".body"} with {@code bodyArgs}.
     */
    private void mail(AppUser to, String key, Object[] subjectArgs, Object... bodyArgs) {
        if (to == null || !to.isEnabled()) {
            return;
        }
        Locale language = language(to);
        mail(to, Texts.t(language, key + ".subject", subjectArgs), Texts.t(language, key + ".body", bodyArgs));
    }

    /** Mails go out once the change is committed; a failed mail never undoes it. */
    private void mail(AppUser to, String subject, String body) {
        if (to == null || !to.isEnabled()) {
            return;
        }
        String email = to.getEmail();
        Runnable send = () -> {
            try {
                mailer.send(email, subject, body);
            } catch (RuntimeException e) {
                log.warn("Could not send \"{}\"", subject, e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }
}
