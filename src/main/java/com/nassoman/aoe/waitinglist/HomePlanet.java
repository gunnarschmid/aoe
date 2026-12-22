package com.nassoman.aoe.waitinglist;

import java.io.Serializable;

/**
 * One of the eight home planets a player can wish for (UC-010 BR-01).
 */
public record HomePlanet(int number, String name) implements Serializable {

    /** "1 Earth" */
    public String label() {
        return number + " " + name;
    }
}
