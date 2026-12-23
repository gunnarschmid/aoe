package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.orders.PoliticalPointsAction;

import java.io.Serializable;

/** A political points order (UC-017 Main Flow step 4). */
public record PointsItem(long id, PoliticalPointsAction action, Integer planet, String planetName, int points)
        implements Serializable {

    public String describe() {
        String where = planet == null ? "" : " " + planet + " " + planetName;
        return switch (action) {
            case SPY -> "Spy on" + where;
            case RESEARCH_PR -> "PR research on" + where;
            case RESEARCH_FM -> "FM% research";
            case RESEARCH_TM -> "TM% research";
        };
    }

    public static String label(PoliticalPointsAction action) {
        return switch (action) {
            case SPY -> "Spy on a planet (7 PP)";
            case RESEARCH_PR -> "PR research on an own planet";
            case RESEARCH_FM -> "FM% research";
            case RESEARCH_TM -> "TM% research";
        };
    }
}
