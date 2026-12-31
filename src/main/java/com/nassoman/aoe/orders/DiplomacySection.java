package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.radiobutton.RadioGroupVariant;
import com.vaadin.flow.function.SerializableBiConsumer;

import java.util.List;

/**
 * The Diplomacy section of the order sheet (UC-016): one row per other empire with the
 * effective PV and the PV the empire declares, which can move one step per turn. Every
 * change is saved at once through the callback.
 */
class DiplomacySection extends Div {

    static final String HINT = "orders.diplomacy.hint";
    static final String NO_EMPIRES = "orders.diplomacy.noEmpires";

    private final boolean editable;
    private final SerializableBiConsumer<Integer, Integer> save;
    private final Div rows = new Div();

    DiplomacySection(List<DiplomacyRow> diplomacy, boolean editable, SerializableBiConsumer<Integer, Integer> save) {
        this.editable = editable;
        this.save = save;
        addClassName("turn-report-section");
        addClassName("diplomacy-section");
        Paragraph hint = new Paragraph((editable ? Texts.t(OrderSheetView.AUTOSAVE) + " " : "") + Texts.t(HINT));
        hint.addClassName("order-muted");
        rows.addClassName("diplomacy-rows");
        add(hint, rows);
        update(diplomacy);
    }

    void update(List<DiplomacyRow> diplomacy) {
        rows.removeAll();
        if (diplomacy.isEmpty()) {
            rows.add(new Paragraph(Texts.t(NO_EMPIRES)));
        } else {
            Div head = new Div(new Span(Texts.t("orders.diplomacy.empire")), new Span(Texts.t("orders.diplomacy.pvNow")),
                    new Span(Texts.t("orders.diplomacy.youDeclare")));
            head.addClassName("diplomacy-row");
            head.addClassName("diplomacy-head");
            rows.add(head);
        }
        for (DiplomacyRow row : diplomacy) {
            Span name = new Span(row.label());
            name.addClassName("diplomacy-ruler");
            Span effective = new Span(row.effective() + " " + DiplomacyRow.name(row.effective()));
            effective.addClassName("pv-badge");
            effective.addClassName("pv-" + row.effective());
            effective.getElement().setAttribute("title", Texts.t("orders.diplomacy.effectiveNow"));

            RadioButtonGroup<Integer> declared = new RadioButtonGroup<>();
            declared.addClassName("diplomacy-declared");
            declared.addThemeVariants(RadioGroupVariant.AURA_HORIZONTAL);
            declared.setAriaLabel(Texts.t("orders.diplomacy.declareTo", row.label()));
            declared.setItems(0, 1, 2);
            declared.setItemLabelGenerator(pv -> pv + " " + DiplomacyRow.name(pv));
            declared.setItemEnabledProvider(row::allowed); // AF-1: only ±1
            declared.setValue(row.declaring());
            declared.setReadOnly(!editable);
            declared.addValueChangeListener(e -> {
                if (e.isFromClient() && e.getValue() != null) {
                    save.accept(row.playerNumber(), e.getValue());
                }
            });

            Div line = new Div(name, effective, declared);
            line.addClassName("diplomacy-row");
            if (row.ordered() != null) {
                line.addClassName("diplomacy-changed");
                Span effect = new Span(row.effect()); // Main Flow step 3
                effect.addClassName("diplomacy-effect");
                line.add(effect);
            }
            rows.add(line);
        }
    }
}
