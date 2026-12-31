package com.nassoman.aoe.accounts;

import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.RolesAllowed;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * One account with its parts and the actions its status allows (UC-032 Main Flow steps 4–9, AF-1 … AF-11).
 */
@Route(value = "admin/accounts/:id(\\d+)", autoLayout = false)
@RolesAllowed("ADMIN")
public class AccountView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    private final AccountAdminService service;
    private final AuthenticationContext authentication;
    private String title;

    public AccountView(AccountAdminService service, AuthenticationContext authentication) {
        this.service = service;
        this.authentication = authentication;
        this.title = getTranslation("accounts.account.pageTitle");
        useWideColumn();
    }

    public static RouteParameters account(long id) {
        return new RouteParameters("id", String.valueOf(id));
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<AccountDetails> account = event.getRouteParameters().getLong("id").flatMap(service::details);
        if (account.isEmpty()) {
            event.rerouteToError(NotFoundException.class); // BR-01: unknown, or the admin's own
            return;
        }
        show(account.get());
    }

    @Override
    public String getPageTitle() {
        return title;
    }

    private void show(AccountDetails account) {
        clearContent();
        title = account.username() + " | Ashes of Empire";
        addContent(new H1(account.username()));

        DescriptionList facts = new DescriptionList();
        facts.addClassName("game-facts");
        fact(facts, getTranslation("accounts.status"), account.status().label());
        fact(facts, getTranslation("accounts.email"), account.email() == null ? "—" : account.email());
        fact(facts, getTranslation("accounts.created"), BrowserTime.format(account.createdAt()));
        fact(facts, getTranslation("accounts.emailConfirmed"), account.emailConfirmedAt() == null
                ? getTranslation("accounts.notYet") : BrowserTime.format(account.emailConfirmedAt()));
        addContent(facts);

        if (account.status() == AccountStatus.ANONYMIZED) { // AF-7
            Paragraph note = new Paragraph(getTranslation("accounts.anonymizedNote"));
            note.addClassName("game-read-only-note");
            addContent(note);
        }
        List<AccountAction> actions = account.status().actions();
        if (!actions.isEmpty()) {
            Div buttons = new Div();
            buttons.addClassName("public-page-actions");
            for (AccountAction action : actions) {
                Button button = new Button(action.label(), e -> act(account, action));
                if (action == AccountAction.DELETE || action == AccountAction.DISABLE) {
                    button.addThemeVariants(ButtonVariant.ERROR);
                }
                buttons.add(button);
            }
            addContent(buttons);
        }

        section(getTranslation("accounts.seats"), account.seats(), s -> link(gameLabel(s.gameNumber(), s.gameName()),
                s.gameNumber(), getTranslation("accounts.seatLine", s.playerNumber(),
                        getTranslation("accounts.empireStatus." + s.status().name()))));
        section(getTranslation("accounts.gamesRun"), account.runs(), g -> link(gameLabel(g.gameNumber(), g.gameName()),
                g.gameNumber(), " · " + getTranslation("accounts.gameStatus." + g.status().name())));
        section(getTranslation("accounts.waiting"), account.waiting(), w -> new ListItem(
                getTranslation("accounts.waitingLine", w.list(), w.position(), BrowserTime.format(w.since()))));
        section("Hall of Fame", account.fame(), f -> link(gameLabel(f.gameNumber(), f.gameName()),
                f.gameNumber(), getTranslation("accounts.fameLine", f.finalRank())));

        Button logout = new Button(getTranslation("common.logOut"), e -> authentication.logout());
        Div links = new Div(new RouterLink(getTranslation("accounts.all"), AccountsView.class),
                new RouterLink(getTranslation("common.backToStart"), StartView.class));
        links.addClassName("fame-footer-links");
        Div footer = new Div(links, logout);
        footer.addClassName("public-page-footer");
        addContent(footer);
    }

    private <T> void section(String heading, List<T> items, Function<T, Component> line) {
        UnorderedList list = new UnorderedList();
        list.addClassName("account-parts");
        items.forEach(item -> list.add(line.apply(item)));
        addContent(new H2(heading), items.isEmpty() ? new Paragraph(getTranslation("accounts.none")) : list);
    }

    private String gameLabel(int number, String name) {
        return getTranslation("accounts.gameLabel", number, name);
    }

    private static ListItem link(String text, int gameNumber, String rest) {
        return new ListItem(new RouterLink(text, GameAdminView.class, GameAdminView.game(gameNumber)),
                new Span(rest));
    }

    // --- Actions -------------------------------------------------------------------------------

    private void act(AccountDetails account, AccountAction action) {
        String admin = authentication.getPrincipalName().orElse(null);
        if ((action == AccountAction.DISABLE || action == AccountAction.DELETE) && account.blockingGame() != null) {
            refuse(account); // AF-6
            return;
        }
        switch (action) {
            case DISABLE -> {
                TextArea message = message();
                confirm(getTranslation("accounts.disable.heading", account.username()),
                        getTranslation("accounts.disable.text"), action, message, null,
                        () -> service.disable(admin, account.id(), account.status(), message.getValue()), account);
            }
            case ENABLE -> confirm(getTranslation("accounts.enable.heading", account.username()),
                    getTranslation("accounts.enable.text"), action, null, null,
                    () -> service.enable(admin, account.id(), account.status()), account);
            case CONFIRM_EMAIL -> confirm(getTranslation("accounts.confirmEmail.heading", account.username()),
                    getTranslation("accounts.confirmEmail.text"), action,
                    null, null, () -> service.confirmEmail(admin, account.id(), account.status()), account);
            case RESEND_LINK -> handle(service.resendLink(admin, account.id()), account);
            case DELETE -> {
                TextArea message = message();
                TextField typed = new TextField(getTranslation("accounts.delete.type", account.username()));
                typed.setValueChangeMode(ValueChangeMode.EAGER);
                typed.setWidthFull();
                String what = getTranslation(account.tookPart() ? "accounts.delete.anonymize" : "accounts.delete.complete");
                confirm(getTranslation("accounts.delete.heading", account.username()),
                        what + " " + getTranslation("accounts.getsEmail"), action, message, typed,
                        () -> service.delete(admin, account.id(), account.status(), typed.getValue(), message.getValue()),
                        account);
            }
        }
    }

    private TextArea message() {
        TextArea message = new TextArea(getTranslation("accounts.message"));
        message.setMaxLength(AccountAdminService.MAX_MESSAGE);
        message.setWidthFull();
        return message;
    }

    /** AF-6: refused, with the way to a new game master (UC-033). */
    private void refuse(AccountDetails account) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(getTranslation("accounts.refuse.heading"));
        dialog.add(new Paragraph(getTranslation("accounts.refuse.text", account.username(), account.blockingGame())),
                new RouterLink(getTranslation("accounts.refuse.open", account.blockingGame()), GameAdminView.class,
                        GameAdminView.game(account.blockingGame())));
        dialog.getFooter().add(new Button(getTranslation("accounts.close"), e -> dialog.close()));
        dialog.addClassName("account-dialog");
        dialog.open();
    }

    private void confirm(String heading, String text, AccountAction action, TextArea message, TextField typed,
                         Supplier<AccountAdminService.Result> run, AccountDetails account) {
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle(heading);
        dialog.addClassName("account-dialog");
        Div form = new Div(new Paragraph(text));
        form.addClassName("create-game-form");
        if (typed != null) {
            form.add(typed);
        }
        if (message != null) {
            form.add(message);
        }
        dialog.add(form);
        Button ok = new Button(action.label());
        ok.addThemeVariants(ButtonVariant.PRIMARY);
        if (action == AccountAction.DELETE || action == AccountAction.DISABLE) {
            ok.addThemeVariants(ButtonVariant.ERROR);
        }
        if (typed != null) { // AF-5
            ok.setEnabled(false);
            typed.addValueChangeListener(e -> ok.setEnabled(account.username().equals(e.getValue().strip())));
        }
        ok.addClickListener(e -> {
            dialog.close();
            handle(run.get(), account);
        });
        dialog.getFooter().add(new Button(getTranslation("accounts.cancel"), e -> dialog.close()), ok);
        dialog.open();
    }

    private void handle(AccountAdminService.Result result, AccountDetails account) {
        switch (result) {
            case AccountAdminService.Result.Done done -> {
                Notification.show(done.message(), 5000, Notification.Position.BOTTOM_START)
                        .addThemeVariants(NotificationVariant.SUCCESS);
                if (done.gone()) {
                    getUI().ifPresent(ui -> ui.navigate(AccountsView.class));
                    return;
                }
            }
            case AccountAdminService.Result.Rejected rejected -> Notification
                    .show(rejected.message(), 5000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.ERROR);
            case AccountAdminService.Result.Changed changed -> Notification
                    .show(changed.message(), 5000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.ERROR);
        }
        service.details(account.id()).ifPresentOrElse(this::show,
                () -> getUI().ifPresent(ui -> ui.navigate(AccountsView.class)));
    }

    private static void fact(DescriptionList list, String term, String value) {
        list.add(new DescriptionList.Term(term), new DescriptionList.Description(value));
    }
}
