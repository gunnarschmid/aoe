package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.OrderSheet;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** Special orders (UC-017 AF-1): spending more PP than available blocks submitting. */
@Component
class SpecialCheck implements OrderCheck {

    static final String OVERSPENT = "orders.special.overspent";

    private final SpecialPlanner special;

    SpecialCheck(SpecialPlanner special) {
        this.special = special;
    }

    @Override
    public List<OrderIssue> check(Empire empire, GameTurn turn, Optional<OrderSheet> sheet) {
        SpecialOrders orders = special.of(empire, turn, sheet);
        if (orders.spent() > Math.max(0, orders.politicalPoints())) {
            return List.of(OrderIssue.error(OrderSection.SPECIAL,
                    Texts.t(OVERSPENT, orders.spent(), Math.max(0, orders.politicalPoints()))));
        }
        return List.of();
    }
}
