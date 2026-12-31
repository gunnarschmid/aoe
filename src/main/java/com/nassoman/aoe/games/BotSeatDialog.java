package com.nassoman.aoe.games;

import com.nassoman.aoe.bots.BotType;
import com.nassoman.aoe.bots.BotTypes;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.select.Select;
import java.util.function.Consumer;

/**
 * The game master picks the bot type for a seat (UC-034 AF-1, AF-2, AF-4): name and description
 * of every registered type, then confirms.
 */
class BotSeatDialog extends Dialog {

    final Select<String> type = new Select<>();
    final Button confirm;
    final Button cancel = new Button(getTranslation("games.cancel"));

    BotSeatDialog(BotTypes types, String title, String text, String confirmLabel, String current, Consumer<String> onConfirm) {
        setHeaderTitle(title);
        addClassName("bot-seat-dialog");
        type.setLabel(getTranslation("games.bot.type"));
        type.setItems(types.all().stream().map(BotType::key).toList());
        type.setItemLabelGenerator(types::label);
        type.setValue(current != null && types.exists(current) ? current : types.all().getFirst().key());
        type.setHelperText(types.description(type.getValue()));
        type.addValueChangeListener(e -> type.setHelperText(types.description(e.getValue())));
        type.setWidthFull();
        type.addClassName("bot-seat-type");
        Div form = new Div(new Paragraph(text), type);
        form.addClassName("create-game-form");
        add(form);

        confirm = new Button(confirmLabel, e -> {
            close();
            onConfirm.accept(type.getValue());
        });
        confirm.addThemeVariants(ButtonVariant.PRIMARY);
        confirm.addClassName("bot-seat-confirm");
        cancel.addClickListener(e -> close());
        getFooter().add(cancel, confirm);
    }
}
