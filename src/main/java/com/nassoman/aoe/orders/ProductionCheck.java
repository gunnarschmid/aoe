package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.OrderSheet;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Production section (UC-013): over-budget orders and PDU below HD are warnings only; the
 * evaluation cuts what does not fit (UC-006 BR-02, UC-013 BR-05).
 */
@Component
class ProductionCheck implements OrderCheck {

    static final String OVER_BUDGET = "orders.production.overBudgetIssue";
    static final String BELOW_HD = "orders.production.belowHdIssue";

    private final ProductionPlanets planets;

    ProductionCheck(ProductionPlanets planets) {
        this.planets = planets;
    }

    @Override
    public List<OrderIssue> check(Empire empire, GameTurn turn, Optional<OrderSheet> sheet) {
        List<OrderIssue> issues = new ArrayList<>();
        for (ProductionPlanet planet : planets.of(empire, turn, sheet)) {
            ProductionPlan plan = planet.plan();
            if (plan.overBudget()) {
                issues.add(OrderIssue.warning(OrderSection.PRODUCTION, Texts.t(OVER_BUDGET, planet.label(), plan.describeCut())));
            }
            if (plan.belowHomeDefense()) {
                issues.add(OrderIssue.warning(OrderSection.PRODUCTION,
                        Texts.t(BELOW_HD, planet.label(), plan.pduAfter(), plan.homeDefense())));
            }
        }
        return issues;
    }
}
