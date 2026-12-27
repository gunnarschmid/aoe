package com.nassoman.aoe.bots;

import com.nassoman.aoe.model.orders.PoliticalPointsAction;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** UC-034 BR-07 */
@Component
@Order(1)
class BalancedBot extends StandardBot {

    private static final Style STYLE = new Style(1.3, 0.3, 3, 0.5, 1, 0, 2, PoliticalPointsAction.RESEARCH_FM, 8, false);

    @Override
    public String key() {
        return "BALANCED";
    }

    @Override
    public String label() {
        return "Balanced";
    }

    @Override
    public String description() {
        return "Builds a strong economy, takes the neutral planets nearby, allies with distant empires and goes to war with one weak neighbour when nothing else is left to take.";
    }

    @Override
    Style style() {
        return STYLE;
    }
}
