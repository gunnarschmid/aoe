package com.nassoman.aoe.neutral;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
class ClassicStrategy implements NeutralStrategy {

    @Override
    public String key() {
        return "CLASSIC";
    }

    @Override
    public String label() {
        return "Classic";
    }

    @Override
    public String description() {
        return "Neutral planets behave as in the rulebook. The default.";
    }
}
