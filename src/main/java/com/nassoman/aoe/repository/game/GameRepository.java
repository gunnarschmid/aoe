package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.user.AppUser;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Games.
 */
public interface GameRepository extends JpaRepository<Game, Long> {

    Optional<Game> findByGameNumber(int gameNumber);

    Optional<Game> findTopByOrderByGameNumberDesc();

    List<Game> findByStatus(GameStatus status);

    /** All games, newest first, with their game master loaded (UC-031). */
    @EntityGraph(attributePaths = "gameMaster")
    List<Game> findAllByOrderByGameNumberDesc();

    List<Game> findByGameMasterOrderByGameNumber(AppUser gameMaster);

    /** UC-032 BR-07. */
    boolean existsByGameMaster(AppUser gameMaster);
}
