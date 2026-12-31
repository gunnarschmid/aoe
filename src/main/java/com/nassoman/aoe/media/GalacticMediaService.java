package com.nassoman.aoe.media;

import com.nassoman.aoe.i18n.Languages;
import com.nassoman.aoe.i18n.NewsText;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.games.GameRole;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.mail.Mailer;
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
import com.nassoman.aoe.model.orders.RenameOrder;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * UC-025: the game master reviews and adds to the Galactic Media of the open turn. Everything
 * they leave alone is published with the turn report (BR-04, done by the turn evaluation).
 */
@Service
public class GalacticMediaService {

    public static final int MAX_EDITORIAL = 2000;
    public static final int MAX_REASON = 255;

    /** Text keys (UC-036). */
    static final String EDITORIAL_SAVED = "media.editorialSaved";
    static final String EDITORIAL_REMOVED = "media.editorialRemoved";
    static final String EMPTY_EDITORIAL = "media.error.emptyEditorial";
    static final String EDITORIAL_TOO_LONG = "media.error.editorialTooLong";
    static final String NO_RECIPIENT = "media.error.noRecipient";
    static final String NO_REASON = "media.error.noReason";
    static final String REASON_TOO_LONG = "media.error.reasonTooLong";
    static final String PRESS_REJECTED = "media.pressRejected";
    static final String PRESS_RESTORED = "media.pressRestored";
    static final String NAME_REJECTED = "media.nameRejected";
    static final String NAME_RESTORED = "media.nameRestored";
    static final String ALL_EMPIRES = "media.allEmpires";

    private static final Logger log = LoggerFactory.getLogger(GalacticMediaService.class);

    private final GameRepository games;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final PlanetTurnStateRepository planets;
    private final OrderSheetRepository sheets;
    private final NewsItemRepository news;
    private final GameSetupService setup;
    private final Mailer mailer;
    private final String baseUrl;

    public GalacticMediaService(GameRepository games, GameTurnRepository turns, EmpireRepository empires,
                                EmpireTurnStateRepository empireStates, PlanetTurnStateRepository planets,
                                OrderSheetRepository sheets, NewsItemRepository news, GameSetupService setup, Mailer mailer,
                                @Value("${aoe.base-url}") String baseUrl) {
        this.games = games;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.planets = planets;
        this.sheets = sheets;
        this.news = news;
        this.setup = setup;
        this.mailer = mailer;
        this.baseUrl = baseUrl;
    }

    /** Main Flow step 1. Empty for anyone but the game master and the admin, and without an open turn. */
    @Transactional(readOnly = true)
    public Optional<MediaDesk> desk(int gameNumber, String username, boolean admin) {
        Optional<GameRole> role = setup.role(gameNumber, username, admin);
        return role.flatMap(r -> openTurn(gameNumber)).map(turn -> {
            Game game = turn.getGame();
            GameTurn report = turns.findByGameAndTurnNumber(game, turn.getTurnNumber() - 1).orElseThrow();
            Map<Integer, String> rulers = rulers(report);
            List<Empire> all = empires.findByGameOrderByPlayerNumber(game);
            List<MediaDesk.Recipient> recipients = all.stream().filter(e -> e.getStatus() == EmpireStatus.ACTIVE)
                    .map(e -> new MediaDesk.Recipient(e.getPlayerNumber(), ruler(rulers, e))).toList();
            List<NewsItem> queued = news.findByTurnOrderById(turn);
            List<MediaDesk.Editorial> editorials = queued.stream().filter(n -> n.getSource() == NewsSource.GAME_MASTER)
                    .map(n -> new MediaDesk.Editorial(n.getId(), to(n, rulers), n.getBody())).toList();
            List<MediaDesk.Press> press = queued.stream().filter(n -> n.getSource() == NewsSource.PLAYER)
                    .sorted(Comparator.comparing(n -> n.getAuthorEmpire().getPlayerNumber()))
                    .map(n -> {
                        Empire author = n.getAuthorEmpire();
                        return new MediaDesk.Press(n.getId(), author.getPlayerNumber(), ruler(rulers, author),
                                author.getUser() == null ? "" : author.getUser().displayName(),
                                n.getSignature() == null ? "" : n.getSignature(), n.getBody(),
                                n.getReviewStatus() == ReviewStatus.REJECTED, n.getRejectionReason());
                    }).toList();
            Map<Integer, String> planetNames = new HashMap<>();
            planets.findByTurnOrderByPlanetNumber(report).forEach(p -> planetNames.put(p.getPlanetNumber(), p.getName()));
            List<MediaDesk.Name> names = sheets.findByTurn(turn).stream()
                    .sorted(Comparator.comparing(s -> s.getEmpire().getPlayerNumber()))
                    .flatMap(sheet -> sheet.getRenameOrders().stream()
                            .sorted(Comparator.comparing((RenameOrder r) -> r.getTarget().ordinal())
                                    .thenComparing(r -> Objects.requireNonNullElse(r.getPlanetNumber(), 0)))
                            .map(r -> name(sheet, r, rulers, planetNames, report)))
                    .toList();
            List<MediaDesk.Published> published = news.findByTurnAndReviewStatusOrderById(report, ReviewStatus.PUBLISHED).stream()
                    .map(n -> new MediaDesk.Published(category(n.getCategory()), source(n, rulers), to(n, rulers), NewsText.render(n, Texts.locale()),
                            n.getSource() == NewsSource.SYSTEM))
                    .toList();
            return new MediaDesk(game.getGameNumber(), game.getName(), turn.getTurnNumber(),
                    role.get().canChange() && turn.getStatus() == TurnStatus.OPEN, turn.getStatus() == TurnStatus.EVALUATING,
                    recipients, editorials, press, names, report.getTurnNumber(), published);
        });
    }

