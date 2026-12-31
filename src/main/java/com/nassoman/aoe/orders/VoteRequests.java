package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Languages;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.vote.Vote;

import java.io.Serializable;

/**
 * What a player can ask the others to vote on next turn (UC-019 AF-1, AF-2).
 *
 * @param extension the "Request extension" action
 * @param abort     the "Propose ending the game" action; hidden while no empire is out (BR-04)
 */
public record VoteRequests(Request extension, Request abort) implements Serializable {

    /** Text keys of the questions; votes store them in English, readers see their language (UC-036). */
    public static final String EXTENSION_QUESTION = "orders.vote.extensionQuestion";
    public static final String ABORT_QUESTION = "orders.vote.abortQuestion";
    static final String GAME_LENGTH_QUESTION = "orders.vote.gameLengthQuestion";

    /** The English question to store with a new vote. */
    static String stored(String key) {
        return Texts.t(Languages.ENGLISH, key);
    }

    /**
     * The question of a vote in the language in effect: the system's own questions are
     * translated, the game master's rule questions are shown as written.
     */
    static String question(Vote vote) {
        return switch (vote.getVoteType()) {
            case GAME_LENGTH -> Texts.t(GAME_LENGTH_QUESTION);
            case EXTENSION -> Texts.t(EXTENSION_QUESTION);
            case ABORT -> Texts.t(ABORT_QUESTION);
            case RULE_QUESTION -> vote.getQuestion();
        };
    }

    public static final VoteRequests NONE = new VoteRequests(Request.hidden(), Request.hidden());

    /**
     * @param visible   whether the action is offered at all
     * @param possible  whether it can be used now
     * @param note      why not, or what happens next
     */
    public record Request(boolean visible, boolean possible, String note) implements Serializable {

        static Request hidden() {
            return new Request(false, false, "");
        }
    }
}
