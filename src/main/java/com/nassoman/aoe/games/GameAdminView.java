package com.nassoman.aoe.games;

import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.turns.TurnManagementView;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;

import java.util.Optional;

/**
 * The administration page of one game (UC-011 UI Surface): its game master, or the
 * admin read-only (BR-09).
 */
@Route(value = "games/:gameNumber(\\d+)/admin", autoLayout = false)
@PermitAll
public class GameAdminView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    public static final String READ_ONLY_NOTE = "You see this game read-only. Only its game master can change it.";

    private final GameSetupService service;
    private final AuthenticationContext authentication;
    private String title = "Game | Ashes of Empire";

    public GameAdminView(GameSetupService service, AuthenticationContext authentication) {
        this.service = service;
        this.authentication = authentication;
        useWideColumn();
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<Integer> number = event.getRouteParameters().getInteger("gameNumber");
        Optional<GameRole> role = number.flatMap(n ->
                service.role(n, authentication.getPrincipalName().orElse(null), authentication.hasRole("ADMIN")));
        Optional<GameOverview> game = role.flatMap(r -> service.overview(number.get()));
        if (game.isEmpty()) {
            event.rerouteToError(NotFoundException.class); // BR-09
            return;
        }
        show(game.get(), role.get());
    }

    @Override
    public String getPageTitle() {
        return title;
    }

    public static RouteParameters game(int gameNumber) {
        return new RouteParameters("gameNumber", String.valueOf(gameNumber));
    }

    private void show(GameOverview game, GameRole role) {
        clearContent();
        title = "Game " + game.gameNumber() + " | Ashes of Empire";
        addContent(new H1("Game " + game.gameNumber() + ": " + game.name()));
        if (!role.canChange()) {
            Paragraph note = new Paragraph(READ_ONLY_NOTE);
            note.addClassName("game-read-only-note");
            addContent(note);
        }

        DescriptionList facts = new DescriptionList();
        facts.addClassName("game-facts");
        fact(facts, "Status", GamesView.statusLabel(game.status()));
        fact(facts, "Game master", game.gameMaster());
        if (game.status() != GameStatus.SETUP) {
            fact(facts, "Current turn", String.valueOf(game.currentTurn()));
            if (game.result() != null) {
                fact(facts, "Result", game.result());
            } else {
                fact(facts, "Next deadline", BrowserTime.format(game.deadline()));
            }
            fact(facts, "Days between turns", String.valueOf(game.turnIntervalDays()));
            fact(facts, "Early evaluation", game.earlyEvaluation() ? "On" : "Off");
            fact(facts, "Neutral planets", game.neutralStrategy());
        }
        addContent(facts);

        if (game.status() == GameStatus.SETUP) {
            addContent(new Paragraph("The game waits for its players. Fill it from the waiting list and start it."));
            Button setUp = new Button("Set up game", e -> getUI().ifPresent(ui ->
                    ui.navigate(GameSetupView.class, game(game.gameNumber()))));
            setUp.addThemeVariants(ButtonVariant.PRIMARY);
            Div actions = new Div(setUp);
            actions.addClassName("public-page-actions");
            addContent(actions); // the admin opens the set-up page read-only (BR-09)
        } else {
            if (game.status() == GameStatus.ACTIVE) {
                Button manage = new Button("Manage turn", e -> getUI().ifPresent(ui ->
                        ui.navigate(TurnManagementView.class, TurnManagementView.game(game.gameNumber())))); // UC-020
                manage.addThemeVariants(ButtonVariant.PRIMARY);
                Div actions = new Div(manage);
                actions.addClassName("public-page-actions");
                addContent(actions);
            }
            addContent(new H2("Empires"), empires(game));
        }
        addContent(footer(role));
    }

    private static void fact(DescriptionList list, String term, String value) {
        list.add(new DescriptionList.Term(term), new DescriptionList.Description(value));
    }

    private static Grid<EmpireSummary> empires(GameOverview game) {
        Grid<EmpireSummary> grid = new Grid<>();
        grid.addColumn(EmpireSummary::playerNumber).setHeader("No.").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(EmpireSummary::rulerName).setHeader("Ruler").setFlexGrow(1);
        grid.addColumn(EmpireSummary::homePlanet).setHeader("Home planet").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(EmpireSummary::username).setHeader("Player").setAutoWidth(true).setFlexGrow(0); // BR-06
        grid.setItems(game.empires());
        grid.setAllRowsVisible(true);
        return grid;
    }

    private Component footer(GameRole role) {
        RouterLink back = role.canChange()
                ? new RouterLink("My games", MyGamesView.class)
                : new RouterLink("All games", GamesView.class);
        Div footer = new Div(back, new Button("Log out", e -> authentication.logout())); // UC-009 BR-03
        footer.addClassName("public-page-footer");
        return footer;
    }
}