    /** Main Flow steps 2–3, BR-02: {@code playerNumber} null means all empires. */
    @Transactional
    public MediaResult writeEditorial(int gameNumber, String username, Integer playerNumber, String body) {
        Optional<GameTurn> turn = changeableTurn(gameNumber, username);
        if (turn.isEmpty()) {
            return new MediaResult.NotFound();
        }
        String text = body == null ? "" : body.strip();
        if (text.isEmpty()) {
            return new MediaResult.Rejected(Texts.t(EMPTY_EDITORIAL));
        }
        if (text.length() > MAX_EDITORIAL) {
            return new MediaResult.Rejected(Texts.t(EDITORIAL_TOO_LONG, MAX_EDITORIAL));
        }
        Game game = turn.get().getGame();
        Empire recipient = null;
        if (playerNumber != null) {
            Optional<Empire> empire = empires.findByGameAndPlayerNumber(game, playerNumber)
                    .filter(e -> e.getStatus() == EmpireStatus.ACTIVE);
            if (empire.isEmpty()) {
                return new MediaResult.Rejected(Texts.t(NO_RECIPIENT));
            }
            recipient = empire.get();
        }
        NewsItem item = new NewsItem();
        item.setGame(game);
        item.setTurn(turn.get());
        item.setSource(NewsSource.GAME_MASTER);
        item.setCategory(NewsCategory.EDITORIAL);
        item.setRecipientEmpire(recipient);
        item.setReviewStatus(ReviewStatus.PENDING);
        item.setBody(text);
        news.save(item);
        return new MediaResult.Done(Texts.t(EDITORIAL_SAVED, turn.get().getTurnNumber()));
    }

    /** The GM's own editorials can be taken back until the evaluation; system news can't (BR-01). */
    @Transactional
    public MediaResult removeEditorial(int gameNumber, String username, long id) {
        Optional<NewsItem> item = queued(gameNumber, username, id, NewsSource.GAME_MASTER);
        item.ifPresent(news::delete);
        return item.<MediaResult>map(i -> new MediaResult.Done(Texts.t(EDITORIAL_REMOVED))).orElseGet(MediaResult.NotFound::new);
    }

    /** AF-1: rejected with a reason; the author learns it by email and on the order sheet. */
    @Transactional
    public MediaResult rejectPress(int gameNumber, String username, long id, String reason) {
        Optional<NewsItem> item = queued(gameNumber, username, id, NewsSource.PLAYER);
        if (item.isEmpty()) {
            return new MediaResult.NotFound();
        }
        String why = reason == null ? "" : reason.strip();
        if (why.isEmpty()) {
            return new MediaResult.Rejected(Texts.t(NO_REASON));
        }
        if (why.length() > MAX_REASON) {
            return new MediaResult.Rejected(Texts.t(REASON_TOO_LONG, MAX_REASON));
        }
        NewsItem press = item.get();
        press.setReviewStatus(ReviewStatus.REJECTED);
        press.setRejectionReason(why);
        news.save(press);
        Empire author = press.getAuthorEmpire();
        AppUser to = author.getUser();
        Locale language = to == null ? Languages.ENGLISH : Optional.ofNullable(Languages.of(to.getLanguage())).orElse(Languages.ENGLISH);
        mail(to, Texts.t(language, "media.mail.rejected.subject", gameNumber),
                Texts.t(language, "media.mail.rejected.body", gameNumber, press.getTurn().getTurnNumber(), why,
                        baseUrl + "/games/" + gameNumber + "/orders"));
        return new MediaResult.Done(Texts.t(PRESS_REJECTED));
    }

    @Transactional
    public MediaResult restorePress(int gameNumber, String username, long id) {
        Optional<NewsItem> item = queued(gameNumber, username, id, NewsSource.PLAYER)
                .filter(n -> n.getReviewStatus() == ReviewStatus.REJECTED);
        item.ifPresent(n -> {
            n.setReviewStatus(ReviewStatus.PENDING);
            n.setRejectionReason(null);
            news.save(n);
        });
        return item.<MediaResult>map(n -> new MediaResult.Done(Texts.t(PRESS_RESTORED))).orElseGet(MediaResult.NotFound::new);
    }

