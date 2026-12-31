package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.orders.PoliticalPointsAction;

import java.io.Serializable;

/** A political points order (UC-017 Main Flow step 4). */
public record PointsItem(long id, PoliticalPointsAction action, Integer planet, String planetName, int points)
        implements Serializable {

    public String describe() {
        String where = planet == null ? "" : " " + planet + " " + planetName;
        return switch (action) {
            case SPY -> Texts.t("orders.points.spyOn", where);
            case RESEARCH_PR -> Texts.t("orders.points.prResearchOn", where);
            case RESEARCH_FM -> Texts.t("orders.points.fmResearch");
            case RESEARCH_TM -> Texts.t("orders.points.tmResearch");
        };
    }

    public static String label(PoliticalPointsAction action) {
        return switch (action) {
            case SPY -> Texts.t("orders.points.spyAction");
            case RESEARCH_PR -> Texts.t("orders.points.prResearchAction");
            case RESEARCH_FM -> Texts.t("orders.points.fmResearch");
            case RESEARCH_TM -> Texts.t("orders.points.tmResearch");
        };
    }
}
