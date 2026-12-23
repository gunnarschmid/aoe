package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.OrderSheet;

import java.util.List;
import java.util.Optional;

/**
 * Checks one section of an order sheet (UC-006 Main Flow step 1 and 3). Every section use
 * case (UC-013 to UC-019) adds its own check as a Spring bean.
 */
public interface OrderCheck {

    /**
     * @param sheet the empire's sheet for the turn; empty while nothing was entered
     */
    List<OrderIssue> check(Empire empire, GameTurn turn, Optional<OrderSheet> sheet);
}
