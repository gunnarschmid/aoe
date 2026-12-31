package com.nassoman.aoe.games;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.RolesAllowed;

/**
 * The admin's list of games, with "Create game" (UC-031).
 */
@Route(value = "admin/games", autoLayout = false)
@RolesAllowed("ADMIN")
public class GamesView extends PublicPage implements HasDynamicTitle {

    final Grid<GameSummary> games = new Grid<>();
    final Button createGame = new Button(getTranslation("games.create.title"));

    private final GameCreationService service;

    public GamesView(GameCreationService service, AuthenticationContext authentication) {
        this.service = service;
        useWideColumn();

        games.addColumn(GameSummary::gameNumber).setHeader(getTranslation("games.col.no")).setAutoWidth(true).setFlexGrow(0);
        // BR-09 of UC-011: the admin opens every game read-only.
        games.addComponentColumn(game -> new RouterLink(game.name(), GameAdminView.class, GameAdminView.game(game.gameNumber())))
                .setHeader(getTranslation("games.col.name")).setFlexGrow(1);
        games.addColumn(game -> statusLabel(game.status())).setHeader(getTranslation("games.col.status")).setAutoWidth(true).setFlexGrow(0);
        games.addColumn(GameSummary::gameMaster).setHeader(getTranslation("games.col.gameMaster")).setAutoWidth(true).setFlexGrow(0);
        games.setAllRowsVisible(true);
        games.setEmptyStateText(getTranslation("games.list.empty"));
        refresh();

        createGame.addThemeVariants(ButtonVariant.PRIMARY);
        createGame.addClickListener(e -> new CreateGameDialog(service, this::created).open());
        Div actions = new Div(createGame);
        actions.addClassName("public-page-actions");

        // UC-009 BR-03
        Button logout = new Button(getTranslation("common.logOut"), e -> authentication.logout());
        Div footer = new Div(new RouterLink(getTranslation("common.backToStart"), StartView.class), logout);
        footer.addClassName("public-page-footer");

        addContent(new H1(getTranslation("games.list.title")), new Paragraph(getTranslation("games.list.intro")),
                actions, games, footer);
    }

    /** Main Flow step 7, AF-4. */
    private void created(CreateGameResult.Created created) {
        refresh();
        Notification.show(getTranslation(created.mailSent() ? "games.list.created" : "games.list.createdNoMail",
                created.gameNumber()));
    }

    @Override
    public String getPageTitle() {
        return getTranslation("games.list.pageTitle");
    }

    private void refresh() {
        games.setItems(service.games());
    }

    static String statusLabel(GameStatus status) {
        return Texts.t("games.status." + status.name());
    }
}
