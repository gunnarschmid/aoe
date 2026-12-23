package com.nassoman.aoe.repository.report;

import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.report.CombatReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Combat reports. Participants are saved through their report (cascade).
 */
public interface CombatReportRepository extends JpaRepository<CombatReport, Long> {

    List<CombatReport> findByTurnOrderByPlanetNumber(GameTurn turn);

    Optional<CombatReport> findByTurnAndPlanetNumber(GameTurn turn, int planetNumber);

    /** UC-027 BR-06: the neutral side's combat memory. */
    List<CombatReport> findByGame(Game game);
}
