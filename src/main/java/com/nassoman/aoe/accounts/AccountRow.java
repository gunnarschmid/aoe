package com.nassoman.aoe.accounts;

import com.nassoman.aoe.i18n.Texts;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

/**
 * One account in the admin's list (UC-032 Main Flow step 1).
 *
 * @param plays the numbers of the games it holds a seat in
 * @param runs  the numbers of the games it runs as game master
 */
public record AccountRow(long id, String username, String email, AccountStatus status, Instant createdAt,
                         List<Integer> plays, List<Integer> runs) implements Serializable {

    /** E.g. "Plays 1, 3 · Runs 2", or "—". */
    public String parts() {
        String plays = this.plays.isEmpty() ? "" : Texts.t("accounts.plays", join(this.plays));
        String runs = this.runs.isEmpty() ? "" : Texts.t("accounts.runs", join(this.runs));
        if (plays.isEmpty() && runs.isEmpty()) {
            return "—";
        }
        return plays.isEmpty() ? runs : runs.isEmpty() ? plays : plays + " · " + runs;
    }

    /** Main Flow step 2: the search matches username or email, regardless of case. */
    public boolean matches(String search) {
        String s = search == null ? "" : search.strip().toLowerCase();
        return s.isEmpty() || username.toLowerCase().contains(s) || (email != null && email.toLowerCase().contains(s));
    }

    private static String join(List<Integer> numbers) {
        return numbers.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }
}
