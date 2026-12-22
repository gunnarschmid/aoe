package com.nassoman.aoe.home;

import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.GamesView;
import com.nassoman.aoe.games.MyGamesView;
import com.nassoman.aoe.dashboard.DashboardService;
import com.nassoman.aoe.dashboard.PlayerDashboard;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.nassoman.aoe.waitinglist.WaitingListView;
import com.nassoman.aoe.registration.RegisterView;
import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.settings.AdminSettingsView;
import com.nassoman.aoe.settings.ApplicationSettingsService;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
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
                     DashboardService dashboard, WaitingListService waitingLists) {
        addContent(new H1("Welcome"));
        Div actions = new Div();
        actions.addClassName("public-page-actions");

        if (authentication.isAuthenticated()) {
            addContent(new Paragraph("You are logged in as " + authentication.getPrincipalName().orElse("") + "."));
            if (authentication.hasRole("ADMIN")) {
                Button settingsButton = new Button("Settings", e -> getUI().ifPresent(ui -> ui.navigate(AdminSettingsView.class)));
                Button gamesButton = new Button("Games", e -> getUI().ifPresent(ui -> ui.navigate(GamesView.class)));
                gamesButton.addThemeVariants(ButtonVariant.PRIMARY);
                actions.add(gamesButton, settingsButton);
            } else {
                // UC-005: the player dashboard.
                String username = authentication.getPrincipalName().orElse("");
                useWideColumn();
                addContent(new PlayerDashboard(dashboard.gamesOf(username), waitingLists.overview(username)));
                // UC-010: everyone but the admin can join a waiting list.
                Button join = new Button("Join a game", e -> getUI().ifPresent(ui -> ui.navigate(WaitingListView.class)));
                join.addThemeVariants(ButtonVariant.PRIMARY);
                actions.add(join);
                // UC-011: only users the admin made game master see their games.
                if (!games.gamesRunBy(authentication.getPrincipalName().orElse("")).isEmpty()) {
                    actions.add(new Button("My games as game master", e -> getUI().ifPresent(ui -> ui.navigate(MyGamesView.class))));
                }
            }
            actions.add(new Button("Log out", e -> authentication.logout()));
        } else {
            addContent(new Paragraph("Rule an empire among forty worlds: read your turn reports and send your orders online."));
            Button login = new Button("Log in", e -> getUI().ifPresent(ui -> ui.navigate(LoginView.class)));
            if (settings.isRegistrationOpen()) {
                Button register = new Button("Create account", e -> getUI().ifPresent(ui -> ui.navigate(RegisterView.class)));
                register.addThemeVariants(ButtonVariant.PRIMARY);
                actions.add(register);
            } else {
                login.addThemeVariants(ButtonVariant.PRIMARY);
            }
            actions.add(login);
        }
        addContent(actions);
    }
}
