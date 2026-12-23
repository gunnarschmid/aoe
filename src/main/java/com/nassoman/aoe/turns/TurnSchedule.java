package com.nassoman.aoe.turns;

import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * When the evaluation of an open turn starts (UC-020 BR-05): at the deadline, or, with
 * early evaluation on, one hour after the last submission or change once every ACTIVE
 * empire has submitted (AF-2, BR-06). The early start is derived from the order sheets
 * every time, so it follows every submission, change and withdrawal by itself.
 */
@Component
public class TurnSchedule {

    /** BR-06 */
    public static final Duration EARLY_DELAY = Duration.ofHours(1);

    private final EmpireRepository empires;
    private final OrderSheetRepository sheets;
    private final Clock clock;

    TurnSchedule(EmpireRepository empires, OrderSheetRepository sheets, Optional<Clock> clock) {
        this.empires = empires;
        this.sheets = sheets;
        this.clock = clock.orElseGet(Clock::systemUTC);
    }

    /** AF-2: the planned early start, if there is one and it comes before the deadline. */
    public Optional<Instant> earlyStart(Game game, GameTurn turn) {
        if (!game.isEarlyEvaluation()) {
            return Optional.empty();
        }
        Optional<Instant> early = lastSubmission(game, turn).map(last -> last.plus(EARLY_DELAY));
        return early.filter(e -> turn.getDeadline() == null || e.isBefore(turn.getDeadline()));
    }

    /** UC-020 AF-2 step 4: every ACTIVE empire has submitted, whether early evaluation is on or off. */
    public boolean allOrdersIn(Game game, GameTurn turn) {
        return lastSubmission(game, turn).isPresent();
    }

    /**
     * Orders can be changed (UC-006 BR-01, UC-020 BR-01): the turn is open, its last
     * evaluation has not failed (UC-021 AF-1), and its evaluation has not started yet.
     */
    public boolean ordersOpen(Game game, GameTurn turn) {
        if (turn.getStatus() != TurnStatus.OPEN || turn.getEvaluationFailedAt() != null) {
            return false;
        }
        Instant start = evaluationStart(game, turn);
        return start == null || Instant.now(clock).isBefore(start);
    }

    /** The latest submission or change, once every ACTIVE empire has submitted. */
    private Optional<Instant> lastSubmission(Game game, GameTurn turn) {
        List<Long> active = empires.findByGameAndStatus(game, EmpireStatus.ACTIVE).stream()
                .map(e -> e.getId()).toList();
        if (active.isEmpty()) {
            return Optional.empty();
        }
        Map<Long, OrderSheet> byEmpire = sheets.findByTurn(turn).stream()
                .collect(Collectors.toMap(s -> s.getEmpire().getId(), s -> s));
        boolean allIn = active.stream().allMatch(id -> byEmpire.containsKey(id)
                && byEmpire.get(id).getStatus() == OrderSheetStatus.SUBMITTED);
        if (!allIn) {
            return Optional.empty();
        }
        return active.stream().map(id -> byEmpire.get(id).getSubmittedAt()).max(Instant::compareTo);
    }

    /** BR-05: whichever comes first, the deadline or the early start. */
    public Instant evaluationStart(Game game, GameTurn turn) {
        return earlyStart(game, turn).orElse(turn.getDeadline());
    }
}
