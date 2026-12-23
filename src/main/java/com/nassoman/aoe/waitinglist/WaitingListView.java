package com.nassoman.aoe.waitinglist;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Section;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The waiting lists for a new game and for stand-by (UC-010).
 */
@Route(value = "waiting-list", autoLayout = false)
@PageTitle("Join a game | Ashes of Empire")
@PermitAll
public class WaitingListView extends PublicPage implements BeforeEnterObserver {

    static final String STANDBY_CONFIRMATION =
            "As a stand-by player you take over a free seat in a running game. You cannot choose the game or the seat.";

    private final WaitingListService service;
    private final AuthenticationContext authentication;
    private final List<HomePlanet> homePlanets;
    private final Section newGame = new Section();
    private final Section standby = new Section();

    public WaitingListView(WaitingListService service, AuthenticationContext authentication) {
        this.service = service;
        this.authentication = authentication;
        this.homePlanets = service.homePlanets();
        newGame.addClassName("waiting-list-section");
        standby.addClassName("waiting-list-section");

        Button logout = new Button("Log out", e -> authentication.logout()); // UC-009 BR-03
        Div footer = new Div(new RouterLink("Back to start", StartView.class), logout);
        footer.addClassName("public-page-footer");

        addContent(new H1("Join a game"),
                new Paragraph("Put yourself on a waiting list. When enough players are waiting, a game master starts a new game; stand-by players take over free seats in running games."),
                newGame, standby, footer);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (authentication.hasRole("ADMIN")) {
            event.forwardTo(StartView.class); // AF-6
            return;
        }
        refresh();
    }

    /** Main Flow step 1 and 7. */
    private void refresh() {
        WaitingListOverview overview = service.overview(username());
        fill(newGame, WaitingListType.NEW_GAME, "New game", overview);
        fill(standby, WaitingListType.STANDBY, "Stand-by", overview);
    }

    private void fill(Section section, WaitingListType type, String title, WaitingListOverview overview) {
        section.removeAll();
        int waiting = overview.waiting(type);
        section.add(new H2(title));
        Div actions = new Div();
        actions.addClassName("public-page-actions");
        overview.own(type).ifPresentOrElse(own -> {
            section.add(new Paragraph("You are number " + own.position() + " of " + waiting + "."));
            if (type == WaitingListType.NEW_GAME) {
                section.add(new Paragraph(preferencesText(own.preferences())));
                if (!own.wishes().isEmpty()) {
                    section.add(new Paragraph("Wishes: " + own.wishes().describe() + "."));
                }
                Button change = new Button("Change preferences", e -> openRanking(own.preferences(), own.wishes(), false));
                actions.add(change);
            }
            actions.add(new Button("Withdraw", e -> confirmWithdraw(type)));
        }, () -> {
            section.add(new Paragraph(waiting == 1 ? "1 player is waiting." : waiting + " players are waiting."));
            Button join = new Button("Join", e -> {
                if (type == WaitingListType.NEW_GAME) {
                    openRanking(List.of(), GameWishes.NONE, true);
                } else {
                    confirmStandby();
                }
            });
            join.addThemeVariants(ButtonVariant.PRIMARY);
            join.setAriaLabel("Join the list for " + (type == WaitingListType.NEW_GAME ? "a new game" : "stand-by"));
            actions.add(join);
        });
        section.add(actions);
    }

    private String preferencesText(List<Integer> preferences) {
        if (preferences.isEmpty()) {
            return "No preferences: your home planet is assigned by lot.";
        }
        Function<Integer, String> label = number -> homePlanets.stream()
                .filter(p -> p.number() == number).findFirst().map(HomePlanet::label).orElse("#" + number);
        return "Your preferences: " + preferences.stream().map(label).collect(Collectors.joining(", ")) + ".";
    }

    /** Main Flow steps 3–6 (joining) or AF-4 (changing). */
    private void openRanking(List<Integer> current, GameWishes currentWishes, boolean joining) {
        Dialog dialog = new Dialog(joining ? "Join the list for a new game" : "Change preferences");
        dialog.addClassName("planet-ranking-dialog");
        HomePlanetRanking ranking = new HomePlanetRanking(homePlanets, current);
        GameWishesFields wishes = new GameWishesFields(currentWishes);
        dialog.add(new Paragraph("Tick the home planets you would like, most wanted first. Drag them or use the arrows to change the order."),
                ranking, wishes);
        Button cancel = new Button("Cancel", e -> dialog.close());
        Button confirm = new Button(joining ? "Join the list" : "Save", e -> {
            Optional<GameWishes> given = wishes.wishes();
            if (given.isEmpty()) {
                return; // the field shows the error
            }
            if (joining) {
                service.join(username(), WaitingListType.NEW_GAME, ranking.getRanking(), given.get());
            } else {
                service.changePreferences(username(), ranking.getRanking(), given.get());
            }
            dialog.close();
            refresh();
        });
        confirm.addThemeVariants(ButtonVariant.PRIMARY);
        dialog.getFooter().add(cancel, confirm);
        dialog.open();
    }

    /** AF-2. */
    private void confirmStandby() {
        ConfirmDialog dialog = new ConfirmDialog("Join the stand-by list?", STANDBY_CONFIRMATION, "Join the list", e -> {
            service.join(username(), WaitingListType.STANDBY, List.of());
            refresh();
        });
        dialog.setCancelable(true);
        dialog.addClassName("waiting-list-confirm");
        dialog.open();
    }

    /** AF-5. */
    private void confirmWithdraw(WaitingListType type) {
        ConfirmDialog dialog = new ConfirmDialog("Withdraw from the list?",
                "You lose your place. If you join again later, you start at the end.", "Withdraw", e -> {
            service.withdraw(username(), type);
            refresh();
        });
        dialog.setCancelable(true);
        dialog.setConfirmButtonTheme("error primary");
        dialog.addClassName("waiting-list-confirm");
        dialog.open();
    }

    private String username() {
        return authentication.getPrincipalName().orElse(null);
    }
}
