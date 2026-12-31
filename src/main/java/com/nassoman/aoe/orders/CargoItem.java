package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
import java.io.Serializable;
import java.util.List;

/**
 * A cargo order with what loading it would do (UC-015 Main Flow steps 3–4, AF-1).
 *
 * @param id          null for an order only entered in the form
 * @param loaded      ships actually loaded: whole ships only, as far as goods and TR go
 * @param left        what is left of the good at the origin after this and earlier orders
 * @param arrivalTurn the turn whose evaluation brings the cargo to the destination
 */
public record CargoItem(Long id, CargoKind kind, int origin, String originName, int destination, String destinationName,
                        int ordered, int loaded, int left, int distance, int arrivalTurn, List<String> warnings)
        implements Serializable {

    /** The rulebook's notation, e.g. 37/C2/3/25. */
    public String notation() {
        return origin + "/" + kind.code() + "/" + ordered + "/" + destination;
    }

    public String route() {
        return origin + " " + originName + " → " + destination + " " + destinationName;
    }

    /** E.g. "3 × C2 = 12 FP", or "2 of 3 × C2 = 8 FP" when not all ships can be loaded (AF-1). */
    public String load() {
        return loaded == ordered
                ? ordered + " × " + kind.code() + " = " + loaded * kind.perShip() + " " + kind.unit()
                : Texts.t("orders.cargo.loadPartly", loaded, ordered, kind.code(), loaded * kind.perShip(), kind.unit());
    }

    public String stage() {
        return FlightDestination.stage(distance);
    }
}
