package com.nassoman.aoe.games;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.RolesAllowed;
import org.apache.commons.lang3.StringUtils;

/**
 * The admin's list of games, with "Create game" (UC-031).
 */
@Route(value = "admin/games", autoLayout = false)
@PageTitle("Games | Ashes of Empire")
@RolesAllowed("ADMIN")
public class GamesView extends PublicPage {

    final Grid<GameSummary> games = new Grid<>();
    final Button createGame = new Button("Create game");

    private final GameCreationService service;

    public GamesView(GameCreationService service, AuthenticationContext authentication) {
        this.service = service;
        useWideColumn();

        games.addColumn(GameSummary::gameNumber).setHeader("No.").setAutoWidth(true).setFlexGrow(0);
        // BR-09 of UC-011: the admin opens every game read-only.
        games.addComponentColumn(game -> new RouterLink(game.name(), GameAdminView.class, GameAdminView.game(game.gameNumber())))
                .setHeader("Name").setFlexGrow(1);
        games.addColumn(game -> statusLabel(game.status())).setHeader("Status").setAutoWidth(true).setFlexGrow(0);
        games.addColumn(GameSummary::gameMaster).setHeader("Game master").setAutoWidth(true).setFlexGrow(0);
        games.setAllRowsVisible(true);
        games.setEmptyStateText("No games yet.");
        refresh();

        createGame.addThemeVariants(ButtonVariant.PRIMARY);
        createGame.addClickListener(e -> new CreateGameDialog(service, this::created).open());
        Div actions = new Div(createGame);
        actions.addClassName("public-page-actions");

        // UC-009 BR-03
        Button logout = new Button("Log out", e -> authentication.logout());
        Div footer = new Div(new RouterLink("Back to start", StartView.class), logout);
        footer.addClassName("public-page-footer");

        addContent(new H1("Games"),
                new Paragraph("Create a game and choose its game master. The game master then fills it with players and starts it."),
                actions, games, footer);
    }

    /** Main Flow step 7, AF-4. */
    private void created(CreateGameResult.Created created) {
        refresh();
        Notification.show(created.mailSent()
                ? "Game " + created.gameNumber() + " created"
                : "Game " + created.gameNumber() + " created. The email to the game master could not be sent.");
    }

    private void refresh() {
        games.setItems(service.games());
    }

    static String statusLabel(GameStatus status) {
        return StringUtils.capitalize(status.name().toLowerCase());
    }
}
