package com.nassoman.aoe.games;

import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.nassoman.aoe.seats.SeatService;
import com.nassoman.aoe.seats.SeatResult;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.media.GalacticMediaView;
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
    private final SeatService seats;
    private final AuthenticationContext authentication;
    private String title = "Game | Ashes of Empire";
    private int gameNumberShown;

    public GameAdminView(GameSetupService service, SeatService seats, AuthenticationContext authentication) {
        this.service = service;
        this.seats = seats;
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
        gameNumberShown = game.gameNumber();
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
                Button media = new Button("Galactic Media", e -> getUI().ifPresent(ui ->
                        ui.navigate(GalacticMediaView.class, GalacticMediaView.game(game.gameNumber())))); // UC-025
                Div actions = new Div(manage, media);
                actions.addClassName("public-page-actions");
                addContent(actions);
            }
            addContent(new H2("Empires"), empires(game, role.canChange() && game.status() == GameStatus.ACTIVE));
        }
        addContent(footer(role));
    }

    private static void fact(DescriptionList list, String term, String value) {
        list.add(new DescriptionList.Term(term), new DescriptionList.Description(value));
    }

    /** UC-011 BR-06; UC-024 UI Surface: status, missed turns and the GM's seat actions. */
    private Grid<EmpireSummary> empires(GameOverview game, boolean manage) {
        Grid<EmpireSummary> grid = new Grid<>();
        grid.addClassName("game-seats");
        grid.addColumn(EmpireSummary::playerNumber).setHeader("No.").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(EmpireSummary::rulerName).setHeader("Ruler").setFlexGrow(1);
        grid.addColumn(EmpireSummary::homePlanet).setHeader("Home planet").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(e -> e.username().isEmpty() ? "—" : e.username()).setHeader("Player").setAutoWidth(true)
                .setFlexGrow(0); // BR-06
        if (game.status() != GameStatus.SETUP) {
            grid.addColumn(GameAdminView::seatStatus).setHeader("Status").setAutoWidth(true).setFlexGrow(0);
            grid.addColumn(EmpireSummary::missedTurns).setHeader("Missed turns").setAutoWidth(true).setFlexGrow(0)
                    .setTextAlign(ColumnTextAlign.END);
        }
        if (manage) {
            grid.addComponentColumn(this::seatActions).setHeader("").setAutoWidth(true).setFlexGrow(0);
        }
        grid.setItems(game.empires());
        grid.setAllRowsVisible(true);
        return grid;
    }

    static String seatStatus(EmpireSummary seat) {
        return switch (seat.status()) {
            case ACTIVE -> seat.accountDisabled() ? "Active · account disabled" : "Active";
            case VACANT -> seat.offeredTo() == null ? "Vacant" : "Vacant · offered to " + seat.offeredTo();
            case ELIMINATED -> "Eliminated";
            case RESIGNED -> "Resigned";
        };
    }

    private Component seatActions(EmpireSummary seat) {
        Div actions = new Div();
        actions.addClassName("game-seat-actions");
        if (seat.removable()) {
            Button remove = new Button("Remove", e -> confirmRemoval(seat));
            remove.addThemeVariants(ButtonVariant.ERROR, ButtonVariant.TERTIARY);
            remove.setAriaLabel("Remove " + seat.username() + " from seat " + seat.playerNumber());
            actions.add(remove);
        }
        if (seat.offerable()) {
            Button offer = new Button("Offer to stand-by", e -> handle(
                    seats.offer(gameNumber(), username(), seat.playerNumber())));
            offer.addThemeVariants(ButtonVariant.TERTIARY);
            offer.setAriaLabel("Offer seat " + seat.playerNumber() + " to a stand-by player");
            actions.add(offer);
        }
        return actions;
    }

    /** UC-024 Main Flow step 3. */
    private void confirmRemoval(EmpireSummary seat) {
        String why = seat.missedTurns() >= EmpireSummary.MISSED_TURNS_FOR_REMOVAL
                ? "sent no orders for " + seat.missedTurns() + " turns in a row" : "has a disabled account";
        ConfirmDialog dialog = new ConfirmDialog("Remove " + seat.username() + "?",
                seat.username() + " (" + seat.rulerName() + ") " + why + ". They lose the seat, and it is offered to "
                        + "the first stand-by player. This cannot be undone.",
                "Remove", e -> handle(seats.remove(gameNumber(), username(), seat.playerNumber())));
        dialog.setConfirmButtonTheme("error primary");
        dialog.setCancelable(true);
        dialog.open();
    }

    private void handle(SeatResult result) {
        switch (result) {
            case SeatResult.Done done -> Notification.show(done.message(), 4000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.SUCCESS);
            case SeatResult.Rejected rejected -> Notification.show(rejected.message(), 6000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.ERROR);
            case SeatResult.NotFound ignored -> { }
        }
        getUI().ifPresent(ui -> ui.refreshCurrentRoute(false));
    }

    private int gameNumber() {
        return gameNumberShown;
    }

    private String username() {
        return authentication.getPrincipalName().orElse(null);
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
