package com.nassoman.aoe.bots;

/**
 * How a bot plays an empire (UC-034 BR-07). Each type is a Spring component identified by its
 * key; Empire.bot_type stores the key. New types are added by registering a component.
 */
public interface BotType {

    /** Stored key, at most 40 characters, e.g. BALANCED. */
    String key();

    /** Name shown to the game master. */
    String label();

    /** One sentence for the game master. */
    String description();

    /**
     * Main Flow steps 5–6: reads what the empire's player would see and gives its orders. The
     * caller submits the sheet afterwards.
     */
    void play(BotTurn turn);
}
