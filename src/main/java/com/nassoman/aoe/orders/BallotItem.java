package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.vote.VoteType;

import java.io.Serializable;

/**
 * An open vote and the player's ballot in it (UC-019 Main Flow step 1).
 *
 * @param value the ballot; null while the player has not voted
 */
public record BallotItem(long voteId, VoteType type, String question, int min, int max, Integer value)
        implements Serializable {

    /** Rule questions are yes (1) or no (0). */
    public boolean yesNo() {
        return min == 0 && max == 1;
    }
}
