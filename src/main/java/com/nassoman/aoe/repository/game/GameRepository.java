package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.user.AppUser;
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

    List<Game> findByGameMasterOrderByGameNumber(AppUser gameMaster);
}
