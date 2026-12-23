package com.nassoman.aoe.orders;

import java.io.Serializable;

/**
 * What a player can ask the others to vote on next turn (UC-019 AF-1, AF-2).
 *
 * @param extension the "Request extension" action
 * @param abort     the "Propose ending the game" action; hidden while no empire is out (BR-04)
 */
public record VoteRequests(Request extension, Request abort) implements Serializable {

    public static final String EXTENSION_QUESTION = "By how many turns should the game be extended?";
    public static final String ABORT_QUESTION = "Should the game end now? The empire with the best GNP wins.";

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
