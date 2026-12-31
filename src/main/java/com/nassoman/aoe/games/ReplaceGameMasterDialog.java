package com.nassoman.aoe.games;

import com.nassoman.aoe.i18n.Texts;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;

import java.util.List;
import java.util.function.Consumer;

/**
 * The admin's dialog to hand a game to another game master (UC-033 Main Flow steps 1–6).
 */
class ReplaceGameMasterDialog extends Dialog {

    final Paragraph current;
    final ComboBox<GameMasterCandidate> gameMaster = new ComboBox<>(getTranslation("games.replace.newGameMaster"));
    final Paragraph noCandidates = new Paragraph(getTranslation(GameMasterReplacement.NO_CANDIDATES));
    final Button replace = new Button(getTranslation("games.replace.replace"));
    final Button cancel = new Button(getTranslation("games.cancel"));

    private final GameMasterReplacement service;
    private final int gameNumber;
    private final String admin;
    private final Consumer<GameMasterReplacement.Result> onDone;

    ReplaceGameMasterDialog(GameMasterReplacement service, int gameNumber, String currentGameMaster, String admin,
                            Consumer<GameMasterReplacement.Result> onDone) {
        this.service = service;
        this.gameNumber = gameNumber;
        this.admin = admin;
        this.onDone = onDone;
        setHeaderTitle(getTranslation("games.replace.title"));
        addClassName("replace-game-master-dialog");

        current = new Paragraph(getTranslation("games.replace.current", gameNumber, currentGameMaster));
        gameMaster.setItemLabelGenerator(GameMasterCandidate::label);
        gameMaster.setRequiredIndicatorVisible(true);
        gameMaster.setWidthFull();
        noCandidates.addClassName("create-game-empty");
        Div form = new Div(current, gameMaster, noCandidates);
        form.addClassName("create-game-form");
        add(form);

        replace.addThemeVariants(ButtonVariant.PRIMARY);
        replace.addClickListener(e -> replace());
        cancel.addClickListener(e -> close()); // AF-5
        getFooter().add(cancel, replace);
        load();
    }

    /** Main Flow step 1, AF-1. */
    private void load() {
        List<GameMasterCandidate> candidates = service.candidates(gameNumber);
        gameMaster.setItems(candidates);
        boolean any = !candidates.isEmpty();
        gameMaster.setVisible(any);
        noCandidates.setVisible(!any);
        replace.setEnabled(any);
    }

    /** Main Flow steps 2–6, AF-2, AF-3. */
    private void replace() {
        GameMasterCandidate chosen = gameMaster.getValue();
        if (chosen == null) {
            gameMaster.setErrorMessage(getTranslation("games.replace.choose"));
            gameMaster.setInvalid(true);
            return;
        }
        GameMasterReplacement.Result result = service.replace(gameNumber, admin, chosen.userId());
        if (result instanceof GameMasterReplacement.Result.Rejected(String message)
                && message.equals(Texts.t(GameMasterReplacement.NO_LONGER_ELIGIBLE))) {
            load(); // AF-2: the list may have changed since the dialog opened
            gameMaster.clear();
            gameMaster.setErrorMessage(message);
            gameMaster.setInvalid(true);
            return;
        }
        close();
        onDone.accept(result);
    }
}
