package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.galaxy.CargoGood;

import java.io.Serializable;

/** A cargo ship type C0–C9 with its load per ship (UC-015 BR-01). */
public record CargoKind(String code, CargoGood good, int perShip) implements Serializable {

    public String unit() {
        return CargoLoading.unit(good);
    }

    /** E.g. "C2 · 4 FP per ship". */
    public String label() {
        return Texts.t("orders.cargo.kind", code, perShip, unit());
    }
}
