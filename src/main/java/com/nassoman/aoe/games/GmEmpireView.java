package com.nassoman.aoe.games;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetState;
import com.nassoman.aoe.orders.OrderSheetView;
import com.nassoman.aoe.report.TurnReport;
import com.nassoman.aoe.report.TurnReportService;
import com.nassoman.aoe.report.TurnReportView;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * UC-007 Main Flow steps 3–5: one empire as the game master sees it, its turn report with the
 * hidden identities (BR-04) and its order sheets, read-only (BR-02).
 */
@Route(value = "games/:gameNumber(\\d+)/admin/empires/:player(\\d+)/:turn?(\\d+)", autoLayout = false)
@PermitAll
public class GmEmpireView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    public static final String NO_PERMISSION = "games.empire.noPermission";
    public static final String NOT_FOUND = "games.empire.notFound";
    static final String READ_ONLY = "games.empire.readOnly";
    static final String NO_REPORT = "games.empire.noReport";
    static final String NO_ORDERS = "games.empire.noOrders";

    private final GameEmpiresService empires;
    private final TurnReportService reports;
    private final OrderSheetService orders;
    private final GameSetupService setup;
    private final AuthenticationContext authentication;
    private String title = Texts.t("games.empire.pageTitle");

    public GmEmpireView(GameEmpiresService empires, TurnReportService reports, OrderSheetService orders,
                        GameSetupService setup, AuthenticationContext authentication) {
        this.empires = empires;
        this.reports = reports;
        this.orders = orders;
        this.setup = setup;
        this.authentication = authentication;
        useWideColumn();
        addClassName("turn-report-page");
        addClassName("gm-empire-page");
    }

    public static RouteParameters of(int gameNumber, int player) {
        return new RouteParameters(Map.of("gameNumber", String.valueOf(gameNumber), "player", String.valueOf(player)));
    }

    static RouteParameters of(int gameNumber, int player, int turn) {
        return new RouteParameters(Map.of("gameNumber", String.valueOf(gameNumber), "player", String.valueOf(player),
                "turn", String.valueOf(turn)));
    }

    @Override
    public String getPageTitle() {
        return title;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        clearContent();
        int gameNumber = event.getRouteParameters().getInteger("gameNumber").orElse(0);
        int player = event.getRouteParameters().getInteger("player").orElse(0);
        Integer turn = event.getRouteParameters().getInteger("turn").orElse(null);
        String username = authentication.getPrincipalName().orElse(null);
        Optional<GameOverview> game = setup.overview(gameNumber);
        if (game.isEmpty()) {
            refuse(NOT_FOUND); // AF-2
            return;
        }
        if (!empires.mayView(gameNumber, username)) {
            refuse(NO_PERMISSION); // AF-1, BR-01, BR-03
            return;
        }
        Optional<EmpireSummary> seat = game.get().empires().stream().filter(e -> e.playerNumber() == player).findFirst();
        if (seat.isEmpty()) {
            refuse(NOT_FOUND);
            return;
        }
        show(game.get(), seat.get(), empires.standings(gameNumber, username).orElse(Map.of()).get(player),
                reports.reportForGameMaster(gameNumber, username, player, turn), username);
    }

    private void refuse(String message) {
        title = getTranslation("games.empire.pageTitle");
        addContent(new H1(getTranslation("games.empire.heading")));
        Paragraph text = new Paragraph(getTranslation(message));
        text.addClassName("game-read-only-note");
        addContent(text, footer());
    }

    private void show(GameOverview game, EmpireSummary seat, EmpireStanding standing, Optional<TurnReport> report,
                      String username) {
        int gameNumber = game.gameNumber();
        title = getTranslation("games.empire.pageTitleRuler", seat.rulerName(), gameNumber);
        H1 heading = new H1(seat.rulerName());
        String player = seat.username().isEmpty() ? getTranslation("games.empire.vacantSeat")
                : seat.username() + (standing == null || standing.email() == null ? "" : " · " + standing.email());
        Paragraph subtitle = new Paragraph(getTranslation("games.empire.subtitle", gameNumber, game.name(),
                standing == null || standing.empireName().isEmpty() ? "" : standing.empireName() + " · ",
                seat.playerNumber(), player, GameAdminView.seatStatus(seat)));
        subtitle.addClassName("turn-report-subtitle");
        Div header = new Div(heading, subtitle);
        header.addClassName("turn-report-header");

        // Main Flow step 3: another empire without going back
        Select<EmpireSummary> empireSelect = new Select<>();
        empireSelect.setLabel(getTranslation("games.col.empire"));
        empireSelect.setItems(game.empires());
        empireSelect.setItemLabelGenerator(e -> e.playerNumber() + " · " + e.rulerName()
                + (e.username().isEmpty() ? "" : " (" + e.username() + ")"));
        empireSelect.setValue(seat);
        empireSelect.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                getUI().ifPresent(ui -> ui.navigate(GmEmpireView.class, of(gameNumber, e.getValue().playerNumber())));
            }
        });
        empireSelect.addClassName("gm-empire-select");
        Div bar = new Div(empireSelect);
        bar.addClassName("turn-report-bar");
        report.ifPresent(r -> {
            Select<Integer> turnSelect = new Select<>(); // Main Flow step 4
            turnSelect.setLabel(getTranslation("games.empire.report"));
            turnSelect.setItems(r.turns().reversed());
            turnSelect.setItemLabelGenerator(n -> getTranslation("games.empire.turn", n));
            turnSelect.setValue(r.turnNumber());
            turnSelect.addValueChangeListener(e -> {
                if (e.isFromClient() && e.getValue() != null) {
                    getUI().ifPresent(ui -> ui.navigate(GmEmpireView.class, of(gameNumber, seat.playerNumber(), e.getValue())));
                }
            });
            turnSelect.addClassName("turn-report-select");
            bar.add(turnSelect);
        });
        Paragraph note = new Paragraph(getTranslation(READ_ONLY));
        note.addClassName("game-read-only-note");
        addContent(header, bar, note);

        TabSheet tabs;
        if (report.isPresent()) {
            if (!report.get().participating()) {
                Paragraph out = new Paragraph(getTranslation("games.empire.out"));
                out.addClassName("game-read-only-note");
                addContent(out);
            }
            tabs = TurnReportView.tabs(report.get());
        } else {
            tabs = new TabSheet();
            tabs.addClassName("turn-report-tabs");
            tabs.add(getTranslation("games.empire.report"), new Paragraph(getTranslation(NO_REPORT)));
        }
        tabs.add(getTranslation("games.empire.orders"), orders(gameNumber, seat.playerNumber(), username)); // Main Flow step 5
        addContent(tabs, footer(gameNumber));
    }

    /** Main Flow step 5, BR-02: the current turn's sheet, drafts included, and the earlier ones. */
    private Div orders(int gameNumber, int player, String username) {
        Div content = new Div();
        content.addClassName("turn-report-section");
        List<Integer> turnNumbers = orders.orderTurns(gameNumber);
        if (turnNumbers.isEmpty()) {
            content.add(new Paragraph(getTranslation(NO_ORDERS)));
            return content;
        }
        Div sheet = new Div();
        Map<Integer, Optional<OrderSheetState>> loaded = new HashMap<>();
        Select<Integer> turnSelect = new Select<>();
        turnSelect.setLabel(getTranslation("games.empire.ordersFor"));
        turnSelect.setItems(turnNumbers);
        turnSelect.setItemLabelGenerator(n -> getTranslation(n.equals(turnNumbers.getFirst()) ? "games.empire.turnCurrent"
                : "games.empire.turn", n));
        turnSelect.addClassName("gm-orders-select");
        turnSelect.addValueChangeListener(e -> {
            sheet.removeAll();
            if (e.getValue() == null) {
                return;
            }
            Optional<OrderSheetState> state = loaded.computeIfAbsent(e.getValue(),
                    n -> orders.stateForGameMaster(gameNumber, username, player, n));
            state.ifPresentOrElse(s -> {
                Paragraph status = new Paragraph(sheetStatus(s));
                status.addClassName("gm-orders-status");
                sheet.add(status, OrderSheetView.readOnlySummary(s));
            }, () -> sheet.add(new Paragraph(getTranslation(NO_ORDERS))));
        });
        turnSelect.setValue(turnNumbers.getFirst());
        Div selector = new Div(turnSelect); // keeps the select at its own width
        content.add(selector, sheet);
        return content;
    }

    static String sheetStatus(OrderSheetState state) {
        if (state.status() == null) {
            return Texts.t("games.empire.sheetNothing", state.turnNumber());
        }
        return switch (state.status()) {
            case DRAFT -> Texts.t("games.empire.sheetDraft");
            case SUBMITTED -> Texts.t("games.empire.sheetSubmitted", BrowserTime.format(state.submittedAt()));
            case PROCESSED -> Texts.t("games.empire.sheetProcessed", BrowserTime.format(state.submittedAt()));
        };
    }

    private Div footer(int gameNumber) {
        Div footer = new Div(new RouterLink(getTranslation("games.backToGame"), GameAdminView.class,
                GameAdminView.game(gameNumber)), new Button(getTranslation("common.logOut"), e -> authentication.logout()));
        footer.addClassName("public-page-footer");
        return footer;
    }

    private Div footer() {
        Div footer = new Div(new RouterLink(getTranslation("games.myGames"), MyGamesView.class),
                new Button(getTranslation("common.logOut"), e -> authentication.logout()));
        footer.addClassName("public-page-footer");
        return footer;
    }
}
