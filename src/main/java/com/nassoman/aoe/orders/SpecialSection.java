package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.evaluation.Economy;
import com.nassoman.aoe.model.orders.PoliticalPointsAction;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.function.SerializableConsumer;

import java.io.Serializable;
import java.util.List;
import java.util.Objects;

/**
 * The Special orders section of the order sheet (UC-017): the home planet, new names, and
 * political points spent on spying and research, with a live count of the PP left. Every
 * change is saved at once through the callbacks.
 */
class SpecialSection extends Div {

    static final String HOME_HINT = "orders.special.homeHint";
    static final String NAMES_HINT = "orders.special.namesHint";
    static final String PP_HINT = "orders.special.ppHint";
    static final String NO_SPENDING = "orders.special.noSpending";

    /** Callbacks to the order sheet service. */
    interface Actions extends Serializable {
        void home(int planet);

        void name(RenameTarget target, Integer planet, String name);

        void spend(PoliticalPointsAction action, Integer planet, int points);

        void removeSpending(long id);
    }

    private final boolean editable;
    private final Actions actions;
    private SpecialOrders orders;

    private final ComboBox<PlanetChoice> home = new ComboBox<>();
    private final TextField ruler = new TextField(Texts.t("orders.special.ruler"));
    private final TextField empire = new TextField(Texts.t("orders.special.empire"));
    private final Div renames = new Div();
    private final ComboBox<PlanetChoice> renamePlanet = new ComboBox<>(Texts.t("orders.planet"));
    private final TextField renameName = new TextField(Texts.t("orders.special.newName"));
    private final Span renameHint = new Span();
    private final Span counter = new Span();
    private final Div spending = new Div();
    private final Select<PoliticalPointsAction> action = new Select<>();
    private final ComboBox<PlanetChoice> target = new ComboBox<>(Texts.t("orders.planet"));
    private final IntegerField points = new IntegerField("PP");
    private final Button spend = new Button(Texts.t("orders.special.spend"));
    private final Span spendPreview = new Span();

    SpecialSection(SpecialOrders orders, boolean editable, Actions actions) {
        this.editable = editable;
        this.actions = actions;
        addClassName("turn-report-section");
        addClassName("special-section");
        if (editable) {
            add(muted(Texts.t(OrderSheetView.AUTOSAVE)));
        }
        add(homeBlock(), namesBlock(), pointsBlock());
        update(orders);
    }

