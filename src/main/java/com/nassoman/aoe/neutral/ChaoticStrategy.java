package com.nassoman.aoe.neutral;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(4)
class ChaoticStrategy implements NeutralStrategy {

    @Override
    public String key() {
        return "CHAOTIC";
    }

    @Override
    public String label() {
        return "Chaotic";
    }

    @Override
    public String description() {
        return "Neutral planets act unpredictably.";
    }
}
