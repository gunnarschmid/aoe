package com.nassoman.aoe.neutral;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(2)
class DefensiveStrategy implements NeutralStrategy {

    @Override
    public String key() {
        return "DEFENSIVE";
    }

    @Override
    public String label() {
        return "Defensive";
    }

    @Override
    public String description() {
        return "Neutral planets build up their defence and never attack.";
    }
}
