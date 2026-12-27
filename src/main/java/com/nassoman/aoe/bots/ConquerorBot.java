package com.nassoman.aoe.bots;

import com.nassoman.aoe.model.orders.PoliticalPointsAction;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** UC-034 BR-07 */
@Component
@Order(2)
class ConquerorBot extends StandardBot {

    private static final Style STYLE = new Style(1.2, 0.2, 2, 0.7, 2, 0, 3, PoliticalPointsAction.RESEARCH_FM, 6, true);

    @Override
    public String key() {
        return "CONQUEROR";
    }

    @Override
    public String label() {
        return "Conqueror";
    }

    @Override
    public String description() {
        return "Builds fleets early and attacks boldly, with a smaller margin and smaller garrisons, and may fight two neighbours at once.";
    }

    @Override
    Style style() {
        return STYLE;
    }
}
