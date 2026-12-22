package com.nassoman.aoe.repository.report;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.report.SpyReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Spy reports.
 */
public interface SpyReportRepository extends JpaRepository<SpyReport, Long> {

    List<SpyReport> findByTurnAndEmpire(GameTurn turn, Empire empire);
}
