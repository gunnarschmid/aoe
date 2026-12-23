package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.FlightOrder;
import com.nassoman.aoe.model.orders.OrderSheet;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Cargo section (UC-015): everything is a warning, as the evaluation loads what it can
 * (AF-1, Main Flow step 4). Cargo is loaded before flights leave, so it may cut flights.
 */
@Component
class CargoCheck implements OrderCheck {

    static final String FLIGHTS_CUT = "At %s cargo takes %d TR first, so your flights from there get only %d of the %d TR ordered.";

    private final CargoPlanner cargo;

    CargoCheck(CargoPlanner cargo) {
        this.cargo = cargo;
    }

    @Override
    public List<OrderIssue> check(Empire empire, GameTurn turn, Optional<OrderSheet> sheet) {
        CargoPlan plan = cargo.of(empire, turn, sheet);
        List<OrderIssue> issues = new ArrayList<>();
        for (CargoItem item : plan.orders()) {
            item.warnings().forEach(w -> issues.add(OrderIssue.warning(OrderSection.CARGO, item.notation() + ": " + w)));
        }
        for (CargoOrigin origin : plan.origins()) {
            int used = plan.transportersUsed(origin.planet());
            int flying = sheet.stream().flatMap(s -> s.getFlightOrders().stream())
                    .filter(f -> f.getOriginPlanet() == origin.planet()).mapToInt(FlightOrder::getTransporters).sum();
            int left = origin.transporters() - used;
            if (used > 0 && flying > left) {
                issues.add(OrderIssue.warning(OrderSection.CARGO, FLIGHTS_CUT.formatted(origin.label(), used, left, flying)));
            }
        }
        return issues;
    }
}
