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

    /** Text keys (UC-036). */
    static final String INTRO = "media.intro";
    static final String EVALUATING = "media.evaluating";
    static final String NO_PRESS = "media.noPress";
    static final String NO_NAMES = "media.noNames";
    static final String NO_EDITORIALS = "media.noEditorials";

    private final GalacticMediaService service;
    private final AuthenticationContext authentication;
    private int gameNumber;
    private String title;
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
        return title != null ? title : getTranslation("media.pageTitle");
    }

    private void reload() {
        service.desk(gameNumber, username(), authentication.hasRole("ADMIN")).ifPresentOrElse(this::show,
                () -> getUI().ifPresent(ui -> ui.refreshCurrentRoute(false)));
    }

    private void show(MediaDesk desk) {
        clearContent();
        title = getTranslation("media.title", desk.gameNumber());
        Paragraph subtitle = new Paragraph(getTranslation("media.subtitle", desk.gameNumber(), desk.gameName(), desk.turnNumber()));
        subtitle.addClassName("turn-report-subtitle");
        addContent(new H1("Galactic Media"), subtitle);
        if (desk.evaluating()) {
            addContent(note(getTranslation(EVALUATING)));
        } else if (!desk.canChange()) {
            addContent(note(getTranslation(GameAdminView.READ_ONLY_NOTE)));
        }
        addContent(new Paragraph(getTranslation(INTRO, desk.turnNumber())));

        addContent(new H2(getTranslation("media.editorials")));
        if (desk.canChange()) {
            addContent(composer(desk));
        }
        addContent(editorials(desk));
        addContent(new H2(getTranslation("media.pressHeading", desk.press().size())), press(desk));
        addContent(new H2(getTranslation("media.namesHeading", desk.names().size())), names(desk));
        addContent(new H2(getTranslation("media.publishedHeading", desk.reportTurn())), published(desk));

        Div links = new Div(new RouterLink(getTranslation("media.backToGame"), GameAdminView.class, GameAdminView.game(gameNumber)),
                new RouterLink(getTranslation("media.manageTurn"), TurnManagementView.class, TurnManagementView.game(gameNumber)));
        links.addClassName("media-footer-links");
        Div footer = new Div(links, new Button(getTranslation("common.logOut"), e -> authentication.logout()));
        footer.addClassName("public-page-footer");
        addContent(footer);
    }

    /** Main Flow step 2, BR-02. */
    private Component composer(MediaDesk desk) {
        Select<MediaDesk.Recipient> to = new Select<>();
        to.setLabel(getTranslation("media.to"));
        to.setItems(desk.recipients());
        to.setItemLabelGenerator(r -> r == null ? getTranslation(GalacticMediaService.ALL_EMPIRES) : r.label());
        to.setEmptySelectionAllowed(true);
        to.setEmptySelectionCaption(getTranslation(GalacticMediaService.ALL_EMPIRES));
        to.addClassName("media-recipient");
        editorial = new TextArea(getTranslation("media.editorial"));
        editorial.setMaxLength(GalacticMediaService.MAX_EDITORIAL);
        editorial.setValueChangeMode(ValueChangeMode.EAGER);
        editorial.setHelperText("0 / " + GalacticMediaService.MAX_EDITORIAL);
        editorial.addValueChangeListener(e -> editorial.setHelperText(e.getValue().length() + " / " + GalacticMediaService.MAX_EDITORIAL));
        editorial.addClassName("media-editorial");
        Button save = new Button(getTranslation("media.saveEditorial"), e -> {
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
            list.add(empty(getTranslation(NO_EDITORIALS)));
        }
        for (MediaDesk.Editorial item : desk.editorials()) {
            Div card = card(head(new Span(getTranslation("media.toRecipient", item.to())), badge(getTranslation("media.queued"), false)),
                    body(item.body()));
            if (desk.canChange()) {
                Button remove = new Button(getTranslation("media.remove"), e -> handle(service.removeEditorial(gameNumber, username(), item.id())));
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
            list.add(empty(getTranslation(NO_PRESS)));
        }
        for (MediaDesk.Press item : desk.press()) {
            Span author = new Span(item.author());
            author.addClassName("media-author");
            Span signature = new Span(item.signature().isEmpty() ? getTranslation("media.unsigned")
                    : getTranslation("media.signed", item.signature()));
            signature.addClassName("media-meta");
            Div card = card(head(new Div(author, signature), badge(getTranslation(item.rejected() ? "media.rejected" : "media.queued"),
                    item.rejected())), body(item.body()));
            card.addClassName("media-press");
            if (item.rejected()) {
                Paragraph reason = new Paragraph(getTranslation("media.reason", item.reason()));
                reason.addClassName("media-reason");
                card.add(reason);
            }
            if (desk.canChange()) {
                Button action = item.rejected()
                        ? new Button(getTranslation("media.acceptAgain"), e -> handle(service.restorePress(gameNumber, username(), item.id())))
                        : new Button(getTranslation("media.rejectEllipsis"), e -> rejectPress(item));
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
        Dialog dialog = new Dialog(getTranslation("media.rejectDialog.title", item.playerNumber()));
        dialog.addClassName("media-reject-dialog");
        TextField reason = new TextField(getTranslation("media.rejectDialog.reason"));
        reason.setHelperText(getTranslation("media.rejectDialog.help"));
        reason.setMaxLength(GalacticMediaService.MAX_REASON);
        reason.setWidthFull();
        dialog.add(reason);
        Button reject = new Button(getTranslation("media.reject"), e -> {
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
        dialog.getFooter().add(new Button(getTranslation("media.cancel"), e -> dialog.close()), reject);
        dialog.open();
        reason.focus();
    }

    /** Step 4, AF-2: no reason needed. */
    private Component names(MediaDesk desk) {
        Div list = list();
        if (desk.names().isEmpty()) {
            list.add(empty(getTranslation(NO_NAMES)));
        }
        for (MediaDesk.Name name : desk.names()) {
            Span who = new Span(getTranslation("media.recipient", name.playerNumber(), name.ruler()));
            who.addClassName("media-meta");
            Span change = new Span(name.what() + ": " + name.oldName() + " → " + name.newName());
            change.addClassName("media-name-change");
            Div row = new Div(new Div(change, who), badge(getTranslation(name.rejected() ? "media.rejected" : "media.queued"), name.rejected()));
            row.addClassName("media-name");
            if (desk.canChange()) {
                Button action = new Button(getTranslation(name.rejected() ? "media.acceptAgain" : "media.reject"),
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
            list.add(empty(getTranslation("media.nothingPublished")));
        }
        for (MediaDesk.Published item : desk.published()) {
            Span category = new Span(item.category());
            category.addClassName("media-category");
            Span source = new Span(item.to().equals(getTranslation(GalacticMediaService.ALL_EMPIRES)) ? item.source()
                    : getTranslation("media.sourceTo", item.source(), item.to()));
            source.addClassName("media-meta");
            Div row = new Div(new Div(category, source), body(item.body()));
            row.addClassName("media-published");
            if (item.system() && desk.canChange()) {
                Button comment = new Button(getTranslation("media.comment"), e -> comment(item.body()));
                comment.addThemeVariants(ButtonVariant.TERTIARY);
                row.add(actions(comment));
            }
            list.add(row);
        }
        return list;
    }

    private void comment(String text) {
        String quote = text.length() > 60 ? text.substring(0, 57) + "…" : text;
        editorial.setValue(getTranslation("media.commentOn", quote));
        editorial.focus();
        editorial.scrollIntoView();
    }

    private void handle(MediaResult result) {
        switch (result) {
            case MediaResult.Done done -> Notification.show(done.message(), 4000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.SUCCESS);
            case MediaResult.Rejected rejected -> Notification.show(rejected.message(), 6000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.ERROR);
            case MediaResult.NotFound ignored -> Notification.show(getTranslation("media.noLongerChangeable"), 6000,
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
