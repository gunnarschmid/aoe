package com.nassoman.aoe.waitinglist;

import com.nassoman.aoe.i18n.Texts;

import java.io.Serializable;

/**
 * A player's optional wishes for a new game (UC-010 Main Flow step 4a, BR-08): advice for the
 * game master, who decides the game's settings (UC-011).
 *
 * @param turnIntervalDays preferred days between turns, 1–28; null = no preference
 * @param earlyEvaluation  opinion on early evaluation (UC-020 AF-2); null = no preference
 */
public record GameWishes(Integer turnIntervalDays, Boolean earlyEvaluation) implements Serializable {

    public static final GameWishes NONE = new GameWishes(null, null);

    public static final int MIN_DAYS = 1;
    public static final int MAX_DAYS = 28;

    public GameWishes {
        if (turnIntervalDays != null && (turnIntervalDays < MIN_DAYS || turnIntervalDays > MAX_DAYS)) {
            throw new IllegalArgumentException("Days between turns must be 1–28: " + turnIntervalDays);
        }
    }

    public boolean isEmpty() {
        return turnIntervalDays == null && earlyEvaluation == null;
    }

    /** "7 days between turns · early evaluation: yes"; empty without wishes. */
    public String describe() {
        StringBuilder text = new StringBuilder();
        if (turnIntervalDays != null) {
            text.append(Texts.t("waitinglist.wishes.days", turnIntervalDays));
        }
        if (earlyEvaluation != null) {
            text.append(text.isEmpty() ? "" : " · ")
                    .append(Texts.t(earlyEvaluation ? "waitinglist.wishes.earlyYes" : "waitinglist.wishes.earlyNo"));
        }
        return text.toString();
    }
}
