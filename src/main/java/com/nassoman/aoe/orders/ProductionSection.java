package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.function.SerializableBiConsumer;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The Production section of the order sheet (UC-013): one card per owned planet with its
 * stock, an input per item, what is left after production, and the warnings (AF-1, step 4).
 * Every change is saved at once through the given callback.
 */
class ProductionSection extends Div {

    static final String COSTS = Arrays.stream(ProductionItem.values())
            .map(i -> i.label() + " " + i.cost()).collect(Collectors.joining(" · "));

    private final Map<Integer, Card> cards = new HashMap<>();

    ProductionSection(List<ProductionPlanet> planets, boolean editable, SerializableBiConsumer<Integer, Production> save) {
        addClassName("turn-report-section");
        addClassName("production-section");
        if (editable) {
            add(muted(Texts.t(OrderSheetView.AUTOSAVE) + " " + Texts.t("orders.production.cutOrder")));
        }
        Paragraph costs = muted(Texts.t("orders.production.costs", COSTS));
        costs.addClassName("production-costs");
        add(costs);
        if (planets.isEmpty()) {
            add(muted(Texts.t("orders.production.noPlanets")));
        }
        for (ProductionPlanet planet : planets) {
            Card card = new Card(planet, editable, save);
            cards.put(planet.number(), card);
            add(card);
        }
    }

    /** Main Flow step 3: the counters and warnings after a change. */
    void update(List<ProductionPlanet> planets) {
        planets.forEach(p -> {
            Card card = cards.get(p.number());
            if (card != null) {
                card.update(p.plan());
            }
        });
    }

    private static Paragraph muted(String text) {
        Paragraph paragraph = new Paragraph(text);
        paragraph.addClassName("order-muted");
        return paragraph;
    }

    private static final class Card extends Div {

        private final Map<ProductionItem, IntegerField> fields = new EnumMap<>(ProductionItem.class);
        private final Span left = new Span();
        private final Div warnings = new Div();

        Card(ProductionPlanet planet, boolean editable, SerializableBiConsumer<Integer, Production> save) {
            addClassName("production-planet");
            Span title = new Span(planet.label());
            title.addClassName("production-planet-title");
            PlanetStock s = planet.stock();
            Span stock = new Span("A " + s.workforce() + " · FUEL " + s.fuel() + " · ORE " + s.ore() + " · RARE " + s.rare()
                    + " · FY " + s.fighterYards() + " · TY " + s.transporterYards() + " · PDU " + s.pdu() + " · HD " + s.homeDefense());
            stock.addClassName("production-planet-stock");
            Div head = new Div(title, stock);
            head.addClassName("production-planet-head");

            Div inputs = new Div();
            inputs.addClassName("production-fields");
            for (ProductionItem item : ProductionItem.values()) {
                IntegerField field = new IntegerField(item.label());
                field.setMin(0);
                field.setManualValidation(true); // AF-1 marks over-budget values itself
                field.setHelperText(item.workforce() + " A");
                field.setTooltipText(Texts.t("orders.production.tooltip", item.description(), item.cost()));
                field.setValue(planet.ordered().get(item) == 0 ? null : planet.ordered().get(item));
                field.setPlaceholder("0");
                field.setReadOnly(!editable);
                field.addValueChangeListener(e -> {
                    if (!e.isFromClient()) {
                        return;
                    }
                    if (e.getValue() != null && e.getValue() < 0) {
                        field.setErrorMessage(Texts.t("orders.production.notNegative"));
                        field.setInvalid(true);
                        return;
                    }
                    save.accept(planet.number(), amounts());
                });
                fields.put(item, field);
                inputs.add(field);
            }
            left.addClassName("production-left");
            warnings.addClassName("production-warnings");
            add(head, inputs, left, warnings);
            update(planet.plan());
        }

        private Production amounts() {
            EnumMap<ProductionItem, Integer> amounts = new EnumMap<>(ProductionItem.class);
            fields.forEach((item, field) -> amounts.put(item, field.getValue() == null ? 0 : field.getValue()));
            return Production.of(amounts);
        }

        void update(ProductionPlan plan) {
            left.setText(Texts.t("orders.production.left", plan.workforceLeft(), plan.fuelLeft(), plan.oreLeft(),
                    plan.rareLeft(), plan.fighterYardsLeft(), plan.transporterYardsLeft()));
            fields.forEach((item, field) -> {
                boolean cut = plan.built().get(item) < plan.ordered().get(item);
                field.setErrorMessage(cut ? Texts.t("orders.production.onlyBuilt", plan.built().get(item)) : null);
                field.setInvalid(cut);
            });
            warnings.removeAll();
            if (plan.overBudget()) {
                warnings.add(warning(Texts.t("orders.production.overBudget", plan.describeCut())));
            }
            if (plan.belowHomeDefense()) {
                warnings.add(warning(Texts.t("orders.production.belowHd", plan.pduAfter(), plan.homeDefense())));
            }
        }

        private static Span warning(String text) {
            Span span = new Span(text);
            span.addClassName("order-issue-warning");
            return span;
        }
    }
}
