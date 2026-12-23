package com.nassoman.aoe.waitinglist;

import com.nassoman.aoe.model.waitinglist.WaitingListType;

import java.io.Serializable;
import java.util.List;

/**
 * The user's own WAITING entry on one list (UC-010 Main Flow step 7).
 *
 * @param position   1-based place in the list (BR-05)
 * @param preferences planet numbers, most wanted first; empty for stand-by (BR-02)
 * @param wishes      game wishes; none for stand-by (BR-08)
 */
public record OwnEntry(WaitingListType listType, int position, List<Integer> preferences, GameWishes wishes)
        implements Serializable {
}
