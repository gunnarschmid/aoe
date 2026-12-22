package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PoliticalRelation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Declared political relations (PV) per turn.
 */
public interface PoliticalRelationRepository extends JpaRepository<PoliticalRelation, Long> {

    List<PoliticalRelation> findByTurn(GameTurn turn);

    List<PoliticalRelation> findByTurnAndFromEmpire(GameTurn turn, Empire fromEmpire);

    Optional<PoliticalRelation> findByTurnAndFromEmpireAndToEmpire(GameTurn turn, Empire fromEmpire, Empire toEmpire);
}
