package com.nassoman.aoe.accounts;

import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.GameStatus;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * One account with its parts (UC-032 Main Flow step 5).
 *
 * @param blockingGame a game it runs that has not ended (AF-6), or null
 * @param tookPart     whether deleting anonymizes it rather than deleting it completely (BR-07)
 */
public record AccountDetails(long id, String username, String email, AccountStatus status, Instant createdAt,
                             Instant emailConfirmedAt, List<Seat> seats, List<RunGame> runs,
                             List<WaitingEntry> waiting, List<Fame> fame, Integer blockingGame, boolean tookPart)
        implements Serializable {

    public record Seat(int gameNumber, String gameName, int playerNumber, EmpireStatus status) implements Serializable {
    }

    public record RunGame(int gameNumber, String gameName, GameStatus status) implements Serializable {
    }

    public record WaitingEntry(String list, String status, int position, Instant since) implements Serializable {
    }

    public record Fame(int gameNumber, String gameName, int finalRank) implements Serializable {
    }
}
