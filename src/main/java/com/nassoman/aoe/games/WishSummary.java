package com.nassoman.aoe.games;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.waitinglist.GameWishes;

import java.io.Serializable;
import java.util.List;
import java.util.Objects;

/**
 * The game wishes of the chosen players (UC-011 Main Flow step 2, BR-12), and the
 * settings they suggest (step 3). Players without a wish count as "no preference" and are
 * left out of the range and median.
 */
public record WishSummary(List<Integer> days, int earlyYes, int earlyNo, int earlyNone) implements Serializable {

    public static WishSummary of(List<GameWishes> wishes) {
        List<Integer> days = wishes.stream().map(GameWishes::turnIntervalDays).filter(Objects::nonNull).sorted().toList();
        int yes = (int) wishes.stream().filter(w -> Boolean.TRUE.equals(w.earlyEvaluation())).count();
        int no = (int) wishes.stream().filter(w -> Boolean.FALSE.equals(w.earlyEvaluation())).count();
        return new WishSummary(days, yes, no, wishes.size() - yes - no);
    }

    /** The median wish, rounded down; null without wishes. */
    public Integer median() {
        if (days.isEmpty()) {
            return null;
        }
        int middle = days.size() / 2;
        return days.size() % 2 == 1 ? days.get(middle) : (days.get(middle - 1) + days.get(middle)) / 2;
    }

    /** Main Flow step 3: the median, or 7 days without wishes; early evaluation if more said yes than no. */
    public GameSettings proposal() {
        return new GameSettings(days.isEmpty() ? GameSettings.DEFAULT_DAYS : median(), earlyYes > earlyNo);
    }

    /** "Days between turns: 5–14, median 7 (6 wishes)" */
    public String describeDays() {
        if (days.isEmpty()) {
            return Texts.t("games.wishes.daysNone");
        }
        String count = Texts.t("games.wishes.count", days.size());
        int min = days.getFirst();
        int max = days.getLast();
        return min == max ? Texts.t("games.wishes.daysOne", min, count)
                : Texts.t("games.wishes.daysRange", min, max, median(), count);
    }

    /** "Early evaluation: 5 yes, 2 no, 1 no preference" */
    public String describeEarly() {
        return Texts.t("games.wishes.early", earlyYes, earlyNo, earlyNone);
    }
}
