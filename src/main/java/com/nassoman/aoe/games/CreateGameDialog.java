package com.nassoman.aoe.games;

import com.nassoman.aoe.games.CreateGameResult.Field;
import com.nassoman.aoe.i18n.Texts;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.textfield.TextField;

import java.util.List;
import java.util.function.Consumer;

/**
 * Create-game dialog of the Games page (UC-031 Main Flow steps 2–7).
 */
class CreateGameDialog extends Dialog {

    static final String NO_CANDIDATES = "games.create.noCandidates";

    final TextField name = new TextField(getTranslation("games.create.name"));
    final ComboBox<GameMasterCandidate> gameMaster = new ComboBox<>(getTranslation("games.create.gameMaster"));
    final Paragraph noCandidates = new Paragraph(getTranslation(NO_CANDIDATES));
    final Button create = new Button(getTranslation("games.create.create"));
    final Button cancel = new Button(getTranslation("games.cancel"));

    private final GameCreationService service;
    private final Consumer<CreateGameResult.Created> onCreated;

    CreateGameDialog(GameCreationService service, Consumer<CreateGameResult.Created> onCreated) {
        this.service = service;
        this.onCreated = onCreated;
        setHeaderTitle(getTranslation("games.create.title"));
        addClassName("create-game-dialog");

        name.setHelperText(getTranslation("games.create.nameHelp", GameCreationService.MAX_NAME_LENGTH));
        name.setPlaceholder(GameCreationService.defaultName(service.nextGameNumber())); // BR-05: the name it gets when left empty
        name.setWidthFull();
        gameMaster.setItemLabelGenerator(GameMasterCandidate::label);
        gameMaster.setRequiredIndicatorVisible(true);
        gameMaster.setHelperText(getTranslation("games.create.gameMasterHelp"));
        gameMaster.setWidthFull();
        noCandidates.addClassName("create-game-empty");
        Div form = new Div(name, gameMaster, noCandidates);
        form.addClassName("create-game-form");
        add(form);

        create.addThemeVariants(ButtonVariant.PRIMARY);
        create.addClickListener(e -> create());
        create.addClickShortcut(Key.ENTER);
        cancel.addClickListener(e -> close()); // AF-5
        getFooter().add(cancel, create);

        loadCandidates();
    }

    /** Main Flow step 2, AF-1. */
    private void loadCandidates() {
        List<GameMasterCandidate> candidates = service.candidates();
        gameMaster.setItems(candidates);
        boolean any = !candidates.isEmpty();
        gameMaster.setVisible(any);
        noCandidates.setVisible(!any);
        create.setEnabled(any);
    }

    /** Main Flow steps 4–7. */
    private void create() {
        name.setInvalid(false);
        gameMaster.setInvalid(false);
        GameMasterCandidate chosen = gameMaster.getValue();
        CreateGameResult result = service.createGame(name.getValue(), chosen == null ? null : chosen.userId());
        switch (result) {
            case CreateGameResult.Created created -> {
                close();
                onCreated.accept(created);
            }
            case CreateGameResult.Invalid invalid -> showErrors(invalid);
        }
    }

    private void showErrors(CreateGameResult.Invalid invalid) {
        String nameError = invalid.errors().get(Field.NAME);
        if (nameError != null) {
            name.setErrorMessage(nameError);
            name.setInvalid(true);
        }
        String gameMasterError = invalid.errors().get(Field.GAME_MASTER);
        if (gameMasterError != null) {
            if (gameMasterError.equals(Texts.t(GameCreationService.NOT_ELIGIBLE))) {
                // AF-3: the list may have changed since the dialog opened.
                List<GameMasterCandidate> candidates = service.candidates();
                gameMaster.setItems(candidates);
                gameMaster.clear();
            }
            gameMaster.setErrorMessage(gameMasterError);
            gameMaster.setInvalid(true);
        }
        (nameError != null ? name : gameMaster).focus();
    }
}
