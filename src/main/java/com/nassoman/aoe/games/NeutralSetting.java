package com.nassoman.aoe.games;

import java.io.Serializable;
import java.util.List;

/**
 * UC-026 Main Flow step 5: the game's neutral strategy as the game master sees it.
 *
 * @param canChange  the game's own GM, an ACTIVE game, and no evaluation running (AF-2, BR-06)
 * @param evaluating AF-2: the action waits until the evaluation has finished
 * @param draws      for RANDOM only: the strategy each neutral planet drew (never shown to players, BR-05)
 */
public record NeutralSetting(String key, String label, boolean canChange, boolean evaluating, List<Draw> draws)
        implements Serializable {

    public record Draw(int planetNumber, String planetName, String strategy) implements Serializable {
    }
}
