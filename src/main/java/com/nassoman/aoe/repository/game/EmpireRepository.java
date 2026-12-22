package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.user.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
