package com.nassoman.aoe.waitinglist;

import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.IntegerField;

import java.util.Optional;

/**
 * The game wishes in the new-game dialog (UC-010 Main Flow step 4a, AF-4, BR-08): the
 * preferred days between turns and the opinion on early evaluation, both optional.
 */
class GameWishesFields extends Composite<Div> {

    static final String EARLY_HINT = "If all players have sent their orders, the turn is evaluated one hour "
            + "after the last change instead of waiting for the deadline.";
    static final String DAYS_ERROR = "Must be 1 to 28 days.";

    enum Opinion {
        YES("Yes"), NO("No"), NONE("No preference");

        private final String label;

        Opinion(String label) {
            this.label = label;
        }

        static Opinion of(Boolean wish) {
            return wish == null ? NONE : wish ? YES : NO;
        }

        Boolean wish() {
            return this == NONE ? null : this == YES;
        }
    }

    private final IntegerField days = new IntegerField("Time between turns");
    private final RadioButtonGroup<Opinion> early = new RadioButtonGroup<>("Early evaluation");

    GameWishesFields(GameWishes current) {
        days.setMin(GameWishes.MIN_DAYS);
        days.setMax(GameWishes.MAX_DAYS);
        days.setPlaceholder("No preference");
        days.setHelperText("1–28 days, or leave it empty");
        days.setSuffixComponent(new Span("days"));
        days.setI18n(new IntegerField.IntegerFieldI18n().setBadInputErrorMessage(DAYS_ERROR)
                .setMinErrorMessage(DAYS_ERROR).setMaxErrorMessage(DAYS_ERROR));
        days.setValue(current.turnIntervalDays());

        early.setItems(Opinion.values());
        early.setItemLabelGenerator(o -> o.label);
        early.setValue(Opinion.of(current.earlyEvaluation()));
        early.setHelperText(EARLY_HINT);

        H3 heading = new H3("Your wishes for the game");
        Span note = new Span("The game master decides; your wishes help them choose.");
        note.addClassName("game-wishes-note");
        getContent().addClassName("game-wishes");
        getContent().add(heading, note, days, early);
    }

    /** The entered wishes, or empty while the number of days is invalid (the field shows why). */
    Optional<GameWishes> wishes() {
        Integer value = days.getValue();
        if (days.isInvalid() || (value != null && (value < GameWishes.MIN_DAYS || value > GameWishes.MAX_DAYS))) {
            days.setErrorMessage(DAYS_ERROR);
            days.setInvalid(true);
            return Optional.empty();
        }
        return Optional.of(new GameWishes(value, early.getValue() == null ? null : early.getValue().wish()));
    }
}
