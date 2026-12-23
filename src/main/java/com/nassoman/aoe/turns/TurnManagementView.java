package com.nassoman.aoe.turns;

import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.games.GameAdminView;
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

    static final String TIE_SAVED = "Decided. The Galactic Media announces it.";
    static final String SAVED_DEADLINE = "Deadline saved. Players see it at once.";
    static final String SAVED_SETTINGS = "Settings saved.";
    static final String TURN_CLOSED = "The turn is no longer open.";
    static final String EVALUATING = "The turn is being evaluated.";
    static final String FAILED = "The evaluation failed and was rolled back: %s The order sheets stay locked, "
            + "and it is not started again by itself.";
    static final String ALL_IN = "All orders are in. You can evaluate the turn now.";

    private final TurnManagementService service;
    private final AuthenticationContext authentication;
    private int gameNumber;
    private ZoneId zone;
    private String title = "Turn management | Ashes of Empire";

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
        return title;
    }

    private void show(TurnOverview turn) {
        clearContent();
        title = "Turn " + turn.turnNumber() + " · Game " + turn.gameNumber() + " | Ashes of Empire";
        H1 heading = new H1("Turn " + turn.turnNumber());
        Paragraph subtitle = new Paragraph("Game " + turn.gameNumber() + ": " + turn.gameName());
        subtitle.addClassName("turn-report-subtitle");
        addContent(heading, subtitle);
        if (!turn.canChange()) {
            Paragraph note = new Paragraph(GameAdminView.READ_ONLY_NOTE);
            note.addClassName("game-read-only-note");
            addContent(note);
        }

        // Main Flow step 1, BR-05
        DescriptionList facts = new DescriptionList();
        facts.addClassName("game-facts");
        fact(facts, "Deadline", BrowserTime.format(turn.deadline()));
        fact(facts, "Evaluation starts", BrowserTime.format(turn.evaluationStart())
                + (turn.earlyStart() != null ? " (early: all orders are in)" : " (at the deadline)"));
        fact(facts, "Orders submitted", turn.submitted() + " of " + turn.active());
        addContent(facts);
        status(turn).ifPresent(this::addContent);
        if (!turn.ties().isEmpty()) {
            addContent(new H2("Tied rule questions"), ties(turn));
        }

        addContent(new H2("Empires"), empires(turn));
        addContent(new H2("Deadline"), deadlineForm(turn));
        addContent(new H2("Game settings"), settingsForm(turn));
        if (turn.lastEvaluation() != null) {
            addContent(lastEvaluation(turn.lastEvaluation()));
        }

        Div footer = new Div(new RouterLink("Back to the game", GameAdminView.class, GameAdminView.game(gameNumber)),
                new Button("Log out", e -> authentication.logout())); // UC-009 BR-03
        footer.addClassName("public-page-footer");
        addContent(footer);
    }

    /** UC-021: being evaluated, failed (AF-1), or all orders in (UC-020 AF-2 step 4). */
    private Optional<Div> status(TurnOverview turn) {
        Div box = new Div();
        box.addClassName("turn-evaluation");
        if (turn.evaluating()) {
            box.add(new Paragraph(EVALUATING));
        } else if (turn.failed()) {
            box.addClassName("turn-evaluation-failed");
            box.add(new Paragraph(FAILED.formatted(withStop(turn.evaluationError()))));
            if (turn.canRetry()) {
                box.add(evaluateButton("Evaluate turn", turn));
            }
        } else if (turn.canEvaluateNow()) {
            box.add(new Paragraph(ALL_IN), evaluateButton("Evaluate now", turn));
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
        Dialog dialog = new Dialog("Evaluate turn " + turn.turnNumber() + "?");
        dialog.addClassName("turn-evaluate-dialog");
        List<EmpireOrders> missing = turn.missing();
        if (missing.isEmpty()) {
            dialog.add(new Paragraph("All empires have submitted their orders."));
        } else {
            dialog.add(new Paragraph("These empires have not submitted and count as NMR (no moves received):"));
            UnorderedList list = new UnorderedList();
            missing.forEach(m -> list.add(new ListItem(m.playerNumber() + " " + m.rulerName()
                    + (m.username().isEmpty() ? "" : " (" + m.username() + ")"))));
            dialog.add(list);
        }
        dialog.add(new Paragraph("The evaluation cannot be undone. Every player gets the new report by email."));
        Button start = new Button(label, e -> {
            dialog.close();
            evaluate();
        });
        start.addThemeVariants(ButtonVariant.PRIMARY);
        start.addClassName("turn-evaluate-confirm");
        dialog.getFooter().add(new Button("Cancel", e -> dialog.close()), start);
        dialog.open();
    }

    private void evaluate() {
        Optional<TurnEvaluationService.Result> result = service.evaluate(gameNumber, username());
        switch (result.orElse(new TurnEvaluationService.Result.NotStarted())) {
            case TurnEvaluationService.Result.Evaluated done when done.ended() -> {
                notify("Turn " + done.turnNumber() + " evaluated. The game has ended.", NotificationVariant.SUCCESS);
                getUI().ifPresent(ui -> ui.navigate(GameAdminView.class, GameAdminView.game(gameNumber)));
                return;
            }
            case TurnEvaluationService.Result.Evaluated done ->
                    notify("Turn " + done.turnNumber() + " evaluated. The players have been told.", NotificationVariant.SUCCESS);
            case TurnEvaluationService.Result.Failed failed ->
                    notify("The evaluation failed: " + failed.message(), NotificationVariant.ERROR);
            case TurnEvaluationService.Result.NotStarted none -> notify(TURN_CLOSED, NotificationVariant.WARNING);
        }
        getUI().ifPresent(ui -> ui.refreshCurrentRoute(false));
    }

    /** UC-021 UI: the result of the latest evaluation. */
    private Div lastEvaluation(TurnOverview.LastEvaluation last) {
        Div section = new Div(new H2("Last evaluation: turn " + last.turnNumber()));
        section.addClassName("turn-last-evaluation");
        DescriptionList facts = new DescriptionList();
        facts.addClassName("game-facts");
        fact(facts, "Evaluated", BrowserTime.format(last.evaluatedAt()));
        fact(facts, "Combats", String.valueOf(last.combats()));
        fact(facts, "Conquests", String.valueOf(last.conquests()));
        fact(facts, "Revolts", String.valueOf(last.revolts()));
        fact(facts, "Shortages", String.valueOf(last.shortages()));
        fact(facts, "No moves received", String.valueOf(last.nmr()));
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
            section.add(new Paragraph("Neutral planets"), list);
        }
        return section;
    }

    private Grid<EmpireOrders> empires(TurnOverview turn) {
        Grid<EmpireOrders> grid = new Grid<>();
        grid.addColumn(EmpireOrders::playerNumber).setHeader("No.").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(EmpireOrders::rulerName).setHeader("Ruler").setFlexGrow(1);
        grid.addColumn(EmpireOrders::username).setHeader("Player").setAutoWidth(true).setFlexGrow(0);
        grid.addComponentColumn(TurnManagementView::ordersCell).setHeader("Orders").setAutoWidth(true).setFlexGrow(0);
        grid.setItems(turn.empires());
        grid.setAllRowsVisible(true);
        grid.addClassName("turn-empires");
        return grid;
    }

    /** The status, and below it when the orders came in, so the column stays narrow on phones. */
    private static Div ordersCell(EmpireOrders row) {
        Div cell = new Div(new Span(!row.active() ? "Not playing" : switch (row.status()) {
            case NONE -> "None yet";
            case DRAFT -> "Draft";
            case SUBMITTED -> "Submitted";
        }));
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
        DateTimePicker picker = new DateTimePicker("New deadline");
        picker.setValue(turn.deadline() == null ? null : LocalDateTime.ofInstant(turn.deadline(), zone));
        picker.setMin(LocalDateTime.now(zone));
        picker.setStep(Duration.ofMinutes(30));
        picker.setHelperText("Your time zone: " + zone.getId() + ". A later deadline is announced in the Galactic Media.");
        picker.setReadOnly(!changeable(turn));
        Div form = new Div(picker);
        form.addClassName("setup-form");
        if (changeable(turn)) {
            Button save = new Button("Save deadline", e -> saveDeadline(picker, null));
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
            default -> handle(result, SAVED_DEADLINE);
        }
    }

    /** AF-1 step 1. */
    private void askReason(DateTimePicker picker) {
        Dialog dialog = new Dialog("Postpone the deadline?");
        dialog.addClassName("turn-reason-dialog");
        TextArea reason = new TextArea("Reason");
        reason.setHelperText("Shown to all players in the Galactic Media. Postponing is meant for emergencies.");
        reason.setMaxLength(TurnManagementService.MAX_REASON_LENGTH);
        reason.setWidthFull();
        dialog.add(new Paragraph("The new deadline is " + BrowserTime.format(picker.getValue().atZone(zone).toInstant())
                + ". All players are told about it."), reason);
        Button postpone = new Button("Postpone", e -> {
            if (reason.getValue().isBlank()) {
                reason.setErrorMessage("Enter a reason.");
                reason.setInvalid(true);
                return;
            }
            dialog.close();
            saveDeadline(picker, reason.getValue());
        });
        postpone.addThemeVariants(ButtonVariant.PRIMARY);
        dialog.getFooter().add(new Button("Cancel", e -> dialog.close()), postpone);
        dialog.open();
    }

    /** AF-3. */
    private Div settingsForm(TurnOverview turn) {
        IntegerField days = new IntegerField("Days between turns");
        days.setMin(1);
        days.setMax(28);
        days.setValue(turn.turnIntervalDays());
        days.setSuffixComponent(new Span("days"));
        days.setHelperText("1–28. Applies from the next turn on; the current deadline stays.");
        days.addClassName("setup-interval");
        Checkbox early = new Checkbox("Evaluate early when all orders are in", turn.earlyEvaluation());
        early.setHelperText("One hour after the last change, if all players have submitted.");
        days.setReadOnly(!changeable(turn));
        early.setReadOnly(!changeable(turn));
        Div form = new Div(days, early);
        form.addClassName("setup-form");
        if (changeable(turn)) {
            Button save = new Button("Save settings", e -> {
                days.setInvalid(false);
                TurnChange result = service.changeSettings(gameNumber, username(), days.getValue(), early.getValue());
                if (result instanceof TurnChange.Invalid invalid) {
                    days.setErrorMessage(invalid.message());
                    days.setInvalid(true);
                } else {
                    handle(result, SAVED_SETTINGS);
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
        list.add(new Paragraph("The players' votes were tied. Until you decide, the official rule applies."));
        for (TurnOverview.Tie tie : turn.ties()) {
            Div row = new Div(new Span(tie.question()));
            row.addClassName("turn-tie");
            if (changeable(turn)) {
                Button accept = new Button("Accept rule", e -> handle(
                        service.breakTie(gameNumber, username(), tie.voteId(), true), TIE_SAVED));
                Button reject = new Button("Keep official rule", e -> handle(
                        service.breakTie(gameNumber, username(), tie.voteId(), false), TIE_SAVED));
                accept.setAriaLabel("Accept rule: " + tie.question());
                reject.setAriaLabel("Keep official rule: " + tie.question());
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
            case TurnChange.TurnClosed closed -> notify(TURN_CLOSED, NotificationVariant.WARNING);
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
