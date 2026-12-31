package com.nassoman.aoe.media;

import com.nassoman.aoe.i18n.Texts;

import java.io.Serializable;
import java.util.List;

/**
 * The Galactic Media of the open turn as the game master sees it (UC-025 Main Flow step 1):
 * what will be published with its report, and what was published with the last one.
 *
 * @param canChange  false for the admin (read-only) and while the turn is being evaluated
 * @param reportTurn the last evaluated turn, whose items are in {@code published}
 */
public record MediaDesk(int gameNumber, String gameName, int turnNumber, boolean canChange, boolean evaluating,
                        List<Recipient> recipients, List<Editorial> editorials, List<Press> press, List<Name> names,
                        int reportTurn, List<Published> published) implements Serializable {

    /** BR-02: an editorial goes to all empires or to one. */
    public record Recipient(int playerNumber, String ruler) implements Serializable {
        public String label() {
            return Texts.t("media.recipient", playerNumber, ruler);
        }
    }

    public record Editorial(long id, String to, String body) implements Serializable {
    }

    /** Step 1: player press with the author the other players don't see (BR-03); an empty signature means none. */
    public record Press(long id, int playerNumber, String ruler, String username, String signature, String body,
                        boolean rejected, String reason) implements Serializable {
        public String author() {
            return username.isEmpty() ? Texts.t("media.recipient", playerNumber, ruler)
                    : Texts.t("media.author", playerNumber, ruler, username);
        }
    }

    /** Step 4: a new ruler, empire or planet name ordered for this turn. */
    public record Name(long id, int playerNumber, String ruler, String what, String oldName, String newName,
                       boolean rejected) implements Serializable {
    }

    /** BR-01: system items can't be removed, only commented on. */
    public record Published(String category, String source, String to, String body, boolean system) implements Serializable {
    }
}
