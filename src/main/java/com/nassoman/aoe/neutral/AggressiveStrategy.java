package com.nassoman.aoe.neutral;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(3)
class AggressiveStrategy implements NeutralStrategy {

    @Override
    public String key() {
        return "AGGRESSIVE";
    }

    @Override
    public String label() {
        return "Aggressive";
    }

    @Override
    public String description() {
        return "Neutral planets attack weak neighbours.";
    }
}
