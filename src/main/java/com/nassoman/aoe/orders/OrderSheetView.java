package com.nassoman.aoe.orders;

import com.nassoman.aoe.seats.SeatService;
import com.nassoman.aoe.seats.SeatResult;
import com.nassoman.aoe.model.orders.PoliticalPointsAction;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.vote.VoteType;
import com.nassoman.aoe.report.TurnReportView;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;
import org.springframework.dao.DataAccessException;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The order sheet of the current turn (UC-006): a summary of all sections with their
 * warnings and errors, the status banner, submitting and withdrawing. Sections other use
 * cases have not built yet say so in the summary; the Votes section is UC-019.
 */
@Route(value = "games/:gameNumber(\\d+)/orders", autoLayout = false)
@PermitAll
public class OrderSheetView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    /** Text keys (UC-036); {0} is the turn number. */
    public static final String LOCKED = "orders.sheet.locked";
    /** {0} is the deadline. */
    public static final String SUBMITTED = "orders.sheet.submittedNote";
    public static final String UPDATED = "orders.sheet.updated";
    public static final String AUTOSAVE = "orders.sheet.autosave";
    public static final String WITHDRAWN = "orders.sheet.withdrawn";
    public static final String SAVE_FAILED = "orders.sheet.saveFailed";
    public static final String HAS_ERRORS = "orders.sheet.hasErrors";
    public static final String NOT_AVAILABLE = "orders.sheet.notAvailable";
    static final String LEAVE_TEXT = "orders.sheet.leaveText";
    /** UC-020 AF-2; {0} is the time of the early evaluation. */
    public static final String EARLY = "orders.sheet.early";

    private final OrderSheetService service;
    private final SeatService seats;
    private final AuthenticationContext authentication;
    private final Div banner = new Div();
    private final Div summary = new Div();
    private TabSheet tabs;
    private ProductionSection production;
    private FlightSection flights;
    private CargoSection cargo;
    private DiplomacySection diplomacy;
    private SpecialSection special;
    private PressSection press;
    private final Div voteSection = new Div();
    /** What the Votes tab was built from; it is rebuilt only when the votes or requests change. */
    private Object shownVotes;
    private final Map<OrderSection, Tab> sectionTabs = new EnumMap<>(OrderSection.class);
    private int gameNumber;
    private String title;

    public OrderSheetView(OrderSheetService service, SeatService seats, AuthenticationContext authentication) {
        this.service = service;
        this.seats = seats;
        this.authentication = authentication;
        useWideColumn();
        addClassName("turn-report-page");
        banner.addClassName("order-status");
        summary.addClassName("order-summary");
    }

    public static RouteParameters of(int gameNumber) {
        return new RouteParameters("gameNumber", String.valueOf(gameNumber));
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<OrderSheetState> state = event.getRouteParameters().getInteger("gameNumber")
                .flatMap(n -> service.state(n, username()));
        if (state.isEmpty()) {
            event.rerouteToError(NotFoundException.class); // AF-5: nothing about the game is revealed
            return;
        }
        show(state.get());
    }

    @Override
    public String getPageTitle() {
        return title == null ? getTranslation("orders.sheet.pageTitle") : title;
    }

    private void show(OrderSheetState state) {
        clearContent();
        gameNumber = state.gameNumber();
        title = getTranslation("orders.sheet.title", state.turnNumber(), state.gameNumber());

        H1 heading = new H1(getTranslation("orders.sheet.heading", state.turnNumber()));
        Paragraph subtitle = new Paragraph(getTranslation("orders.sheet.subtitle", state.gameNumber(), state.gameName(),
                state.rulerName(), state.playerNumber()));
        subtitle.addClassName("turn-report-subtitle");
        Div header = new Div(heading, subtitle);
        header.addClassName("turn-report-header");
        addContent(header, banner);

        tabs = new TabSheet(); // the view may be reused for another game
        tabs.addClassName("turn-report-tabs");
        sectionTabs.clear();
        tabs.add(getTranslation("orders.sheet.summary"), summary);
        production = new ProductionSection(state.production(), state.editable(), (planet, amounts) ->
                act(() -> service.saveProduction(gameNumber, username(), planet, amounts)));
        sectionTabs.put(OrderSection.PRODUCTION, tabs.add(OrderSection.PRODUCTION.label(), production));
        flights = new FlightSection(state.flights(), state.turnNumber(), state.editable(),
                flight -> act(() -> service.addFlight(gameNumber, username(), flight.origin(), flight.destination(),
                        flight.fighters(), flight.transporters())),
                id -> act(() -> service.removeFlight(gameNumber, username(), id)));
        sectionTabs.put(OrderSection.FLIGHTS, tabs.add(OrderSection.FLIGHTS.label(), flights));
        cargo = new CargoSection(state.cargo(), state.editable(),
                order -> act(() -> service.addCargo(gameNumber, username(), order.origin(), order.cargoType(),
                        order.ships(), order.destination())),
                id -> act(() -> service.removeCargo(gameNumber, username(), id)));
        sectionTabs.put(OrderSection.CARGO, tabs.add(OrderSection.CARGO.label(), cargo));
        diplomacy = new DiplomacySection(state.diplomacy(), state.editable(),
                (player, value) -> act(() -> service.saveRelation(gameNumber, username(), player, value)));
        sectionTabs.put(OrderSection.DIPLOMACY, tabs.add(OrderSection.DIPLOMACY.label(), diplomacy));
        special = new SpecialSection(state.special(), state.editable(), new SpecialSection.Actions() {
            @Override
            public void home(int planet) {
                act(() -> service.saveHomePlanet(gameNumber, username(), planet));
            }

            @Override
            public void name(RenameTarget target, Integer planet, String name) {
                act(() -> service.saveName(gameNumber, username(), target, planet, name));
            }

            @Override
            public void spend(PoliticalPointsAction action, Integer planet, int points) {
                act(() -> service.addPoints(gameNumber, username(), action, planet, points));
            }

            @Override
            public void removeSpending(long id) {
                act(() -> service.removePoints(gameNumber, username(), id));
            }
        });
        sectionTabs.put(OrderSection.SPECIAL, tabs.add(OrderSection.SPECIAL.label(), special));
        press = new PressSection(state.press(), state.editable(), new PressSection.Actions() {
            @Override
            public void savePress(String body, String signature) {
                act(() -> service.savePress(gameNumber, username(), body, signature));
            }

            @Override
            public void send(int recipient, String body, boolean showSender, boolean express) {
                act(() -> service.sendMessage(gameNumber, username(), recipient, body, showSender, express));
            }

            @Override
            public void remove(long messageId) {
                act(() -> service.removeMessage(gameNumber, username(), messageId));
            }
        });
        sectionTabs.put(OrderSection.PRESS, tabs.add(OrderSection.PRESS.label(), press));
        voteSection.addClassName("turn-report-section");
        voteSection.addClassName("order-votes");
        sectionTabs.put(OrderSection.VOTES, tabs.add(OrderSection.VOTES.label(), voteSection));
        addContent(tabs);

        Div links = new Div(new RouterLink(getTranslation("orders.sheet.turnReport"), TurnReportView.class,
                TurnReportView.latest(gameNumber)), new RouterLink(getTranslation("common.backToStart"), StartView.class));
        links.addClassName("order-footer-links");
        Button leave = new Button(getTranslation("orders.sheet.leaveGame"), e -> confirmLeave()); // UC-024 AF-1
        leave.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.ERROR);
        Div buttons = new Div(leave, new Button(getTranslation("common.logOut"), e -> authentication.logout())); // UC-009 BR-03
        buttons.addClassName("order-footer-buttons");
        Div footer = new Div(links, buttons);
        footer.addClassName("public-page-footer");
        addContent(footer);
        refresh(state);
    }

    private void refresh(OrderSheetState state) {
        banner.removeAll();
        banner.setClassName("order-status");
        String deadline = BrowserTime.format(state.deadline());
        Span label = new Span();
        label.addClassName("order-status-label");
        Paragraph text = new Paragraph();
        if (!state.editable()) {
            banner.addClassName("order-status-locked");
            label.setText(getTranslation("orders.sheet.lockedLabel"));
            text.setText(getTranslation(LOCKED, state.turnNumber()) + " " + getTranslation(state.submitted()
                    ? "orders.sheet.submittedCount" : "orders.sheet.notSubmitted"));
            banner.add(label, text);
        } else if (state.submitted()) {
            banner.addClassName("order-status-submitted");
            label.setText(getTranslation("orders.sheet.submittedLabel"));
            text.setText(getTranslation("orders.sheet.submittedAt", BrowserTime.format(state.submittedAt()), deadline));
            Button withdraw = new Button(getTranslation("orders.sheet.withdraw"), e -> act(() -> service.withdraw(gameNumber, username())));
            banner.add(label, text);
            if (state.earlyStart() != null) { // UC-020 AF-2
                Paragraph early = new Paragraph(getTranslation(EARLY, BrowserTime.format(state.earlyStart())));
                early.addClassName("order-status-early");
                banner.add(early);
            }
            banner.add(withdraw);
        } else {
            banner.addClassName("order-status-draft");
            label.setText(getTranslation("orders.sheet.draftLabel"));
            text.setText(getTranslation("orders.sheet.draft", deadline));
            banner.add(label, text);
        }

        production.update(state.production());
        flights.update(state.flights());
        cargo.update(state.cargo());
        diplomacy.update(state.diplomacy());
        special.update(state.special());
        press.update(state.press());
        votes(state);
        summary.removeAll();
        for (OrderSection section : OrderSection.values()) {
            summary.add(summarySection(section, state));
        }
        if (state.editable() && !state.submitted()) {
            Button submit = new Button(getTranslation("orders.sheet.submit"), e -> act(() -> service.submit(gameNumber, username())));
            submit.addThemeVariants(ButtonVariant.PRIMARY);
            Div actions = new Div(submit);
            actions.addClassName("order-actions");
            if (state.blocked()) {
                Paragraph hint = new Paragraph(getTranslation(HAS_ERRORS));
                hint.addClassName("order-issue-error");
                actions.addComponentAsFirst(hint);
            }
            summary.add(actions);
        }
    }

    /** Main Flow step 1: one block per section with its orders and issues (AF-1: with a link). */
    private Component summarySection(OrderSection section, OrderSheetState state) {
        Div block = new Div();
        block.addClassName("order-summary-section");
        Div head = new Div(new H3(section.label()));
        head.addClassName("order-summary-head");
        block.add(head);
        Tab tab = sectionTabs.get(section);
        if (tab == null) {
            block.addClassName("order-summary-unavailable");
            Span note = new Span(getTranslation(NOT_AVAILABLE));
            note.addClassName("order-muted");
            head.add(note);
        } else {
            Button open = new Button(getTranslation(state.editable() ? "orders.sheet.edit" : "orders.sheet.view"),
                    e -> tabs.setSelectedTab(tab));
            open.addThemeVariants(ButtonVariant.TERTIARY);
            head.add(open);
        }
        addOrders(block, section, state);
        return block;
    }

    /**
     * The whole sheet as the summary shows it, without links and buttons: for the game master
     * (UC-007 Main Flow step 5, BR-02).
     */
    public static Component readOnlySummary(OrderSheetState state) {
        Div summary = new Div();
        summary.addClassName("order-summary");
        for (OrderSection section : OrderSection.values()) {
            Div block = new Div();
            block.addClassName("order-summary-section");
            Div head = new Div(new H3(section.label()));
            head.addClassName("order-summary-head");
            block.add(head);
            addOrders(block, section, state);
            if (section == OrderSection.PRESS) { // the texts themselves, which the summary only counts
                PressOrders p = state.press();
                if (p.hasPress()) {
                    block.add(quote(Texts.t("orders.press.press"), p.body()));
                }
                p.sent().forEach(m -> block.add(quote(Texts.t(m.showSender() ? "orders.sheet.toSigned" : "orders.sheet.toUnsigned",
                        m.other()), m.body())));
            }
            summary.add(block);
        }
        return summary;
    }

    private static Component quote(String label, String text) {
        Span heading = new Span(label);
        heading.addClassName("order-quote-label");
        Paragraph body = new Paragraph(text);
        body.addClassName("order-quote-text");
        Div quote = new Div(heading, body);
        quote.addClassName("order-quote");
        return quote;
    }

    private static void addOrders(Div block, OrderSection section, OrderSheetState state) {
        if (section == OrderSection.VOTES) {
            if (state.ballots().isEmpty()) {
                block.add(muted(Texts.t("orders.sheet.noVotes")));
            }
            state.ballots().forEach(b -> block.add(ballotRow(b)));
        } else if (section == OrderSection.PRODUCTION) {
            List<ProductionPlanet> ordered = state.production().stream().filter(p -> !p.ordered().isEmpty()).toList();
            if (ordered.isEmpty()) {
                block.add(muted(Texts.t("orders.sheet.noOrders")));
            }
            ordered.forEach(p -> block.add(row(p.label(), p.ordered().describe(), "order-ballot-value")));
        } else if (section == OrderSection.FLIGHTS) {
            if (state.flights().orders().isEmpty()) {
                block.add(muted(Texts.t(FlightSection.NO_FLIGHTS)));
            }
            state.flights().orders().forEach(f -> block.add(row(f.route(),
                    Texts.t("orders.shipsTurn", f.ships(), f.arrivalTurn()), "order-ballot-value")));
        } else if (section == OrderSection.DIPLOMACY) {
            List<DiplomacyRow> changed = state.diplomacy().stream().filter(d -> d.ordered() != null).toList();
            if (changed.isEmpty()) {
                block.add(muted(Texts.t("orders.sheet.noChanges")));
            }
            changed.forEach(d -> block.add(row(d.label(), "PV " + d.declared() + " → " + d.ordered() + " "
                    + DiplomacyRow.name(d.ordered()), "order-ballot-value")));
        } else if (section == OrderSection.PRESS) {
            PressOrders p = state.press();
            if (!p.hasPress() && p.sent().isEmpty()) {
                block.add(muted(Texts.t("orders.sheet.noPress")));
            }
            if (p.hasPress()) {
                block.add(row(Texts.t("orders.press.press"), Texts.t("orders.sheet.pressLines", PressOrders.lines(p.body()),
                        PressOrders.MAX_LINES, p.signature() == null || p.signature().isBlank()
                                ? Texts.t("orders.sheet.anonymous") : p.signature()), "order-ballot-value"));
            }
            p.sent().forEach(m -> block.add(row(Texts.t("orders.press.to", m.other()),
                    Texts.t(m.express() ? "orders.press.expressDelivered" : "orders.press.queued"),
                    "order-ballot-value")));
        } else if (section == OrderSection.SPECIAL) {
            SpecialOrders s = state.special();
            if (!s.hasOrders()) {
                block.add(muted(Texts.t("orders.sheet.noOrders")));
            }
            if (s.orderedHome() != null) {
                block.add(row(Texts.t("orders.special.homePlanet"), s.planet(s.orderedHome()).map(PlanetChoice::label).orElse(""), "order-ballot-value"));
            }
            if (s.orderedRuler() != null) {
                block.add(row(Texts.t("orders.special.ruler"), s.ruler() + " → " + s.orderedRuler(), "order-ballot-value"));
            }
            if (s.orderedEmpire() != null) {
                block.add(row(Texts.t("orders.special.empire"), s.empire() + " → " + s.orderedEmpire(), "order-ballot-value"));
            }
            s.renames().forEach(r -> block.add(row(Texts.t("orders.planet"), r.label(), "order-ballot-value")));
            s.spending().forEach(p -> block.add(row(p.describe(), p.points() + " PP", "order-ballot-value")));
        } else if (section == OrderSection.CARGO) {
            if (state.cargo().orders().isEmpty()) {
                block.add(muted(Texts.t(CargoSection.NO_CARGO)));
            }
            state.cargo().orders().forEach(c -> block.add(row(c.route(),
                    Texts.t("orders.shipsTurn", c.load(), c.arrivalTurn()), "order-ballot-value")));
        }
        List<OrderIssue> issues = state.issues().stream().filter(i -> i.section() == section).toList();
        if (!issues.isEmpty()) {
            UnorderedList list = new UnorderedList();
            list.addClassName("order-issues");
            issues.forEach(issue -> {
                ListItem item = new ListItem(Texts.t(issue.blocking() ? "orders.sheet.error" : "orders.sheet.warning",
                        issue.message()));
                item.addClassName(issue.blocking() ? "order-issue-error" : "order-issue-warning");
                list.add(item);
            });
            block.add(list);
        }
    }

    private static Component ballotRow(BallotItem ballot) {
        return row(ballot.type() == VoteType.GAME_LENGTH ? Texts.t("orders.sheet.gameLength") : ballot.question(), answer(ballot),
                ballot.value() == null ? "order-muted" : "order-ballot-value");
    }

    /** A summary line: what on the left, the order or answer on the right. */
    private static Component row(String what, String value, String valueClass) {
        Span answer = new Span(value);
        answer.addClassName(valueClass);
        Div row = new Div(new Span(what), answer);
        row.addClassName("order-ballot");
        return row;
    }

    static String answer(BallotItem ballot) {
        if (ballot.value() == null) {
            return Texts.t("orders.sheet.notVoted");
        }
        if (ballot.type() == VoteType.GAME_LENGTH) {
            return Texts.t("orders.sheet.turns", ballot.value());
        }
        return ballot.yesNo() ? Texts.t(ballot.value() == 1 ? "orders.yes" : "orders.no") : String.valueOf(ballot.value());
    }

    /** UC-019: one card per open vote; every change is saved at once. */
    /** UC-019 Main Flow steps 1–4, AF-1 and AF-2. */
    private void votes(OrderSheetState state) {
        Object shown = List.of(state.editable(), state.ballots().stream().map(BallotItem::voteId).toList(), state.requests());
        if (shown.equals(shownVotes)) {
            return; // the fields already show the ballots; rebuilding would drop the focus
        }
        shownVotes = shown;
        Div section = voteSection;
        section.removeAll();
        if (state.editable()) {
            section.add(muted(getTranslation(AUTOSAVE)));
        }
        if (state.ballots().isEmpty()) {
            section.add(muted(getTranslation("orders.sheet.noVotes")));
        }
        for (BallotItem ballot : state.ballots()) {
            Div card = new Div();
            card.addClassName("order-vote");
            if (ballot.yesNo()) {
                RadioButtonGroup<Integer> choice = new RadioButtonGroup<>(ballot.question());
                if (ballot.type() == VoteType.ABORT) {
                    choice.setHelperText(getTranslation("orders.vote.abortHelp"));
                }
                choice.setItems(1, 0);
                choice.setItemLabelGenerator(v -> getTranslation(v == 1 ? "orders.yes" : "orders.no"));
                choice.setValue(ballot.value());
                choice.setReadOnly(!state.editable());
                choice.addValueChangeListener(e -> {
                    if (e.isFromClient()) {
                        act(() -> service.saveBallot(gameNumber, username(), ballot.voteId(), e.getValue()));
                    }
                });
                card.add(choice);
            } else {
                IntegerField number = new IntegerField(ballot.question());
                number.setMin(ballot.min());
                number.setMax(ballot.max());
                number.setStepButtonsVisible(true);
                number.setHelperText(switch (ballot.type()) {
                    case GAME_LENGTH -> getTranslation("orders.vote.gameLengthHelp", ballot.min(), ballot.max());
                    case EXTENSION -> getTranslation("orders.vote.extensionHelp", ballot.max());
                    default -> getTranslation("orders.vote.rangeHelp", ballot.min(), ballot.max());
                });
                number.setErrorMessage(getTranslation("orders.vote.enterValue", ballot.min(), ballot.max()));
                number.setValue(ballot.value());
                number.setReadOnly(!state.editable());
                number.addValueChangeListener(e -> {
                    if (e.isFromClient() && !number.isInvalid()) {
                        act(() -> service.saveBallot(gameNumber, username(), ballot.voteId(), e.getValue()));
                    }
                });
                card.add(number);
            }
            section.add(card);
        }
        if (state.editable()) {
            section.add(requestCard(getTranslation("orders.vote.requestExtension"), getTranslation("orders.vote.request"),
                    getTranslation("orders.vote.requestExtensionTitle"), state.requests().extension(),
                    () -> act(() -> service.requestExtension(gameNumber, username()))));
            section.add(requestCard(getTranslation("orders.vote.proposeAbort"), getTranslation("orders.vote.propose"),
                    getTranslation("orders.vote.proposeAbortTitle"), state.requests().abort(),
                    () -> act(() -> service.proposeAbort(gameNumber, username()))));
        }
    }

    /** AF-1, AF-2: the request is announced with the next report and cannot be taken back. */
    private Component requestCard(String label, String confirm, String title, VoteRequests.Request request,
                                  Runnable action) {
        Div card = new Div();
        card.addClassName("order-vote-request");
        card.setVisible(request.visible());
        Button button = new Button(label, e -> {
            ConfirmDialog dialog = new ConfirmDialog(title, request.note() + " " + getTranslation("orders.vote.final"),
                    confirm, confirmed -> action.run());
            dialog.setCancelable(true);
            dialog.open();
        });
        button.setEnabled(request.possible());
        Paragraph note = muted(request.note());
        card.add(button, note);
        return card;
    }

    /** Runs a change and reports its outcome; AF-6 when it cannot be stored. */
    private void act(Supplier<OrderResult> action) {
        OrderResult result;
        try {
            result = action.get();
        } catch (DataAccessException e) {
            notify(Texts.t(SAVE_FAILED), true);
            reload();
            return;
        }
        switch (result) {
            case OrderResult.Saved saved -> {
                if (saved.stillSubmitted()) {
                    notify(Texts.t(UPDATED), false); // AF-2; drafts are saved silently (AUTOSAVE)
                }
            }
            case OrderResult.Submitted ignored -> notify(Texts.t(SUBMITTED,
                    BrowserTime.format(service.state(gameNumber, username()).map(OrderSheetState::deadline).orElse(null))),
                    false);
            case OrderResult.Withdrawn ignored -> notify(Texts.t(WITHDRAWN), false);
            case OrderResult.Blocked ignored -> notify(Texts.t(HAS_ERRORS), true);
            case OrderResult.Locked locked -> {
                notify(Texts.t(LOCKED, locked.turnNumber()), true);
                getUI().ifPresent(ui -> ui.refreshCurrentRoute(false)); // AF-4: the sheet becomes read-only
                return;
            }
            case OrderResult.Rejected rejected -> notify(rejected.message(), true);
            case OrderResult.NotFound ignored -> {
                getUI().ifPresent(ui -> ui.refreshCurrentRoute(false));
                return;
            }
        }
        reload();
    }

    /** UC-024 AF-1, BR-02: the player leaves at once, without a reason. */
    private void confirmLeave() {
        ConfirmDialog dialog = new ConfirmDialog(getTranslation("orders.sheet.leaveTitle", gameNumber), getTranslation(LEAVE_TEXT),
                getTranslation("orders.sheet.leave"), e -> {
            SeatResult result = seats.leave(gameNumber, username());
            switch (result) {
                case SeatResult.Done done -> {
                    notify(done.message(), false);
                    getUI().ifPresent(ui -> ui.navigate(StartView.class));
                }
                case SeatResult.Rejected rejected -> notify(rejected.message(), true);
                case SeatResult.NotFound ignored -> getUI().ifPresent(ui -> ui.refreshCurrentRoute(false));
            }
        });
        dialog.setConfirmButtonTheme("error primary");
        dialog.setCancelable(true);
        dialog.open();
    }

    private void reload() {
        service.state(gameNumber, username()).ifPresentOrElse(this::refresh,
                () -> getUI().ifPresent(ui -> ui.refreshCurrentRoute(false)));
    }

    private static void notify(String text, boolean error) {
        Notification notification = Notification.show(text, error ? 6000 : 3000, Notification.Position.BOTTOM_START);
        if (error) {
            notification.addThemeVariants(NotificationVariant.ERROR);
        }
    }

    private static Paragraph muted(String text) {
        Paragraph paragraph = new Paragraph(text);
        paragraph.addClassName("order-muted");
        return paragraph;
    }

    private String username() {
        return authentication.getPrincipalName().orElse(null);
    }
}