    private Div homeBlock() {
        home.setItemLabelGenerator(PlanetChoice::label);
        home.setAriaLabel(Texts.t("orders.special.homePlanet"));
        home.setHelperText(Texts.t(HOME_HINT));
        home.setReadOnly(!editable);
        home.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                actions.home(e.getValue().number());
            }
        });
        return block(Texts.t("orders.special.homePlanet"), home);
    }

    private Div namesBlock() {
        for (TextField field : new TextField[] {ruler, empire}) {
            field.setMaxLength(SpecialOrders.MAX_NAME);
            field.setReadOnly(!editable);
        }
        ruler.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                actions.name(RenameTarget.RULER, null, e.getValue());
            }
        });
        empire.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                actions.name(RenameTarget.EMPIRE, null, e.getValue());
            }
        });
        Div fields = new Div(ruler, empire);
        fields.addClassName("special-names");
        Paragraph hint = muted(Texts.t(NAMES_HINT, SpecialOrders.MAX_NAME));

        renames.addClassName("special-list");
        renamePlanet.setItemLabelGenerator(PlanetChoice::label);
        renamePlanet.setPlaceholder(Texts.t("orders.planet"));
        renamePlanet.addValueChangeListener(e -> renameHint.setText(
                e.getValue() == null || e.getValue().own() ? "" : Texts.t(PlanetRename.PREEMPTIVE))); // AF-3
        renameName.setMaxLength(SpecialOrders.MAX_NAME);
        Button rename = new Button(Texts.t("orders.special.rename"), e -> {
            if (renamePlanet.getValue() != null && !renameName.isEmpty()) {
                actions.name(RenameTarget.PLANET, renamePlanet.getValue().number(), renameName.getValue());
            }
        });
        rename.addThemeVariants(ButtonVariant.PRIMARY);
        rename.addClassName("special-rename");
        renameHint.addClassName("special-hint");
        Div form = new Div(renamePlanet, renameName, rename, renameHint);
        form.addClassName("special-form");
        form.addClassName("special-rename-form");
        form.setVisible(editable);
        return block(Texts.t("orders.special.names"), fields, hint, renames, form);
    }

    private Div pointsBlock() {
        counter.addClassName("special-counter");
        spending.addClassName("special-list");
        action.setLabel(Texts.t("orders.special.spendOn"));
        action.setItems(PoliticalPointsAction.values());
        action.setItemLabelGenerator(PointsItem::label);
        action.setValue(PoliticalPointsAction.SPY);
        target.setItemLabelGenerator(PlanetChoice::label);
        target.setPlaceholder(Texts.t("orders.planet"));
        points.setMin(1);
        points.setPlaceholder("0");
        action.addValueChangeListener(e -> showAction());
        target.addValueChangeListener(e -> showPreview());
        points.addValueChangeListener(e -> showPreview());
        spend.addThemeVariants(ButtonVariant.PRIMARY);
        spend.addClassName("special-spend");
        spend.addClickListener(e -> actions.spend(action.getValue(),
                target.getValue() == null ? null : target.getValue().number(), cost()));
        spendPreview.addClassName("special-hint");
        Div form = new Div(action, target, points, spend, spendPreview);
        form.addClassName("special-form");
        form.addClassName("special-points-form");
        form.setVisible(editable);
        Div block = block(Texts.t("orders.special.politicalPoints"), counter, spending, form);
        block.add(muted(Texts.t(PP_HINT)));
        return block;
    }

    /** The planet field is for spying (any planet) and PR research (own planets); spying always costs 7. */
    private void showAction() {
        PoliticalPointsAction chosen = action.getValue();
        boolean spy = chosen == PoliticalPointsAction.SPY;
        target.setVisible(spy || chosen == PoliticalPointsAction.RESEARCH_PR);
        PlanetChoice selected = target.getValue();
        List<PlanetChoice> choices = spy ? orders.planets() : orders.ownPlanets();
        target.setItems(choices);
        if (selected != null && choices.contains(selected)) {
            target.setValue(selected);
        }
        points.setVisible(!spy);
        showPreview();
    }

    private int cost() {
        return action.getValue() == PoliticalPointsAction.SPY ? Economy.SPY_COST
                : Objects.requireNonNullElse(points.getValue(), 0);
    }

    /** Main Flow step 5 and AF-1: no saving beyond the PP available. */
    private void showPreview() {
        int left = orders.left() - cost();
        boolean planetMissing = target.isVisible() && target.getValue() == null;
        spend.setEnabled(cost() > 0 && left >= 0 && !planetMissing);
        spendPreview.setText(cost() <= 0 ? "" : left < 0
                ? Texts.t("orders.special.notEnoughPp", Math.max(0, orders.left()))
                : Texts.t("orders.special.ppLeftAfter", left));
        spendPreview.getElement().getClassList().set("order-issue-error", left < 0);
    }

    void update(SpecialOrders orders) {
        this.orders = orders;
        home.setItems(orders.ownPlanets());
        int homeNumber = orders.orderedHome() == null ? orders.homePlanet() : orders.orderedHome();
        orders.planet(homeNumber).ifPresent(home::setValue);
        home.setHelperText(orders.orderedHome() == null ? Texts.t(HOME_HINT)
                : Texts.t("orders.special.nowHome", orders.homePlanetLabel()) + " " + Texts.t(HOME_HINT));

        show(ruler, orders.orderedRuler(), orders.ruler());
        show(empire, orders.orderedEmpire(), orders.empire());

        renames.removeAll();
        for (PlanetRename rename : orders.renames()) {
            Div text = new Div(new Span(rename.label()));
            text.addClassName("special-item-text");
            if (!rename.own()) {
                Span hint = new Span(Texts.t(PlanetRename.PREEMPTIVE)); // AF-3
                hint.addClassName("special-hint");
                hint.addClassName("special-preemptive");
                text.add(hint);
            }
            Div row = new Div(text);
            row.addClassName("special-item");
            if (editable) {
                Button drop = new Button(Texts.t("orders.remove"), e -> actions.name(RenameTarget.PLANET, rename.planet(), ""));
                drop.addThemeVariants(ButtonVariant.TERTIARY);
                drop.setAriaLabel(Texts.t("orders.special.removeRenameAria", rename.planet() + " " + rename.oldName()));
                row.add(drop);
            }
            renames.add(row);
        }
        renamePlanet.setItems(orders.planets());
        renamePlanet.clear();
        renameName.clear();

        counter.setText(Texts.t("orders.special.counter", orders.politicalPoints(), orders.spent(), orders.left()));
        spending.removeAll();
        if (orders.spending().isEmpty()) {
            spending.add(muted(Texts.t(NO_SPENDING)));
        }
        for (PointsItem item : orders.spending()) {
            Span cost = new Span(item.points() + " PP");
            cost.addClassName("order-ballot-value");
            Div row = new Div(new Span(item.describe()), cost);
            row.addClassName("special-item");
            if (editable) {
                Button drop = new Button(Texts.t("orders.remove"), e -> actions.removeSpending(item.id()));
                drop.addThemeVariants(ButtonVariant.TERTIARY);
                drop.setAriaLabel(Texts.t("orders.special.removeAria", item.describe()));
                row.add(drop);
            }
            spending.add(row);
        }
        points.clear();
        showAction();
    }

    /** The field shows the new name if one is ordered, with the current one as helper. */
    private static void show(TextField field, String ordered, String current) {
        field.setValue(ordered == null ? current : ordered);
        field.setHelperText(ordered == null ? null : Texts.t("orders.special.now", current));
    }

    private static Div block(String title, com.vaadin.flow.component.Component... content) {
        H4 heading = new H4(title);
        heading.addClassName("flight-heading");
        Div block = new Div(heading);
        block.add(content);
        block.addClassName("special-block");
        return block;
    }

    private static Paragraph muted(String text) {
        Paragraph paragraph = new Paragraph(text);
        paragraph.addClassName("order-muted");
        return paragraph;
    }
}
