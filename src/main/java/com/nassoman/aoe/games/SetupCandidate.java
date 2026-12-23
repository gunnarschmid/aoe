package com.nassoman.aoe.games;

import com.nassoman.aoe.waitinglist.GameWishes;

import java.io.Serializable;
import java.util.List;

/**
 * A player on the NEW_GAME waiting list who can get a seat (UC-011 Main Flow step 1).
 *
 * @param position    1-based place among the candidates, in join order
 * @param preferences home planet numbers, most wanted first
 */
public record SetupCandidate(long entryId, int position, String username, List<Integer> preferences,
                             GameWishes wishes)
        implements Serializable {
}
