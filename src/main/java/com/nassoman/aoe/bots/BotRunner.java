package com.nassoman.aoe.bots;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * UC-034 BR-10: bots play on one background thread, one after another, so they never delay a
 * person's request. A turn opening, a seat given to a bot and a changed bot type all start them
 * once the change is committed.
 */
@Component
public class BotRunner implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(BotRunner.class);

    private final BotPlayer player;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("bots").daemon().factory());

    BotRunner(BotPlayer player) {
        this.player = player;
    }

    /** Main Flow step 5: the game's bots play the open turn once the caller's change is committed. */
    public void playAfterCommit(int gameNumber) {
        Runnable start = () -> executor.execute(() -> {
            try {
                player.playOpenTurn(gameNumber);
            } catch (RuntimeException e) {
                log.error("The bots of game {} could not play", gameNumber, e);
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    start.run();
                }
            });
        } else {
            start.run();
        }
    }

    /** After a restart, bots that had not given their orders yet catch up. */
    @EventListener(ApplicationReadyEvent.class)
    void catchUp() {
        player.gamesWithBots().forEach(this::playAfterCommit);
    }

    /** Waits until every bot asked to play so far has played; for tests. */
    public void awaitIdle() {
        try {
            executor.submit(() -> { }).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void destroy() {
        executor.shutdownNow();
    }
}
