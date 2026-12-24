package com.nassoman.aoe.repository.game;

import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.SeatDeparture;
import com.nassoman.aoe.model.user.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Players who left or lost a seat (UC-024).
 */
public interface SeatDepartureRepository extends JpaRepository<SeatDeparture, Long> {

    boolean existsByEmpireGameAndUser(Game game, AppUser user);

    /** UC-032 BR-07: whether the account ever held a seat it left. */
    boolean existsByUser(AppUser user);
}
