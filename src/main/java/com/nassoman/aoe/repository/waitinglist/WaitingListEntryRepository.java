package com.nassoman.aoe.repository.waitinglist;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.waitinglist.WaitingListEntry;
import com.nassoman.aoe.model.waitinglist.WaitingListStatus;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Waiting-list entries for new games and stand-by (UC-010, UC-024).
 */
public interface WaitingListEntryRepository extends JpaRepository<WaitingListEntry, Long> {

    List<WaitingListEntry> findByListTypeAndStatusOrderByListPosition(WaitingListType listType, WaitingListStatus status);

    Optional<WaitingListEntry> findByUserAndListTypeAndStatus(AppUser user, WaitingListType listType, WaitingListStatus status);

    List<WaitingListEntry> findByUserAndStatus(AppUser user, WaitingListStatus status);

    /** The entry that joined the list last, of any status: the next one gets its number plus one (UC-010 BR-05). */
    Optional<WaitingListEntry> findTopByListTypeOrderByListPositionDesc(WaitingListType listType);

    /** UC-032: every entry of one account, in any status. */
    List<WaitingListEntry> findByUser(AppUser user);
}
