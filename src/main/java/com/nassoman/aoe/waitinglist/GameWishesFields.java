package com.nassoman.aoe.waitinglist;

import com.nassoman.aoe.i18n.Texts;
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

    /** Text keys (UC-036). */
    static final String EARLY_HINT = "waitinglist.wishes.earlyHint";
    static final String DAYS_ERROR = "waitinglist.wishes.daysError";

    enum Opinion {
        YES("waitinglist.wishes.yes"), NO("waitinglist.wishes.no"), NONE("waitinglist.wishes.noPreference");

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

    private final IntegerField days = new IntegerField(Texts.t("waitinglist.wishes.daysLabel"));
    private final RadioButtonGroup<Opinion> early = new RadioButtonGroup<>(Texts.t("waitinglist.wishes.early"));

    GameWishesFields(GameWishes current) {
        days.setMin(GameWishes.MIN_DAYS);
        days.setMax(GameWishes.MAX_DAYS);
        days.setPlaceholder(getTranslation("waitinglist.wishes.noPreference"));
        days.setHelperText(getTranslation("waitinglist.wishes.daysHelp"));
        days.setSuffixComponent(new Span(getTranslation("waitinglist.wishes.daysSuffix")));
        String daysError = getTranslation(DAYS_ERROR);
        days.setI18n(new IntegerField.IntegerFieldI18n().setBadInputErrorMessage(daysError)
                .setMinErrorMessage(daysError).setMaxErrorMessage(daysError));
        days.setValue(current.turnIntervalDays());

        early.setItems(Opinion.values());
        early.setItemLabelGenerator(o -> getTranslation(o.label));
        early.setValue(Opinion.of(current.earlyEvaluation()));
        early.setHelperText(getTranslation(EARLY_HINT));

        H3 heading = new H3(getTranslation("waitinglist.wishes.heading"));
        Span note = new Span(getTranslation("waitinglist.wishes.note"));
        note.addClassName("game-wishes-note");
        getContent().addClassName("game-wishes");
        getContent().add(heading, note, days, early);
    }

    /** The entered wishes, or empty while the number of days is invalid (the field shows why). */
    Optional<GameWishes> wishes() {
        Integer value = days.getValue();
        if (days.isInvalid() || (value != null && (value < GameWishes.MIN_DAYS || value > GameWishes.MAX_DAYS))) {
            days.setErrorMessage(getTranslation(DAYS_ERROR));
            days.setInvalid(true);
            return Optional.empty();
        }
        return Optional.of(new GameWishes(value, early.getValue() == null ? null : early.getValue().wish()));
    }
}
