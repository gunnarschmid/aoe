package com.nassoman.aoe.games;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;

/**
 * "My games as game master" (UC-011 UI Surface): the games the user runs.
 */
@Route(value = "games", autoLayout = false)
@PermitAll
public class MyGamesView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    static final String NO_GAMES = "games.mine.noGames";

    final Grid<GameSummary> games = new Grid<>();

    private final GameSetupService service;
    private final AuthenticationContext authentication;

    public MyGamesView(GameSetupService service, AuthenticationContext authentication) {
        this.service = service;
        this.authentication = authentication;
        useWideColumn();

        games.addComponentColumn(game -> new RouterLink(game.gameNumber() + ": " + game.name(), GameAdminView.class,
                GameAdminView.game(game.gameNumber()))).setHeader(getTranslation("games.col.game")).setFlexGrow(1);
        games.addColumn(game -> GamesView.statusLabel(game.status())).setHeader(getTranslation("games.col.status")).setAutoWidth(true).setFlexGrow(0);
        games.setAllRowsVisible(true);
        games.setEmptyStateText(getTranslation(NO_GAMES));

        Div footer = new Div(new RouterLink(getTranslation("common.backToStart"), StartView.class),
                new Button(getTranslation("common.logOut"), e -> authentication.logout())); // UC-009 BR-03
        footer.addClassName("public-page-footer");
        addContent(new H1(getTranslation("games.mine.title")), games, footer);
    }

    @Override
    public String getPageTitle() {
        return getTranslation("games.mine.pageTitle");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (authentication.hasRole("ADMIN")) {
            event.forwardTo(GamesView.class); // the admin runs no games; all games are there
            return;
        }
        games.setItems(service.gamesRunBy(authentication.getPrincipalName().orElse("")));
    }
}
