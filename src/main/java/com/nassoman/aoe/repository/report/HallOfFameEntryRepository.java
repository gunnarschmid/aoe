package com.nassoman.aoe.repository.report;

import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.report.HallOfFameEntry;
import com.nassoman.aoe.model.user.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Hall of Fame.
 */
public interface HallOfFameEntryRepository extends JpaRepository<HallOfFameEntry, Long> {

    List<HallOfFameEntry> findAllByOrderByFinalGnp();

    List<HallOfFameEntry> findByUserOrderByGameGameNumber(AppUser user);

    List<HallOfFameEntry> findByGameOrderByFinalRank(Game game);

    /** UC-032 BR-07. */
    boolean existsByUser(AppUser user);
}
