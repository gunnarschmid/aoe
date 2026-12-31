package com.nassoman.aoe.home;

import com.nassoman.aoe.fame.HallOfFameView;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.notification.Notification;
import com.nassoman.aoe.seats.SeatService;
import com.nassoman.aoe.seats.SeatResult;
import com.nassoman.aoe.seats.SeatOfferCard;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.accounts.AccountsView;
import com.nassoman.aoe.games.GamesView;
import com.nassoman.aoe.games.MyGamesView;
import com.nassoman.aoe.dashboard.DashboardService;
import com.nassoman.aoe.dashboard.DashboardGame;
import com.nassoman.aoe.dashboard.PlayerDashboard;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.nassoman.aoe.waitinglist.WaitingListView;
import com.nassoman.aoe.registration.RegisterView;
import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.settings.AdminSettingsView;
import com.nassoman.aoe.settings.ApplicationSettingsService;
import com.nassoman.aoe.profile.MyAccountView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import com.vaadin.flow.spring.security.AuthenticationContext;

/**
 * Start page (UC-028 UI Surface "Landing page"). Visitors see "Create account" while
 * registration is open, and "Log in". Logged-in users see who they are and can log out;
 * everyone but the admin also sees their player dashboard (UC-005).
 */
@Route(value = "", autoLayout = false)
@PageTitle("Ashes of Empire")
@AnonymousAllowed
public class StartView extends PublicPage {

    public StartView(AuthenticationContext authentication, ApplicationSettingsService settings, GameSetupService games,
                     DashboardService dashboard, WaitingListService waitingLists, SeatService seats) {
        addContent(new H1(getTranslation("start.welcome")));
        Div actions = new Div();
        actions.addClassName("public-page-actions");

        if (authentication.isAuthenticated()) {
            addContent(new Paragraph(getTranslation("start.loggedInAs", authentication.getPrincipalName().orElse(""))));
            if (authentication.hasRole("ADMIN")) {
                Button settingsButton = new Button(getTranslation("start.settings"), e -> getUI().ifPresent(ui -> ui.navigate(AdminSettingsView.class)));
                Button gamesButton = new Button(getTranslation("start.games"), e -> getUI().ifPresent(ui -> ui.navigate(GamesView.class)));
                gamesButton.addThemeVariants(ButtonVariant.PRIMARY);
                Button accountsButton = new Button(getTranslation("start.accounts"), e -> getUI().ifPresent(ui -> ui.navigate(AccountsView.class)));
                actions.add(gamesButton, accountsButton, settingsButton); // UC-032 UI Surface
            } else {
                // UC-005: the player dashboard.
                String username = authentication.getPrincipalName().orElse("");
                useWideColumn();
                // UC-024 step 5: a seat offered to this stand-by player
                seats.offerFor(username).ifPresent(offer -> addContent(new SeatOfferCard(offer, accept -> {
                    SeatResult result = accept ? seats.accept(username, offer.gameNumber())
                            : seats.decline(username, offer.gameNumber());
                    String message = switch (result) {
                        case SeatResult.Done done -> done.message();
                        case SeatResult.Rejected rejected -> rejected.message();
                        case SeatResult.NotFound ignored -> "";
                    };
                    Notification notification = Notification.show(message, 5000, Notification.Position.BOTTOM_START);
                    if (result instanceof SeatResult.Rejected) {
                        notification.addThemeVariants(NotificationVariant.ERROR);
                    }
                    getUI().ifPresent(ui -> ui.refreshCurrentRoute(false));
                })));
                addContent(new PlayerDashboard(dashboard.gamesOf(username), waitingLists.overview(username),
                        game -> confirmLeave(seats, username, game)));
                // UC-010: everyone but the admin can join a waiting list.
                Button join = new Button(getTranslation("start.joinGame"), e -> getUI().ifPresent(ui -> ui.navigate(WaitingListView.class)));
                join.addThemeVariants(ButtonVariant.PRIMARY);
                actions.add(join);
                // UC-011: only users the admin made game master see their games.
                if (!games.gamesRunBy(authentication.getPrincipalName().orElse("")).isEmpty()) {
                    actions.add(new Button(getTranslation("start.myGames"), e -> getUI().ifPresent(ui -> ui.navigate(MyGamesView.class))));
                }
            }
            // UC-023: the results of all ended games
            actions.add(new Button(getTranslation("start.hallOfFame"), e -> getUI().ifPresent(ui -> ui.navigate(HallOfFameView.class))));
            // UC-036: every user's own settings, the language among them
            actions.add(new Button(getTranslation("start.myAccount"), e -> getUI().ifPresent(ui -> ui.navigate(MyAccountView.class))));
            actions.add(new Button(getTranslation("common.logOut"), e -> authentication.logout()));
        } else {
            addContent(new Paragraph(getTranslation("start.intro")));
            Button login = new Button(getTranslation("start.logIn"), e -> getUI().ifPresent(ui -> ui.navigate(LoginView.class)));
            if (settings.isRegistrationOpen()) {
                Button register = new Button(getTranslation("start.createAccount"), e -> getUI().ifPresent(ui -> ui.navigate(RegisterView.class)));
                register.addThemeVariants(ButtonVariant.PRIMARY);
                actions.add(register);
            } else {
                login.addThemeVariants(ButtonVariant.PRIMARY);
            }
            actions.add(login);
        }
        addContent(actions);
    }

    /** UC-024 AF-1, BR-02: the player leaves at once, without a reason, after confirming. */
    private void confirmLeave(SeatService seats, String username, DashboardGame game) {
        ConfirmDialog dialog = new ConfirmDialog(getTranslation("dashboard.leaveTitle", game.gameNumber(), game.name()),
                getTranslation(LEAVE_TEXT), getTranslation("dashboard.leave"), e -> {
            SeatResult result = seats.leave(game.gameNumber(), username);
            if (result instanceof SeatResult.Done done) {
                Notification.show(done.message(), 3000, Notification.Position.BOTTOM_START);
            } else if (result instanceof SeatResult.Rejected rejected) {
                Notification.show(rejected.message(), 6000, Notification.Position.BOTTOM_START)
                        .addThemeVariants(NotificationVariant.ERROR);
            }
            getUI().ifPresent(ui -> ui.refreshCurrentRoute(false));
        });
        dialog.setConfirmButtonTheme("error primary");
        dialog.setCancelable(true);
        dialog.setCancelText(getTranslation("common.cancel"));
        dialog.open();
    }

    /** Text key of the confirmation (UC-036). */
    public static final String LEAVE_TEXT = "dashboard.leaveText";
}
