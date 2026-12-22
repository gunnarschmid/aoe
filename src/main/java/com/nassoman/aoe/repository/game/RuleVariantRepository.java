package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.RuleVariant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Rule variants decided for a game.
 */
public interface RuleVariantRepository extends JpaRepository<RuleVariant, Long> {

    List<RuleVariant> findByGame(Game game);

    Optional<RuleVariant> findByGameAndVariantKey(Game game, String variantKey);
}
