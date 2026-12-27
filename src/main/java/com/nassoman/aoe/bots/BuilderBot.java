package com.nassoman.aoe.bots;

import com.nassoman.aoe.model.orders.PoliticalPointsAction;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** UC-034 BR-07 */
@Component
@Order(3)
class BuilderBot extends StandardBot {

    private static final Style STYLE = new Style(1.5, 0.4, 3, 0.35, 1, 2, 1, PoliticalPointsAction.RESEARCH_PR, 12, false);

    @Override
    public String key() {
        return "BUILDER";
    }

    @Override
    public String label() {
        return "Builder";
    }

    @Override
    public String description() {
        return "Puts its economy first and defends well, attacks only with a large margin and researches production.";
    }

    @Override
    Style style() {
        return STYLE;
    }
}
