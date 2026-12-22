package com.nassoman.aoe.repository.vote;

import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.vote.Vote;
import com.nassoman.aoe.model.vote.VoteStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Votes of a game. Ballots are saved through their order sheet (cascade).
 */
public interface VoteRepository extends JpaRepository<Vote, Long> {

    List<Vote> findByGameAndStatus(Game game, VoteStatus status);

    List<Vote> findByGameOrderByOpenedInTurn(Game game);
}
