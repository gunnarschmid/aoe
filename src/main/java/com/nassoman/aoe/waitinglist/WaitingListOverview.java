package com.nassoman.aoe.waitinglist;

import com.nassoman.aoe.model.waitinglist.WaitingListType;

import java.io.Serializable;
import java.util.Map;
import java.util.Optional;

/**
 * What the waiting list page shows a user (UC-010 Main Flow step 1): how many wait on
 * each list (BR-07) and the user's own entries.
 */
public record WaitingListOverview(Map<WaitingListType, Integer> waiting, Map<WaitingListType, OwnEntry> own)
        implements Serializable {

    public int waiting(WaitingListType type) {
        return waiting.getOrDefault(type, 0);
    }

    public Optional<OwnEntry> own(WaitingListType type) {
        return Optional.ofNullable(own.get(type));
    }
}
