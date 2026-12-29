package com.nassoman.aoe.report;

import com.nassoman.aoe.fame.HallOfFameService;
import com.nassoman.aoe.galaxymap.GalaxyMap;
import com.nassoman.aoe.galaxymap.GalaxyMapPanel;
import com.nassoman.aoe.galaxymap.GalaxyMapService;
import com.nassoman.aoe.fame.FinalStandingsView;
import com.nassoman.aoe.fame.GameStandings;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetView;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Article;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.shared.Tooltip;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.radiobutton.RadioGroupVariant;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.function.ValueProvider;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.QueryParameters;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouteParameters;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A player's turn report (UC-012). Without a turn number it shows the latest one.
 */
@Route(value = "games/:gameNumber(\\d+)/report/:turn?(\\d+)", autoLayout = false)
@PermitAll
public class TurnReportView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    /** UI Surface: glossary tooltips for every abbreviation (rulebook terms). */
    static final Map<String, String> GLOSSARY = Map.ofEntries(
            Map.entry("A", "Workforce (Arbeitskräfte)"),
            Map.entry("PR", "Production rate: output per plant"),
            Map.entry("HD", "Home defence: defence of the planet's own workforce"),
            Map.entry("PM%", "Planet morale"),
            Map.entry("GIP", "Gross industrial product"),
            Map.entry("FUEL", "Fuel in stock"),
            Map.entry("ORE", "Ore in stock"),
            Map.entry("RARE", "Rare elements in stock"),
            Map.entry("SP", "Stock piles: FUEL + ORE + RARE"),
            Map.entry("PDU", "Planetary defence units"),
            Map.entry("FP", "Fuel plants"),
            Map.entry("OP", "Ore plants"),
            Map.entry("RP", "Rare-element plants"),
            Map.entry("FY", "Fighter yards"),
            Map.entry("TY", "Transporter yards"),
            Map.entry("FI", "Fighters"),
            Map.entry("TR", "Transporters"),
            Map.entry("FM%", "Fighter morale"),
            Map.entry("TM%", "Transporter morale"),
            Map.entry("PP", "Political points"),
            Map.entry("PV", "Political relation: 0 hostile, 1 neutral, 2 allied; the lower of both sides counts"),
            Map.entry("GNP", "Gross national product: the average of the 12 ranks; 1 is best"),
            Map.entry("PL", "Planets"),
            Map.entry("Stage", "I: in orbit. D: arrives next turn; D+1, D+2 and D+3 one, two or three turns later. Waiting cargo is D+0."));

    /** The 12 GNP categories, in the order of {@link TurnReportService#ranks}. */
    static final List<String> GNP_CATEGORIES = List.of("PL", "FP", "OP", "RP", "FY", "TY", "PDU", "SP", "FI", "TR", "GIP", "PP");

    static final String NOT_PARTICIPATING = "Your empire was no longer in the game in this turn. Only the Galactic Media is shown.";

    private final TurnReportService service;
    private final OrderSheetService orders;
    private final HallOfFameService fame;
    private final GalaxyMapService maps;
    private final AuthenticationContext authentication;
    private String title = "Turn report | Ashes of Empire";
    private TabSheet shownTabs;
    private String requestedTab;

    public TurnReportView(TurnReportService service, OrderSheetService orders, HallOfFameService fame,
                          GalaxyMapService maps, AuthenticationContext authentication) {
        this.fame = fame;
        this.maps = maps;
        this.service = service;
        this.orders = orders;
        this.authentication = authentication;
        useWideColumn();
        addClassName("turn-report-page");
    }

    public static RouteParameters latest(int gameNumber) {
        return new RouteParameters("gameNumber", String.valueOf(gameNumber));
    }

    static RouteParameters turn(int gameNumber, int turnNumber) {
        return new RouteParameters(Map.of("gameNumber", String.valueOf(gameNumber), "turn", String.valueOf(turnNumber)));
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<Integer> game = event.getRouteParameters().getInteger("gameNumber");
        Integer turn = event.getRouteParameters().getInteger("turn").orElse(null);
        requestedTab = event.getLocation().getQueryParameters().getSingleParameter(TAB_PARAMETER).orElse(null);
        Optional<TurnReport> report = game.flatMap(n -> service.report(n, authentication.getPrincipalName().orElse(null), turn));
        if (report.isEmpty()) {
            event.rerouteToError(NotFoundException.class); // AF-2: nothing about the game is revealed
            return;
        }
        show(report.get());
    }

    @Override
    public String getPageTitle() {
        return title;
    }

    private void show(TurnReport report) {
        clearContent();
        title = "Turn " + report.turnNumber() + " · Game " + report.gameNumber() + " | Ashes of Empire";

        // Main Flow step 2
        H1 heading = new H1(report.rulerName() + ", turn " + report.turnNumber());
        Paragraph subtitle = new Paragraph("Game " + report.gameNumber() + ": " + report.gameName()
                + " · " + report.empireName() + " · Player " + report.playerNumber());
        subtitle.addClassName("turn-report-subtitle");
        Div header = new Div(heading, subtitle);
        header.addClassName("turn-report-header");

        Select<Integer> turnSelect = new Select<>();
        turnSelect.setLabel("Turn");
        turnSelect.setItems(report.turns().reversed());
        turnSelect.setItemLabelGenerator(n -> "Turn " + n);
        turnSelect.setValue(report.turnNumber());
        turnSelect.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                // UC-035 Main Flow step 11: the open tab stays open in the other turn
                QueryParameters tab = shownTabs == null || shownTabs.getSelectedTab() == null ? QueryParameters.empty()
                        : QueryParameters.of(TAB_PARAMETER, shownTabs.getSelectedTab().getLabel());
                getUI().ifPresent(ui -> ui.navigate(TurnReportView.class, turn(report.gameNumber(), e.getValue()), tab));
            }
        });
        turnSelect.addClassName("turn-report-select");
        Paragraph deadline = new Paragraph("Next deadline: " + BrowserTime.format(report.nextDeadline()));
        deadline.addClassName("turn-report-deadline");
        Div bar = new Div(turnSelect, deadline);
        bar.addClassName("turn-report-bar");
        // UC-005 step 6: the way to the order sheet while the player can give orders
        orders.state(report.gameNumber(), authentication.getPrincipalName().orElse(null)).ifPresent(sheet -> {
            RouterLink link = new RouterLink("Orders for turn " + sheet.turnNumber(), OrderSheetView.class,
                    OrderSheetView.of(report.gameNumber()));
            link.addClassName("turn-report-orders");
            Div right = new Div(deadline, link);
            right.addClassName("turn-report-bar-end");
            bar.add(right);
        });
        if (fame.hasEnded(report.gameNumber())) { // UC-023 UI Surface
            deadline.setText("The game has ended.");
            RouterLink standings = new RouterLink("Final standings", FinalStandingsView.class,
                    FinalStandingsView.of(report.gameNumber()));
            standings.addClassName("turn-report-orders");
            Div right = new Div(deadline, standings);
            right.addClassName("turn-report-bar-end");
            bar.add(right);
        }
        addContent(header, bar);
        // UC-003 UI Surface: beside the report, which never changes after its evaluation (UC-012 BR-05)
        fame.gmEnd(report.gameNumber()).ifPresent(end -> {
            Paragraph notice = new Paragraph(GameStandings.notice(BrowserTime.format(end.endedAt()), end.message()));
            notice.addClassName("game-end-notice");
            addContent(notice);
        });

        if (!report.participating()) {
            Paragraph note = new Paragraph(NOT_PARTICIPATING);
            note.addClassName("game-read-only-note");
            addContent(note);
        }
        TabSheet tabs = tabs(report);
        if (report.participating()) {
            addMapTab(tabs, report); // UC-035
        }
        shownTabs = tabs;
        if (requestedTab != null) {
            selectTab(tabs, requestedTab);
        }
        addContent(tabs);

        Div footer = new Div(new RouterLink("Back to start", StartView.class),
                new Button("Log out", e -> authentication.logout())); // UC-009 BR-03
        footer.addClassName("public-page-footer");
        addContent(footer);
    }

    // --- Galaxy map (UC-035) -------------------------------------------------------------------

    static final String MAP_TAB = "Map";
    static final String TAB_PARAMETER = "tab";
    static final String WHAT_I_KNEW = "What I knew";
    static final String FINAL_STATE = "Final state";

    /** UC-035 Main Flow step 1: the "Map" tab after "Overview", drawn when it is first opened. */
    private void addMapTab(TabSheet tabs, TurnReport report) {
        Div holder = new Div();
        holder.addClassName("turn-report-section");
        Tab tab = tabs.add(new Tab(MAP_TAB), holder, 1);
        tabs.addSelectedChangeListener(e -> {
            if (e.getSelectedTab() == tab && holder.getChildren().findAny().isEmpty()) {
                showMap(tabs, holder, report, true);
            }
        });
    }

    private void showMap(TabSheet tabs, Div holder, TurnReport report, boolean finalState) {
        String username = authentication.getPrincipalName().orElse(null);
        Optional<GalaxyMap> map = maps.forPlayer(report.gameNumber(), username, report.turnNumber(), finalState);
        holder.removeAll();
        if (map.isEmpty()) {
            holder.add(new Paragraph("No map for this turn."));
            return;
        }
        RadioButtonGroup<String> view = null;
        if (map.get().finalTurn()) { // AF-3
            view = new RadioButtonGroup<>();
            view.setAriaLabel("Map view");
            view.setItems(WHAT_I_KNEW, FINAL_STATE);
            view.setValue(finalState ? FINAL_STATE : WHAT_I_KNEW);
            view.addClassName("galaxy-map-final-switch");
            view.addThemeVariants(RadioGroupVariant.AURA_HORIZONTAL);
            view.addValueChangeListener(e -> {
                if (e.getValue() != null) {
                    showMap(tabs, holder, report, FINAL_STATE.equals(e.getValue()));
                }
            });
        }
        holder.add(new GalaxyMapPanel(map.get(), view, planet -> selectTab(tabs, "Planets")));
    }

    private static void selectTab(TabSheet tabs, String label) {
        for (int i = 0; i < tabs.getTabCount(); i++) {
            if (label.equals(tabs.getTabAt(i).getLabel())) {
                tabs.setSelectedIndex(i);
                return;
            }
        }
    }

    /** The report's tabs, also for the game master's view of an empire (UC-007 Main Flow step 4). */
    public static TabSheet tabs(TurnReport report) {
        TabSheet tabs = new TabSheet();
        tabs.addClassName("turn-report-tabs");
        if (report.participating()) {
            tabs.add("Overview", overview(report));
            tabs.add("Planets", section(planetGrid(report.planets())));
            tabs.add("Fleets", fleets(report));
            tabs.add("GNP", gnp(report));
            if (report.hasCombat()) { // AF-3
                tabs.add("Combat", combat(report));
            }
            if (report.hasIntelligence()) { // AF-3
                tabs.add("Intelligence", intelligence(report));
            }
        }
        tabs.add("Galactic Media", media(report));
        return tabs;
    }

    // --- Overview: PV and status (Main Flow steps 3 and 7) ----------------------------------

    private static Component overview(TurnReport report) {
        TurnReport.Status s = report.status();
        Div status = new Div();
        status.addClassName("turn-report-status");
        stat(status, "PL", s.planets());
        stat(status, "A", s.workforce());
        stat(status, "GIP", s.gip());
        stat(status, "SP", s.stockPiles());
        stat(status, "PDU", s.pdu());
        stat(status, "FP", s.fuelPlants());
        stat(status, "OP", s.orePlants());
        stat(status, "RP", s.rarePlants());
        stat(status, "FY", s.fighterYards());
        stat(status, "TY", s.transporterYards());
        stat(status, "FI", s.fighters());
        stat(status, "TR", s.transporters());
        stat(status, "FM%", s.fighterMorale());
        stat(status, "TM%", s.transporterMorale());
        stat(status, "PP", s.politicalPoints()); // BR-02: only here

        Paragraph neutral = new Paragraph("Neutral planets: " + report.neutralStrategy()); // UC-026 BR-05
        neutral.addClassName("turn-report-neutral");
        return section(new H2("Status"), status, new H2("Political relations"), relationGrid(report.relations(), report.playerNumber()),
                new H2("Game"), neutral);
    }

    private static void stat(Div status, String abbreviation, int value) {
        Span label = abbr(abbreviation);
        label.addClassName("turn-report-stat-label");
        Span number = new Span(String.valueOf(value));
        number.addClassName("turn-report-stat-value");
        Div tile = new Div(label, number);
        tile.addClassName("turn-report-stat");
        status.add(tile);
    }

    private static Grid<TurnReport.Relation> relationGrid(List<TurnReport.Relation> relations, int self) {
        Grid<TurnReport.Relation> grid = new Grid<>();
        grid.addColumn(TurnReport.Relation::playerNumber).setHeader("No.").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(TurnReport.Relation::rulerName).setHeader("Ruler").setFlexGrow(1);
        grid.addComponentColumn(r -> {
            Span badge = new Span(r.playerNumber() == self ? "–" : r.pv() + " " + pvLabel(r.pv()));
            badge.addClassName("pv-badge");
            badge.addClassName("pv-" + (r.playerNumber() == self ? "self" : r.pv()));
            return badge;
        }).setHeader(abbr("PV")).setWidth("8rem").setFlexGrow(0);
        grid.setItems(relations);
        grid.setAllRowsVisible(true);
        grid.setPartNameGenerator(r -> r.playerNumber() == self ? "own-row" : null);
        grid.addClassName("turn-report-grid");
        return grid;
    }

    static String pvLabel(int pv) {
        return switch (pv) {
            case 0 -> "hostile";
            case 2 -> "allied";
            default -> "neutral";
        };
    }

    // --- Planets (Main Flow step 4, BR-01) --------------------------------------------------

    private static Grid<TurnReport.Planet> planetGrid(List<TurnReport.Planet> planets) {
        Grid<TurnReport.Planet> grid = new Grid<>();
        grid.addColumn(TurnReport.Planet::number).setHeader("No.").setAutoWidth(true).setFlexGrow(0).setFrozen(true);
        grid.addColumn(TurnReport.Planet::name).setHeader("Name").setAutoWidth(true).setFlexGrow(1).setFrozen(true);
        grid.addColumn(TurnReport.Planet::owner).setHeader("Owner").setAutoWidth(true).setFlexGrow(0);
        number(grid, "GIP", TurnReport.Planet::gip);
        number(grid, "PM%", TurnReport.Planet::morale);
        number(grid, "A", TurnReport.Planet::workforce);
        number(grid, "PR", p -> p.productionRate().setScale(3, RoundingMode.HALF_UP).toPlainString());
        number(grid, "HD", TurnReport.Planet::homeDefense);
        number(grid, "FUEL", TurnReport.Planet::fuel);
        number(grid, "ORE", TurnReport.Planet::ore);
        number(grid, "RARE", TurnReport.Planet::rare);
        number(grid, "PDU", TurnReport.Planet::pdu);
        number(grid, "FP", TurnReport.Planet::fuelPlants);
        number(grid, "OP", TurnReport.Planet::orePlants);
        number(grid, "RP", TurnReport.Planet::rarePlants);
        number(grid, "FY", TurnReport.Planet::fighterYards);
        number(grid, "TY", TurnReport.Planet::transporterYards);
        number(grid, "FI", TurnReport.Planet::fighters);
        number(grid, "TR", TurnReport.Planet::transporters);
        grid.setItems(planets);
        grid.setAllRowsVisible(true);
        grid.setEmptyStateText("You own no planets.");
        grid.addClassName("turn-report-grid");
        return grid;
    }

    private static <T> void number(Grid<T> grid, String abbreviation, ValueProvider<T, ?> value) {
        grid.addColumn(value).setHeader(abbr(abbreviation)).setAutoWidth(true).setFlexGrow(0)
                .setTextAlign(ColumnTextAlign.END);
    }

    // --- Fleets (Main Flow step 6) ----------------------------------------------------------

    /** One table row per destination and stage. */
    record FleetRow(String destination, String stage, int fighters, int transporters) {
    }

    private static Component fleets(TurnReport report) {
        Component cargo;
        if (report.cargo().isEmpty()) {
            cargo = new Paragraph("No cargo ships are in transit.");
        } else {
            Grid<TurnReport.Cargo> grid = new Grid<>();
            grid.addColumn(TurnReport.Cargo::type).setHeader("Type").setAutoWidth(true).setFlexGrow(0);
            grid.addColumn(TurnReport.Cargo::good).setHeader("Load").setAutoWidth(true).setFlexGrow(0);
            grid.addColumn(TurnReport.Cargo::ships).setHeader("Ships").setAutoWidth(true).setFlexGrow(0).setTextAlign(ColumnTextAlign.END);
            grid.addColumn(TurnReport.Cargo::origin).setHeader("From").setAutoWidth(true).setFlexGrow(1);
            grid.addColumn(TurnReport.Cargo::destination).setHeader("To").setAutoWidth(true).setFlexGrow(1);
            grid.addColumn(TurnReport.Cargo::stage).setHeader(abbr("Stage")).setAutoWidth(true).setFlexGrow(0);
            grid.setItems(report.cargo());
            grid.setAllRowsVisible(true);
            grid.addClassName("turn-report-grid");
            cargo = grid;
        }
        return section(new H2("Your fleets"), fleetGrid(report.fleets(), "You have no ships."),
                new H2("Cargo in transit"), cargo);
    }

    private static Grid<FleetRow> fleetGrid(List<TurnReport.FleetGroup> groups, String empty) {
        List<FleetRow> rows = new ArrayList<>();
        for (TurnReport.FleetGroup group : groups) {
            for (int i = 0; i < group.ships().size(); i++) {
                TurnReport.Ships ships = group.ships().get(i);
                rows.add(new FleetRow(i == 0 ? group.destination() : "", ships.stage(), ships.fighters(), ships.transporters()));
            }
        }
        Grid<FleetRow> grid = new Grid<>();
        grid.addColumn(FleetRow::destination).setHeader("Planet").setFlexGrow(1);
        grid.addColumn(FleetRow::stage).setHeader(abbr("Stage")).setAutoWidth(true).setFlexGrow(0);
        number(grid, "FI", FleetRow::fighters);
        number(grid, "TR", FleetRow::transporters);
        grid.setItems(rows);
        grid.setAllRowsVisible(true);
        grid.setEmptyStateText(empty);
        grid.addClassName("turn-report-grid");
        return grid;
    }

    // --- GNP (Main Flow step 5, BR-02) ------------------------------------------------------

    private static Component gnp(TurnReport report) {
        Grid<TurnReport.Gnp> grid = new Grid<>();
        grid.addColumn(TurnReport.Gnp::position).setHeader("Pos.").setAutoWidth(true).setFlexGrow(0).setFrozen(true);
        grid.addColumn(g -> g.playerNumber() + " " + g.rulerName()).setHeader("Empire").setAutoWidth(true).setFlexGrow(1).setFrozen(true);
        for (int i = 0; i < GNP_CATEGORIES.size(); i++) {
            int category = i;
            number(grid, GNP_CATEGORIES.get(i), g -> g.ranks().get(category));
        }
        grid.addColumn(g -> gnpText(g.gnp())).setHeader(abbr("GNP")).setAutoWidth(true).setFlexGrow(0)
                .setTextAlign(ColumnTextAlign.END).setPartNameGenerator(g -> "gnp-cell");
        grid.setItems(report.gnp());
        grid.setAllRowsVisible(true);
        grid.setPartNameGenerator(g -> g.playerNumber() == report.playerNumber() ? "own-row" : null);
        grid.setEmptyStateText("No GNP table for this turn.");
        grid.addClassName("turn-report-grid");
        return section(new Paragraph("Rank of every empire in each category; 1 is best. The values behind the ranks stay secret."), grid);
    }

    public static String gnpText(BigDecimal gnp) {
        return gnp.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    // --- Combat (Main Flow step 8) ----------------------------------------------------------

    private static Component combat(TurnReport report) {
        Div content = section();
        for (TurnReport.Combat combat : report.combats()) {
            Grid<TurnReport.Participant> grid = new Grid<>();
            grid.addColumn(TurnReport.Participant::empire).setHeader("Empire").setFlexGrow(1);
            grid.addColumn(TurnReport.Participant::stance).setHeader("Side").setAutoWidth(true).setFlexGrow(0);
            number(grid, "FI", TurnReport.Participant::fighters);
            number(grid, "TR", TurnReport.Participant::transporters);
            grid.addColumn(TurnReport.Participant::fightersLost).setHeader("FI lost").setAutoWidth(true).setFlexGrow(0).setTextAlign(ColumnTextAlign.END);
            grid.addColumn(TurnReport.Participant::transportersLost).setHeader("TR lost").setAutoWidth(true).setFlexGrow(0).setTextAlign(ColumnTextAlign.END);
            grid.setItems(combat.participants());
            grid.setAllRowsVisible(true);
            grid.addClassName("turn-report-grid");
            content.add(new H3(combat.planet()),
                    new Paragraph("Owner: " + combat.owner() + " · PDU: " + combat.pdu() + ". " + combat.result()), grid);
        }
        return content;
    }

    // --- Intelligence (Main Flow steps 9 and 10) --------------------------------------------

    private static Component intelligence(TurnReport report) {
        Div content = section();
        if (!report.allies().isEmpty()) {
            content.add(new H2("Ally reports"));
            int threshold = 2 * report.turnNumber() + 10; // BR-03
            for (TurnReport.Ally ally : report.allies()) {
                content.add(new H3(ally.playerNumber() + " " + ally.rulerName()),
                        relationGrid(ally.relations(), ally.playerNumber()),
                        new Paragraph("Fleets with at least " + threshold + " fighters per planet:"),
                        fleetGrid(ally.fleets(), "No fleets above the reporting threshold."));
            }
        }
        if (!report.spyReports().isEmpty()) {
            content.add(new H2("Spy reports"),
                    new Paragraph("Each spied planet as it was at the end of the previous turn."),
                    planetGrid(report.spyReports()));
        }
        if (!report.messages().isEmpty()) {
            content.add(new H2("Secret messages"));
            for (TurnReport.Message message : report.messages()) {
                Article article = new Article(new H3((message.express() ? "Express · " : "") + "From " + message.sender()),
                        new Paragraph(message.body()));
                article.addClassName("turn-report-message");
                if (message.realSender() != null) { // UC-007 BR-04
                    article.addComponentAtIndex(1, hiddenIdentity("Sent by " + message.realSender()));
                }
                content.add(article);
            }
        }
        return content;
    }

    // --- Galactic Media (Main Flow step 11, BR-06) ------------------------------------------

    private static Component media(TurnReport report) {
        Div content = section();
        if (report.news().isEmpty()) {
            content.add(new Paragraph("No news this turn."));
        }
        for (TurnReport.News item : report.news()) {
            Span source = new Span(item.source());
            source.addClassName("turn-report-news-source");
            Paragraph body = new Paragraph(item.body());
            Article article = new Article(source, body);
            article.addClassName("turn-report-news");
            if (item.author() != null) { // UC-007 BR-04
                article.addComponentAtIndex(1, hiddenIdentity("Written by " + item.author()));
            }
            content.add(article);
        }
        return content;
    }

    // --- Helpers ----------------------------------------------------------------------------

    /** What only the game master sees (UC-007 BR-04). */
    private static Span hiddenIdentity(String text) {
        Span span = new Span(text + " · only you see this");
        span.addClassName("turn-report-gm-identity");
        return span;
    }

    /** An abbreviation with its glossary text as tooltip (UI Surface). */
    static Span abbr(String abbreviation) {
        Span span = new Span(abbreviation);
        String meaning = GLOSSARY.get(abbreviation);
        if (meaning != null) {
            Tooltip.forComponent(span).withText(meaning);
            span.getElement().setAttribute("aria-label", abbreviation + ": " + meaning);
            span.addClassName("abbr");
        }
        return span;
    }

    private static Div section(Component... components) {
        Div div = new Div(components);
        div.addClassName("turn-report-section");
        return div;
    }
}
