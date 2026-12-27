package com.nassoman.aoe.bots;

import java.util.Optional;

/**
 * The bot seat acting in the current thread (UC-034 BR-03). While a bot plays, the order sheet
 * and the turn report resolve its empire instead of a logged-in user, through exactly the same
 * code and checks as for a player. Requests of people never bind it.
 */
public final class BotSeat {

    private static final ScopedValue<Long> EMPIRE = ScopedValue.newInstance();

    private BotSeat() {
    }

    /** The id of the bot's empire while a bot plays; empty for everyone else. */
    public static Optional<Long> acting() {
        return EMPIRE.isBound() ? Optional.of(EMPIRE.get()) : Optional.empty();
    }

    static void actAs(long empireId, Runnable play) {
        ScopedValue.where(EMPIRE, empireId).run(play);
    }
}
