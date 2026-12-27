package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.waitinglist.WaitingListEntry;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.user.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Empires (seats) of games.
 */
public interface EmpireRepository extends JpaRepository<Empire, Long> {

    List<Empire> findByGameOrderByPlayerNumber(Game game);

    Optional<Empire> findByGameAndPlayerNumber(Game game, int playerNumber);

    Optional<Empire> findByGameAndUser(Game game, AppUser user);

    List<Empire> findByUser(AppUser user);

    List<Empire> findByGameAndStatus(Game game, EmpireStatus status);

    /** UC-024: the seat offered to a stand-by entry, if any. */
    Optional<Empire> findByOfferedEntry(WaitingListEntry entry);

    /** UC-032 BR-07. */
    boolean existsByUser(AppUser user);

    /** Seat offers made before the given time (UC-024, offers expire). */
    List<Empire> findByOfferedAtBefore(Instant offeredBefore);

    /** UC-034: does any seat of the game have a bot? */
    boolean existsByGameAndBotTypeIsNotNull(Game game);
}
