package com.nassoman.aoe.dashboard;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.report.GnpEntry;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import com.nassoman.aoe.turns.TurnSchedule;
import com.nassoman.aoe.repository.report.GnpEntryRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The games a player holds an empire in (UC-005 Main Flow steps 1–3). Read-only.
 */
@Service
public class DashboardService {

    /**
     * Main Flow step 3: running games by deadline (soonest first), then ended games and
     * seats the player left (BR-02), newest first.
     */
    static final Comparator<DashboardGame> ORDER = Comparator
            .comparing((DashboardGame g) -> !g.playing())
            .thenComparing(DashboardGame::deadline, Comparator.nullsLast(Comparator.<Instant>naturalOrder()))
            .thenComparing(Comparator.comparingInt(DashboardGame::gameNumber).reversed());

    private final AppUserRepository users;
    private final EmpireRepository empires;
    private final GameTurnRepository turns;
    private final EmpireTurnStateRepository empireStates;
    private final OrderSheetRepository orderSheets;
    private final GnpEntryRepository gnp;
    private final TurnSchedule schedule;
    private final Clock clock;

    public DashboardService(AppUserRepository users, EmpireRepository empires, GameTurnRepository turns,
                            EmpireTurnStateRepository empireStates, OrderSheetRepository orderSheets,
                            GnpEntryRepository gnp, TurnSchedule schedule, Optional<Clock> clock) {
        this.clock = clock.orElseGet(Clock::systemUTC);
        this.schedule = schedule;
        this.users = users;
        this.empires = empires;
        this.turns = turns;
        this.empireStates = empireStates;
        this.orderSheets = orderSheets;
        this.gnp = gnp;
    }

    /** BR-01: only games in which the user holds an empire; games still in setup are not shown. */
    @Transactional(readOnly = true)
    public List<DashboardGame> gamesOf(String username) {
        Optional<AppUser> user = username == null ? Optional.empty()
                : users.findByUsernameKey(AppUser.usernameKey(username));
        return user.map(u -> empires.findByUser(u).stream()
                .filter(e -> e.getGame().getStatus() != GameStatus.SETUP)
                .map(this::row)
                .sorted(ORDER)
                .toList()).orElse(List.of());
    }

    private DashboardGame row(Empire empire) {
        Game game = empire.getGame();
        List<GameTurn> all = turns.findByGameOrderByTurnNumber(game);
        Optional<GameTurn> current = all.isEmpty() ? Optional.empty() : Optional.of(all.getLast());
        // BR-02: names and position as of the last evaluated turn the player took part in.
        Optional<EmpireTurnState> last = all.reversed().stream()
                .filter(t -> t.getStatus() == TurnStatus.EVALUATED)
                .map(t -> empireStates.findByEmpireAndTurn(empire, t))
                .flatMap(Optional::stream)
                .findFirst();
        Integer position = last.flatMap(s -> gnp.findByTurnAndEmpire(s.getTurn(), empire))
                .map(GnpEntry::getGnpPosition).orElse(null);
        // Orders can be given (UC-006 BR-01); after the deadline the turn waits for its evaluation.
        boolean open = game.getStatus() == GameStatus.ACTIVE && current.filter(t -> schedule.ordersOpen(game, t)).isPresent();
        return new DashboardGame(game.getGameNumber(), game.getName(),
                last.map(EmpireTurnState::getRulerName).orElseGet(() -> Texts.t("dashboard.rulerN", empire.getPlayerNumber())),
                empire.getPlayerNumber(), game.getStatus(), empire.getStatus(),
                // an ended game shows its last evaluated turn, not a turn the game master closed (UC-003)
                game.getStatus() == GameStatus.ENDED ? game.getCurrentTurnNumber()
                        : current.map(GameTurn::getTurnNumber).orElse(game.getCurrentTurnNumber()), open,
                open ? current.get().getDeadline() : null,
                open ? schedule.earlyStart(game, current.get()).orElse(null) : null,
                open ? orderSheets.findByEmpireAndTurn(empire, current.get()).map(OrderSheet::getStatus).orElse(null) : null,
                position);
    }
}
