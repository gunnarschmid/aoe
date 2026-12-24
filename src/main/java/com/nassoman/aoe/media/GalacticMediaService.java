package com.nassoman.aoe.media;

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

    static final String EDITORIAL_SAVED = "Editorial saved. It is published with the report of turn %d.";
    static final String EDITORIAL_REMOVED = "Editorial removed.";
    static final String EMPTY_EDITORIAL = "Write the editorial first.";
    static final String EDITORIAL_TOO_LONG = "An editorial can have at most " + MAX_EDITORIAL + " characters.";
    static final String NO_RECIPIENT = "There is no active empire with that number.";
    static final String NO_REASON = "Give a short reason; the author sees it.";
    static final String REASON_TOO_LONG = "The reason can have at most " + MAX_REASON + " characters.";
    static final String PRESS_REJECTED = "Press rejected. The author is told why.";
    static final String PRESS_RESTORED = "Press accepted again. It is published with the report.";
    static final String NAME_REJECTED = "Name rejected. The previous name stays.";
    static final String NAME_RESTORED = "Name accepted again.";
    static final String ALL_EMPIRES = "All empires";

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
                    .map(n -> new MediaDesk.Published(category(n.getCategory()), source(n, rulers), to(n, rulers), n.getBody(),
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
            return new MediaResult.Rejected(EMPTY_EDITORIAL);
        }
        if (text.length() > MAX_EDITORIAL) {
            return new MediaResult.Rejected(EDITORIAL_TOO_LONG);
        }
        Game game = turn.get().getGame();
        Empire recipient = null;
        if (playerNumber != null) {
            Optional<Empire> empire = empires.findByGameAndPlayerNumber(game, playerNumber)
                    .filter(e -> e.getStatus() == EmpireStatus.ACTIVE);
            if (empire.isEmpty()) {
                return new MediaResult.Rejected(NO_RECIPIENT);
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
        return new MediaResult.Done(EDITORIAL_SAVED.formatted(turn.get().getTurnNumber()));
    }

    /** The GM's own editorials can be taken back until the evaluation; system news can't (BR-01). */
    @Transactional
    public MediaResult removeEditorial(int gameNumber, String username, long id) {
        Optional<NewsItem> item = queued(gameNumber, username, id, NewsSource.GAME_MASTER);
        item.ifPresent(news::delete);
        return item.<MediaResult>map(i -> new MediaResult.Done(EDITORIAL_REMOVED)).orElseGet(MediaResult.NotFound::new);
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
            return new MediaResult.Rejected(NO_REASON);
        }
        if (why.length() > MAX_REASON) {
            return new MediaResult.Rejected(REASON_TOO_LONG);
        }
        NewsItem press = item.get();
        press.setReviewStatus(ReviewStatus.REJECTED);
        press.setRejectionReason(why);
        news.save(press);
        Empire author = press.getAuthorEmpire();
        mail(author.getUser(), "Ashes of Empire: your press in game " + gameNumber + " was rejected",
                "The game master of game " + gameNumber + " rejected your press for turn " + press.getTurn().getTurnNumber()
                        + ":\n\n" + why + "\n\nIt is not published unless you change it before the deadline:\n"
                        + baseUrl + "/games/" + gameNumber + "/orders\n");
        return new MediaResult.Done(PRESS_REJECTED);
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
        return item.<MediaResult>map(n -> new MediaResult.Done(PRESS_RESTORED)).orElseGet(MediaResult.NotFound::new);
    }

    /** AF-2: no reason needed; the evaluation keeps the previous name. */
    @Transactional
    public MediaResult rejectName(int gameNumber, String username, long renameId, boolean rejected) {
        Optional<RenameOrder> rename = changeableTurn(gameNumber, username).stream()
                .flatMap(turn -> sheets.findByTurn(turn).stream())
                .flatMap(sheet -> sheet.getRenameOrders().stream())
                .filter(r -> r.getId() == renameId).findFirst();
        rename.ifPresent(r -> r.setRejected(rejected));
        return rename.<MediaResult>map(r -> new MediaResult.Done(rejected ? NAME_REJECTED : NAME_RESTORED))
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
            what = "Ruler";
            old = state.map(EmpireTurnState::getRulerName).orElse("");
        } else if (rename.getTarget() == RenameTarget.EMPIRE) {
            what = "Empire";
            old = state.map(EmpireTurnState::getEmpireName).orElse("");
        } else {
            what = "Planet " + rename.getPlanetNumber();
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
        return item.getRecipientEmpire() == null ? ALL_EMPIRES
                : new MediaDesk.Recipient(item.getRecipientEmpire().getPlayerNumber(), ruler(rulers, item.getRecipientEmpire())).label();
    }

    private static String source(NewsItem item, Map<Integer, String> rulers) {
        return switch (item.getSource()) {
            case SYSTEM -> "Galactic Media";
            case GAME_MASTER -> "Game master";
            case PLAYER -> "Press by " + ruler(rulers, item.getAuthorEmpire())
                    + (item.getSignature() == null ? "" : ", signed \"" + item.getSignature() + "\"");
        };
    }

    static String category(NewsCategory category) {
        return switch (category) {
            case REVOLT -> "Revolt";
            case REVOLUTION -> "Revolution";
            case OWNERSHIP_CHANGE -> "Ownership change";
            case SHORTAGE -> "Shortage";
            case NMR -> "No orders";
            case PLAYER_CHANGE -> "Player change";
            case ELIMINATION -> "Elimination";
            case VOTE -> "Vote";
            case EDITORIAL -> "Editorial";
            case SCHEDULE -> "Schedule";
            case GAME_END -> "Game end";
            case PRESS -> "Press";
        };
    }

    private static String ruler(Map<Integer, String> rulers, Empire empire) {
        return rulers.getOrDefault(empire.getPlayerNumber(), "Ruler " + empire.getPlayerNumber());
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
