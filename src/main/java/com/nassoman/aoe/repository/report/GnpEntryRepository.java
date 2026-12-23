package com.nassoman.aoe.repository.report;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.report.GnpEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * GNP table entries per turn.
 */
public interface GnpEntryRepository extends JpaRepository<GnpEntry, Long> {

    List<GnpEntry> findByTurnOrderByGnpPosition(GameTurn turn);

    Optional<GnpEntry> findByTurnAndEmpire(GameTurn turn, Empire empire);

    /** UC-023 AF-4: the last standing of an empire, also for one eliminated earlier. */
    Optional<GnpEntry> findTopByEmpireOrderByTurnTurnNumberDesc(Empire empire);
}
