package com.nassoman.aoe.turns;

import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.turns.TurnOverview.EmpireOrders;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * Turn management for the game master (UC-020): the deadline, the game settings and who has
 * submitted. The admin sees it read-only (UC-011 BR-09).
 */
@Route(value = "games/:gameNumber(\\d+)/turn", autoLayout = false)
@PermitAll
public class TurnManagementView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    /** Text keys (UC-036). */
    static final String TIE_SAVED = "turns.tieSaved";
    static final String SAVED_DEADLINE = "turns.deadlineSaved";
    static final String SAVED_SETTINGS = "turns.settingsSaved";
    static final String TURN_CLOSED = "turns.closed";
    static final String EVALUATING = "turns.evaluating";
    static final String FAILED = "turns.failed";
    static final String ALL_IN = "turns.allIn";

    private final TurnManagementService service;
    private final AuthenticationContext authentication;
    private int gameNumber;
    private ZoneId zone;
    private String title;

    public TurnManagementView(TurnManagementService service, AuthenticationContext authentication) {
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
        Optional<TurnOverview> turn = number.flatMap(n -> service.overview(n, username(), authentication.hasRole("ADMIN")));
        if (turn.isEmpty()) {
            event.rerouteToError(NotFoundException.class); // BR-04, or no open turn
            return;
        }
        gameNumber = number.get();
        zone = BrowserTime.zone();
        show(turn.get());
    }

    @Override
    public String getPageTitle() {
        return title != null ? title : getTranslation("turns.pageTitle");
    }

    private void show(TurnOverview turn) {
        clearContent();
        title = getTranslation("turns.title", turn.turnNumber(), turn.gameNumber());
        H1 heading = new H1(getTranslation("turns.heading", turn.turnNumber()));
        Paragraph subtitle = new Paragraph(getTranslation("turns.subtitle", turn.gameNumber(), turn.gameName()));
        subtitle.addClassName("turn-report-subtitle");
        addContent(heading, subtitle);
        if (!turn.canChange()) {
            Paragraph note = new Paragraph(getTranslation(GameAdminView.READ_ONLY_NOTE));
            note.addClassName("game-read-only-note");
            addContent(note);
        }

        // Main Flow step 1, BR-05
        DescriptionList facts = new DescriptionList();
        facts.addClassName("game-facts");
        fact(facts, getTranslation("turns.fact.deadline"), BrowserTime.format(turn.deadline()));
        fact(facts, getTranslation("turns.fact.evaluationStarts"), getTranslation(
                turn.earlyStart() != null ? "turns.fact.startsEarly" : "turns.fact.startsAtDeadline",
                BrowserTime.format(turn.evaluationStart())));
        fact(facts, getTranslation("turns.fact.ordersSubmitted"),
                getTranslation("turns.fact.submittedOf", turn.submitted(), turn.active()));
        addContent(facts);
        status(turn).ifPresent(this::addContent);
        if (!turn.ties().isEmpty()) {
            addContent(new H2(getTranslation("turns.ties.heading")), ties(turn));
        }

        addContent(new H2(getTranslation("turns.empires.heading")), empires(turn));
        addContent(new H2(getTranslation("turns.deadline.heading")), deadlineForm(turn));
        addContent(new H2(getTranslation("turns.settings.heading")), settingsForm(turn));
        if (turn.lastEvaluation() != null) {
            addContent(lastEvaluation(turn.lastEvaluation()));
        }

        Div footer = new Div(new RouterLink(getTranslation("turns.backToGame"), GameAdminView.class,
                GameAdminView.game(gameNumber)), new Button(getTranslation("common.logOut"), e -> authentication.logout())); // UC-009 BR-03
        footer.addClassName("public-page-footer");
        addContent(footer);
    }

    /** UC-021: being evaluated, failed (AF-1), or all orders in (UC-020 AF-2 step 4). */
    private Optional<Div> status(TurnOverview turn) {
        Div box = new Div();
        box.addClassName("turn-evaluation");
        if (turn.evaluating()) {
            box.add(new Paragraph(getTranslation(EVALUATING)));
        } else if (turn.failed()) {
            box.addClassName("turn-evaluation-failed");
            box.add(new Paragraph(getTranslation(FAILED, withStop(turn.evaluationError()))));
            if (turn.canRetry()) {
                box.add(evaluateButton(getTranslation("turns.evaluateTurn"), turn));
            }
        } else if (turn.canEvaluateNow()) {
            box.add(new Paragraph(getTranslation(ALL_IN)), evaluateButton(getTranslation("turns.evaluateNow"), turn));
        } else {
            return Optional.empty();
        }
        return Optional.of(box);
    }

    private static String withStop(String message) {
        return message.endsWith(".") ? message : message + ".";
    }

    private Button evaluateButton(String label, TurnOverview turn) {
        Button button = new Button(label, e -> confirmEvaluation(label, turn));
        button.addThemeVariants(ButtonVariant.PRIMARY);
        return button;
    }

    /** UC-021 UI: the confirmation lists the empires that count as NMR. */
    private void confirmEvaluation(String label, TurnOverview turn) {
        Dialog dialog = new Dialog(getTranslation("turns.confirm.title", turn.turnNumber()));
        dialog.addClassName("turn-evaluate-dialog");
        List<EmpireOrders> missing = turn.missing();
        if (missing.isEmpty()) {
            dialog.add(new Paragraph(getTranslation("turns.confirm.allSubmitted")));
        } else {
            dialog.add(new Paragraph(getTranslation("turns.confirm.missing")));
            UnorderedList list = new UnorderedList();
            missing.forEach(m -> list.add(new ListItem(m.playerNumber() + " " + m.rulerName()
                    + (m.username().isEmpty() ? "" : " (" + m.username() + ")"))));
            dialog.add(list);
        }
        dialog.add(new Paragraph(getTranslation("turns.confirm.final")));
        Button start = new Button(label, e -> {
            dialog.close();
            evaluate();
        });
        start.addThemeVariants(ButtonVariant.PRIMARY);
        start.addClassName("turn-evaluate-confirm");
        dialog.getFooter().add(new Button(getTranslation("turns.cancel"), e -> dialog.close()), start);
        dialog.open();
    }

    private void evaluate() {
        Optional<TurnEvaluationService.Result> result = service.evaluate(gameNumber, username());
        switch (result.orElse(new TurnEvaluationService.Result.NotStarted())) {
            case TurnEvaluationService.Result.Evaluated done when done.ended() -> {
                notify(getTranslation("turns.evaluated.ended", done.turnNumber()), NotificationVariant.SUCCESS);
                getUI().ifPresent(ui -> ui.navigate(GameAdminView.class, GameAdminView.game(gameNumber)));
                return;
            }
            case TurnEvaluationService.Result.Evaluated done ->
                    notify(getTranslation("turns.evaluated", done.turnNumber()), NotificationVariant.SUCCESS);
            case TurnEvaluationService.Result.Failed failed ->
                    notify(getTranslation("turns.evaluationFailed", failed.message()), NotificationVariant.ERROR);
            case TurnEvaluationService.Result.NotStarted none -> notify(getTranslation(TURN_CLOSED), NotificationVariant.WARNING);
        }
        getUI().ifPresent(ui -> ui.refreshCurrentRoute(false));
    }

    /** UC-021 UI: the result of the latest evaluation. */
    private Div lastEvaluation(TurnOverview.LastEvaluation last) {
        Div section = new Div(new H2(getTranslation("turns.last.heading", last.turnNumber())));
        section.addClassName("turn-last-evaluation");
        DescriptionList facts = new DescriptionList();
        facts.addClassName("game-facts");
        fact(facts, getTranslation("turns.last.evaluated"), BrowserTime.format(last.evaluatedAt()));
        fact(facts, getTranslation("turns.last.combats"), String.valueOf(last.combats()));
        fact(facts, getTranslation("turns.last.conquests"), String.valueOf(last.conquests()));
        fact(facts, getTranslation("turns.last.revolts"), String.valueOf(last.revolts()));
        fact(facts, getTranslation("turns.last.shortages"), String.valueOf(last.shortages()));
        fact(facts, getTranslation("turns.last.nmr"), String.valueOf(last.nmr()));
        section.add(facts);
        if (!last.news().isEmpty()) {
            UnorderedList list = new UnorderedList();
            list.addClassName("turn-last-news");
            last.news().forEach(text -> list.add(new ListItem(text)));
            section.add(new Paragraph("Galactic Media"), list);
        }
        if (!last.neutral().isEmpty()) { // UC-027: launches and AF-1 warnings, for the GM only
            UnorderedList list = new UnorderedList();
            list.addClassName("turn-last-neutral");
            last.neutral().forEach(text -> {
                ListItem item = new ListItem(text);
                if (text.startsWith("Warning: ")) {
                    item.addClassName("turn-last-warning");
                }
                list.add(item);
            });
            section.add(new Paragraph(getTranslation("turns.last.neutral")), list); // the notes stay as the evaluation wrote them
        }
        return section;
    }

    private Grid<EmpireOrders> empires(TurnOverview turn) {
        Grid<EmpireOrders> grid = new Grid<>();
        grid.addColumn(EmpireOrders::playerNumber).setHeader(getTranslation("turns.col.number")).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(EmpireOrders::rulerName).setHeader(getTranslation("turns.col.ruler")).setFlexGrow(1);
        grid.addColumn(EmpireOrders::username).setHeader(getTranslation("turns.col.player")).setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(TurnManagementView::ordersCell).setHeader(getTranslation("turns.col.orders")).setAutoWidth(true).setFlexGrow(0);
        grid.setItems(turn.empires());
        grid.setAllRowsVisible(true);
        grid.addClassName("turn-empires");
        return grid;
    }

    /** The status, and below it when the orders came in, so the column stays narrow on phones. */
    private static Div ordersCell(EmpireOrders row) {
        Div cell = new Div(new Span(Texts.t(!row.active() ? "turns.orders.notPlaying" : switch (row.status()) {
            case NONE -> "turns.orders.none";
            case DRAFT -> "turns.orders.draft";
            case SUBMITTED -> "turns.orders.submitted";
        })));
        cell.addClassName("turn-orders");
        if (row.active() && row.status() == EmpireOrders.Status.SUBMITTED) {
            Span when = new Span(BrowserTime.format(row.submittedAt()));
            when.addClassName("turn-orders-time");
            cell.add(when);
        }
        return cell;
    }

    /** Main Flow steps 2–4, AF-1. */
    private Div deadlineForm(TurnOverview turn) {
        DateTimePicker picker = new DateTimePicker(getTranslation("turns.deadline.new"));
        picker.setValue(turn.deadline() == null ? null : LocalDateTime.ofInstant(turn.deadline(), zone));
        picker.setMin(LocalDateTime.now(zone));
        picker.setStep(Duration.ofMinutes(30));
        picker.setHelperText(getTranslation("turns.deadline.help", zone.getId()));
        picker.setReadOnly(!changeable(turn));
        Div form = new Div(picker);
        form.addClassName("setup-form");
        if (changeable(turn)) {
            Button save = new Button(getTranslation("turns.deadline.save"), e -> saveDeadline(picker, null));
            save.addThemeVariants(ButtonVariant.PRIMARY);
            Div actions = new Div(save);
            actions.addClassName("public-page-actions");
            form.add(actions);
        }
        return form;
    }

    private void saveDeadline(DateTimePicker picker, String reason) {
        picker.setInvalid(false);
        TurnChange result = service.changeDeadline(gameNumber, username(),
                picker.getValue() == null ? null : picker.getValue().atZone(zone).toInstant(), reason, zone);
        switch (result) {
            case TurnChange.ReasonNeeded needed -> askReason(picker);
            case TurnChange.Invalid invalid -> {
                picker.setErrorMessage(invalid.message());
                picker.setInvalid(true);
            }
            default -> handle(result, getTranslation(SAVED_DEADLINE));
        }
    }

    /** AF-1 step 1. */
    private void askReason(DateTimePicker picker) {
        Dialog dialog = new Dialog(getTranslation("turns.postpone.title"));
        dialog.addClassName("turn-reason-dialog");
        TextArea reason = new TextArea(getTranslation("turns.postpone.reason"));
        reason.setHelperText(getTranslation("turns.postpone.reasonHelp"));
        reason.setMaxLength(TurnManagementService.MAX_REASON_LENGTH);
        reason.setWidthFull();
        dialog.add(new Paragraph(getTranslation("turns.postpone.text",
                BrowserTime.format(picker.getValue().atZone(zone).toInstant()))), reason);
        Button postpone = new Button(getTranslation("turns.postpone.button"), e -> {
            if (reason.getValue().isBlank()) {
                reason.setErrorMessage(getTranslation("turns.postpone.reasonMissing"));
                reason.setInvalid(true);
                return;
            }
            dialog.close();
            saveDeadline(picker, reason.getValue());
        });
        postpone.addThemeVariants(ButtonVariant.PRIMARY);
        dialog.getFooter().add(new Button(getTranslation("turns.cancel"), e -> dialog.close()), postpone);
        dialog.open();
    }

    /** AF-3. */
    private Div settingsForm(TurnOverview turn) {
        IntegerField days = new IntegerField(getTranslation("turns.settings.days"));
        days.setMin(1);
        days.setMax(28);
        days.setValue(turn.turnIntervalDays());
        days.setSuffixComponent(new Span(getTranslation("turns.settings.daysSuffix")));
        days.setHelperText(getTranslation("turns.settings.daysHelp"));
        days.addClassName("setup-interval");
        Checkbox early = new Checkbox(getTranslation("turns.settings.early"), turn.earlyEvaluation());
        early.setHelperText(getTranslation("turns.settings.earlyHelp"));
        days.setReadOnly(!changeable(turn));
        early.setReadOnly(!changeable(turn));
        Div form = new Div(days, early);
        form.addClassName("setup-form");
        if (changeable(turn)) {
            Button save = new Button(getTranslation("turns.settings.save"), e -> {
                days.setInvalid(false);
                TurnChange result = service.changeSettings(gameNumber, username(), days.getValue(), early.getValue());
                if (result instanceof TurnChange.Invalid invalid) {
                    days.setErrorMessage(invalid.message());
                    days.setInvalid(true);
                } else {
                    handle(result, getTranslation(SAVED_SETTINGS));
                }
            });
            Div actions = new Div(save);
            actions.addClassName("public-page-actions");
            form.add(actions);
        }
        return form;
    }

    /** UC-019 BR-05: the GM breaks the tie; until then the official rule applies. */
    private Div ties(TurnOverview turn) {
        Div list = new Div();
        list.addClassName("turn-ties");
        list.add(new Paragraph(getTranslation("turns.ties.text")));
        for (TurnOverview.Tie tie : turn.ties()) {
            Div row = new Div(new Span(tie.question()));
            row.addClassName("turn-tie");
            if (changeable(turn)) {
                Button accept = new Button(getTranslation("turns.ties.accept"), e -> handle(
                        service.breakTie(gameNumber, username(), tie.voteId(), true), getTranslation(TIE_SAVED)));
                Button reject = new Button(getTranslation("turns.ties.keep"), e -> handle(
                        service.breakTie(gameNumber, username(), tie.voteId(), false), getTranslation(TIE_SAVED)));
                accept.setAriaLabel(getTranslation("turns.ties.acceptAria", tie.question()));
                reject.setAriaLabel(getTranslation("turns.ties.keepAria", tie.question()));
                Div buttons = new Div(accept, reject);
                buttons.addClassName("turn-tie-buttons");
                row.add(buttons);
            }
            list.add(row);
        }
        return list;
    }

    private void handle(TurnChange result, String saved) {
        switch (result) {
            case TurnChange.Saved ok -> notify(saved, NotificationVariant.SUCCESS);
            case TurnChange.TurnClosed closed -> notify(getTranslation(TURN_CLOSED), NotificationVariant.WARNING);
            case TurnChange.Invalid invalid -> notify(invalid.message(), NotificationVariant.ERROR);
            default -> { }
        }
        getUI().ifPresent(ui -> ui.refreshCurrentRoute(false));
    }

    private static void notify(String text, NotificationVariant variant) {
        Notification.show(text, 4000, Notification.Position.BOTTOM_START).addThemeVariants(variant);
    }

    private static boolean changeable(TurnOverview turn) {
        return turn.canChange() && !turn.evaluating();
    }

    private static void fact(DescriptionList list, String term, String value) {
        list.add(new DescriptionList.Term(term), new DescriptionList.Description(value));
    }

    private String username() {
        return authentication.getPrincipalName().orElse(null);
    }
}
