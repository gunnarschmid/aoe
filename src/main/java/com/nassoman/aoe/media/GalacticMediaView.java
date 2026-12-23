package com.nassoman.aoe.media;

import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.ui.PublicPage;
import com.nassoman.aoe.turns.TurnManagementView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.select.Select;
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
import jakarta.annotation.security.PermitAll;

import java.util.Optional;

/**
 * UC-025: the game master's Galactic Media editor for the open turn. The admin sees it
 * read-only (UC-011 BR-09).
 */
@Route(value = "games/:gameNumber(\\d+)/media", autoLayout = false)
@PermitAll
public class GalacticMediaView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    static final String INTRO = "Everything queued here is published with the report of turn %d, unless you reject it.";
    static final String EVALUATING = "The turn is being evaluated; the Galactic Media can no longer be changed.";
    static final String NO_PRESS = "No player has written press for this turn yet.";
    static final String NO_NAMES = "No new names have been ordered for this turn yet.";
    static final String NO_EDITORIALS = "No editorials yet.";

    private final GalacticMediaService service;
    private final AuthenticationContext authentication;
    private int gameNumber;
    private String title = "Galactic Media | Ashes of Empire";
    private TextArea editorial;

    public GalacticMediaView(GalacticMediaService service, AuthenticationContext authentication) {
        this.service = service;
        this.authentication = authentication;
        useWideColumn();
    }

    public static RouteParameters game(int gameNumber) {
        return new RouteParameters("gameNumber", String.valueOf(gameNumber));
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<Integer> number = event.getRouteParameters().getInteger("gameNumber");
        Optional<MediaDesk> desk = number.flatMap(n -> service.desk(n, username(), authentication.hasRole("ADMIN")));
        if (desk.isEmpty()) {
            event.rerouteToError(NotFoundException.class);
            return;
        }
        gameNumber = number.get();
        show(desk.get());
    }

    @Override
    public String getPageTitle() {
        return title;
    }

    private void reload() {
        service.desk(gameNumber, username(), authentication.hasRole("ADMIN")).ifPresentOrElse(this::show,
                () -> getUI().ifPresent(ui -> ui.refreshCurrentRoute(false)));
    }

    private void show(MediaDesk desk) {
        clearContent();
        title = "Galactic Media · Game " + desk.gameNumber() + " | Ashes of Empire";
        Paragraph subtitle = new Paragraph("Game " + desk.gameNumber() + ": " + desk.gameName() + " · turn " + desk.turnNumber());
        subtitle.addClassName("turn-report-subtitle");
        addContent(new H1("Galactic Media"), subtitle);
        if (desk.evaluating()) {
            addContent(note(EVALUATING));
        } else if (!desk.canChange()) {
            addContent(note(GameAdminView.READ_ONLY_NOTE));
        }
        addContent(new Paragraph(INTRO.formatted(desk.turnNumber())));

        addContent(new H2("Editorials"));
        if (desk.canChange()) {
            addContent(composer(desk));
        }
        addContent(editorials(desk));
        addContent(new H2("Player press (" + desk.press().size() + ")"), press(desk));
        addContent(new H2("New names (" + desk.names().size() + ")"), names(desk));
        addContent(new H2("Published with the report of turn " + desk.reportTurn()), published(desk));

        Div links = new Div(new RouterLink("Back to the game", GameAdminView.class, GameAdminView.game(gameNumber)),
                new RouterLink("Manage turn", TurnManagementView.class, TurnManagementView.game(gameNumber)));
        links.addClassName("media-footer-links");
        Div footer = new Div(links, new Button("Log out", e -> authentication.logout()));
        footer.addClassName("public-page-footer");
        addContent(footer);
    }

    /** Main Flow step 2, BR-02. */
    private Component composer(MediaDesk desk) {
        Select<MediaDesk.Recipient> to = new Select<>();
        to.setLabel("To");
        to.setItems(desk.recipients());
        to.setItemLabelGenerator(r -> r == null ? GalacticMediaService.ALL_EMPIRES : r.label());
        to.setEmptySelectionAllowed(true);
        to.setEmptySelectionCaption(GalacticMediaService.ALL_EMPIRES);
        to.addClassName("media-recipient");
        editorial = new TextArea("Editorial");
        editorial.setMaxLength(GalacticMediaService.MAX_EDITORIAL);
        editorial.setValueChangeMode(ValueChangeMode.EAGER);
        editorial.setHelperText("0 / " + GalacticMediaService.MAX_EDITORIAL);
        editorial.addValueChangeListener(e -> editorial.setHelperText(e.getValue().length() + " / " + GalacticMediaService.MAX_EDITORIAL));
        editorial.addClassName("media-editorial");
        Button save = new Button("Save editorial", e -> {
            MediaResult result = service.writeEditorial(gameNumber, username(),
                    to.getValue() == null ? null : to.getValue().playerNumber(), editorial.getValue());
            if (result instanceof MediaResult.Rejected rejected) {
                editorial.setErrorMessage(rejected.message());
                editorial.setInvalid(true);
            } else {
                handle(result);
            }
        });
        save.addThemeVariants(ButtonVariant.PRIMARY);
        Div form = new Div(to, editorial, save);
        form.addClassName("media-composer");
        return form;
    }

    private Component editorials(MediaDesk desk) {
        Div list = list();
        if (desk.editorials().isEmpty()) {
            list.add(empty(NO_EDITORIALS));
        }
        for (MediaDesk.Editorial item : desk.editorials()) {
            Div card = card(head(new Span("To " + item.to()), badge("Queued", false)), body(item.body()));
            if (desk.canChange()) {
                Button remove = new Button("Remove", e -> handle(service.removeEditorial(gameNumber, username(), item.id())));
                remove.addThemeVariants(ButtonVariant.TERTIARY);
                card.add(actions(remove));
            }
            list.add(card);
        }
        return list;
    }

    /** Step 4, AF-1; BR-03: the author is shown to the GM only. */
    private Component press(MediaDesk desk) {
        Div list = list();
        if (desk.press().isEmpty()) {
            list.add(empty(NO_PRESS));
        }
        for (MediaDesk.Press item : desk.press()) {
            Span author = new Span(item.author());
            author.addClassName("media-author");
            Span signature = new Span(item.signature().isEmpty() ? "unsigned, shown as Anonymous"
                    : "signed \"" + item.signature() + "\"");
            signature.addClassName("media-meta");
            Div card = card(head(new Div(author, signature), badge(item.rejected() ? "Rejected" : "Queued", item.rejected())),
                    body(item.body()));
            card.addClassName("media-press");
            if (item.rejected()) {
                Paragraph reason = new Paragraph("Reason: " + item.reason());
                reason.addClassName("media-reason");
                card.add(reason);
            }
            if (desk.canChange()) {
                Button action = item.rejected()
                        ? new Button("Accept again", e -> handle(service.restorePress(gameNumber, username(), item.id())))
                        : new Button("Reject…", e -> rejectPress(item));
                action.addThemeVariants(ButtonVariant.TERTIARY);
                if (!item.rejected()) {
                    action.addThemeVariants(ButtonVariant.ERROR);
                }
                card.add(actions(action));
            }
            list.add(card);
        }
        return list;
    }

    private void rejectPress(MediaDesk.Press item) {
        Dialog dialog = new Dialog("Reject the press of player " + item.playerNumber() + "?");
        dialog.addClassName("media-reject-dialog");
        TextField reason = new TextField("Reason");
        reason.setHelperText("The author sees it by email and on the order sheet. The other players see nothing.");
        reason.setMaxLength(GalacticMediaService.MAX_REASON);
        reason.setWidthFull();
        dialog.add(reason);
        Button reject = new Button("Reject", e -> {
            MediaResult result = service.rejectPress(gameNumber, username(), item.id(), reason.getValue());
            if (result instanceof MediaResult.Rejected rejected) {
                reason.setErrorMessage(rejected.message());
                reason.setInvalid(true);
                return;
            }
            dialog.close();
            handle(result);
        });
        reject.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);
        dialog.getFooter().add(new Button("Cancel", e -> dialog.close()), reject);
        dialog.open();
        reason.focus();
    }

    /** Step 4, AF-2: no reason needed. */
    private Component names(MediaDesk desk) {
        Div list = list();
        if (desk.names().isEmpty()) {
            list.add(empty(NO_NAMES));
        }
        for (MediaDesk.Name name : desk.names()) {
            Span who = new Span("Player " + name.playerNumber() + " · " + name.ruler());
            who.addClassName("media-meta");
            Span change = new Span(name.what() + ": " + name.oldName() + " → " + name.newName());
            change.addClassName("media-name-change");
            Div row = new Div(new Div(change, who), badge(name.rejected() ? "Rejected" : "Queued", name.rejected()));
            row.addClassName("media-name");
            if (desk.canChange()) {
                Button action = new Button(name.rejected() ? "Accept again" : "Reject",
                        e -> handle(service.rejectName(gameNumber, username(), name.id(), !name.rejected())));
                action.addThemeVariants(ButtonVariant.TERTIARY);
                if (!name.rejected()) {
                    action.addThemeVariants(ButtonVariant.ERROR);
                }
                row.add(action);
            }
            list.add(row);
        }
        return list;
    }

    /** BR-01: system news stay; the GM can only comment on them in an editorial. */
    private Component published(MediaDesk desk) {
        Div list = list();
        if (desk.published().isEmpty()) {
            list.add(empty("Nothing was published."));
        }
        for (MediaDesk.Published item : desk.published()) {
            Span category = new Span(item.category());
            category.addClassName("media-category");
            Span source = new Span(item.source() + (item.to().equals(GalacticMediaService.ALL_EMPIRES) ? "" : " · to " + item.to()));
            source.addClassName("media-meta");
            Div row = new Div(new Div(category, source), body(item.body()));
            row.addClassName("media-published");
            if (item.system() && desk.canChange()) {
                Button comment = new Button("Comment", e -> comment(item.body()));
                comment.addThemeVariants(ButtonVariant.TERTIARY);
                row.add(actions(comment));
            }
            list.add(row);
        }
        return list;
    }

    private void comment(String text) {
        String quote = text.length() > 60 ? text.substring(0, 57) + "…" : text;
        editorial.setValue("On \"" + quote + "\": ");
        editorial.focus();
        editorial.scrollIntoView();
    }

    private void handle(MediaResult result) {
        switch (result) {
            case MediaResult.Done done -> Notification.show(done.message(), 4000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.SUCCESS);
            case MediaResult.Rejected rejected -> Notification.show(rejected.message(), 6000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.ERROR);
            case MediaResult.NotFound ignored -> Notification.show("This can no longer be changed.", 6000,
                    Notification.Position.BOTTOM_START).addThemeVariants(NotificationVariant.ERROR);
        }
        reload();
    }

    private static Div list() {
        Div list = new Div();
        list.addClassName("media-list");
        return list;
    }

    private static Div card(Component... parts) {
        Div card = new Div(parts);
        card.addClassName("media-card");
        return card;
    }

    private static Div head(Component left, Component right) {
        Div head = new Div(left, right);
        head.addClassName("media-head");
        return head;
    }

    private static Paragraph body(String text) {
        Paragraph body = new Paragraph(text);
        body.addClassName("media-body");
        return body;
    }

    private static Div actions(Component... buttons) {
        Div actions = new Div(buttons);
        actions.addClassName("media-actions");
        return actions;
    }

    private static Span badge(String text, boolean rejected) {
        Span badge = new Span(text);
        badge.addClassName("media-badge");
        if (rejected) {
            badge.addClassName("media-badge-rejected");
        }
        return badge;
    }

    private static Paragraph empty(String text) {
        Paragraph p = new Paragraph(text);
        p.addClassName("media-empty");
        return p;
    }

    private static Paragraph note(String text) {
        Paragraph note = new Paragraph(text);
        note.addClassName("game-read-only-note");
        return note;
    }

    private String username() {
        return authentication.getPrincipalName().orElse(null);
    }
}