    /** AF-2: no reason needed; the evaluation keeps the previous name. */
    @Transactional
    public MediaResult rejectName(int gameNumber, String username, long renameId, boolean rejected) {
        Optional<RenameOrder> rename = changeableTurn(gameNumber, username).stream()
                .flatMap(turn -> sheets.findByTurn(turn).stream())
                .flatMap(sheet -> sheet.getRenameOrders().stream())
                .filter(r -> r.getId() == renameId).findFirst();
        rename.ifPresent(r -> r.setRejected(rejected));
        return rename.<MediaResult>map(r -> new MediaResult.Done(Texts.t(rejected ? NAME_REJECTED : NAME_RESTORED)))
                .orElseGet(MediaResult.NotFound::new);
    }

    private Optional<NewsItem> queued(int gameNumber, String username, long id, NewsSource source) {
        return changeableTurn(gameNumber, username).flatMap(turn -> news.findById(id)
                .filter(n -> n.getSource() == source && Objects.equals(n.getTurn().getId(), turn.getId())));
    }

    /** The current turn while it is open or being evaluated. */
    private Optional<GameTurn> openTurn(int gameNumber) {
        return games.findByGameNumber(gameNumber).filter(g -> g.getStatus() == GameStatus.ACTIVE)
                .flatMap(turns::findTopByGameOrderByTurnNumberDesc)
                .filter(t -> t.getStatus() != TurnStatus.EVALUATED);
    }

    /** Changes: the game master, and the turn is not being evaluated. */
    private Optional<GameTurn> changeableTurn(int gameNumber, String username) {
        return setup.role(gameNumber, username, false).filter(GameRole::canChange)
                .flatMap(r -> openTurn(gameNumber)).filter(t -> t.getStatus() == TurnStatus.OPEN);
    }

    private MediaDesk.Name name(OrderSheet sheet, RenameOrder rename, Map<Integer, String> rulers,
                                Map<Integer, String> planetNames, GameTurn report) {
        Empire empire = sheet.getEmpire();
        Optional<EmpireTurnState> state = empireStates.findByEmpireAndTurn(empire, report);
        String what;
        String old;
        if (rename.getTarget() == RenameTarget.RULER) {
            what = Texts.t("media.name.ruler");
            old = state.map(EmpireTurnState::getRulerName).orElse("");
        } else if (rename.getTarget() == RenameTarget.EMPIRE) {
            what = Texts.t("media.name.empire");
            old = state.map(EmpireTurnState::getEmpireName).orElse("");
        } else {
            what = Texts.t("media.name.planet", rename.getPlanetNumber());
            old = planetNames.getOrDefault(rename.getPlanetNumber(), "");
        }
        return new MediaDesk.Name(rename.getId(), empire.getPlayerNumber(), ruler(rulers, empire), what, old,
                rename.getNewName(), rename.isRejected());
    }

    /** The rulers' names at the end of the last evaluated turn, by player number. */
    private Map<Integer, String> rulers(GameTurn report) {
        Map<Integer, String> rulers = new HashMap<>();
        empireStates.findByTurn(report).forEach(s -> rulers.put(s.getEmpire().getPlayerNumber(), s.getRulerName()));
        return rulers;
    }

    private String to(NewsItem item, Map<Integer, String> rulers) {
        return item.getRecipientEmpire() == null ? Texts.t(ALL_EMPIRES)
                : new MediaDesk.Recipient(item.getRecipientEmpire().getPlayerNumber(), ruler(rulers, item.getRecipientEmpire())).label();
    }

    private static String source(NewsItem item, Map<Integer, String> rulers) {
        return switch (item.getSource()) {
            case SYSTEM -> "Galactic Media"; // UC-036 BR-02
            case GAME_MASTER -> Texts.t("media.source.gameMaster");
            case PLAYER -> item.getSignature() == null
                    ? Texts.t("media.source.press", ruler(rulers, item.getAuthorEmpire()))
                    : Texts.t("media.source.pressSigned", ruler(rulers, item.getAuthorEmpire()), item.getSignature());
        };
    }

    static String category(NewsCategory category) {
        return Texts.t(switch (category) {
            case REVOLT -> "media.category.revolt";
            case REVOLUTION -> "media.category.revolution";
            case OWNERSHIP_CHANGE -> "media.category.ownershipChange";
            case SHORTAGE -> "media.category.shortage";
            case NMR -> "media.category.nmr";
            case PLAYER_CHANGE -> "media.category.playerChange";
            case ELIMINATION -> "media.category.elimination";
            case VOTE -> "media.category.vote";
            case EDITORIAL -> "media.category.editorial";
            case SCHEDULE -> "media.category.schedule";
            case GAME_END -> "media.category.gameEnd";
            case PRESS -> "media.category.press";
        });
    }

    private static String ruler(Map<Integer, String> rulers, Empire empire) {
        String ruler = rulers.get(empire.getPlayerNumber());
        return ruler != null ? ruler : Texts.t("media.ruler", empire.getPlayerNumber());
    }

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
