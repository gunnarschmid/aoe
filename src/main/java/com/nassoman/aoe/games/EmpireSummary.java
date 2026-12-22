package com.nassoman.aoe.games;

import java.io.Serializable;

/**
 * One seat of a running game as the game master sees it (UC-011 BR-06).
 */
public record EmpireSummary(int playerNumber, String homePlanet, String username, String rulerName)
        implements Serializable {
}
