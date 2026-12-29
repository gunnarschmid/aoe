package com.nassoman.aoe.galaxymap;

import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.select.Select;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * UC-035 AF-6: the game master's galaxy map, the whole galaxy (BR-08) or as one player sees it.
 * Without a turn number it shows the latest evaluated turn; {@code ?as=N} picks the player.
 */
@Route(value = "games/:gameNumber(\\d+)/admin/map/:turn?(\\d+)", autoLayout = false)
@PermitAll
public class GmGalaxyMapView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    static final String NOT_STARTED = "The map is available once the game has started.";
    static final String WHOLE_GALAXY = "Whole galaxy";
    static final String OUT_OF_GAME = "This empire was not in the game in this turn.";
    static final String AS_PARAMETER = "as";

    private final GalaxyMapService service;
    private final AuthenticationContext authentication;
    private String title = "Galaxy map | Ashes of Empire";

    public GmGalaxyMapView(GalaxyMapService service, AuthenticationContext authentication) {
        this.service = service;
        this.authentication = authentication;
        useWideColumn();
        addClassName("turn-report-page");
        addClassName("galaxy-map-page");
    }

    public static RouteParameters of(int gameNumber) {
        return new RouteParameters("gameNumber", String.valueOf(gameNumber));
    }

    static RouteParameters of(int gameNumber, int turn) {
        return new RouteParameters(Map.of("gameNumber", String.valueOf(gameNumber), "turn", String.valueOf(turn)));
    }

    @Override
    public String getPageTitle() {
        return title;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        clearContent();
        int gameNumber = event.getRouteParameters().getInteger("gameNumber").orElse(0);
        Integer turn = event.getRouteParameters().getInteger("turn").orElse(null);
        Integer asPlayer = event.getLocation().getQueryParameters().getSingleParameter(AS_PARAMETER)
                .filter(s -> s.matches("[1-8]")).map(Integer::valueOf).orElse(null);
        String username = authentication.getPrincipalName().orElse(null);
        switch (service.gameMasterAccess(gameNumber, username)) {
            case NONE -> event.rerouteToError(NotFoundException.class); // AF-1
            case NOT_STARTED -> notStarted(gameNumber); // AF-5
            case ALLOWED -> {
                Optional<GalaxyMap> whole = service.forGameMaster(gameNumber, username, turn, null);
                if (whole.isEmpty()) {
                    event.rerouteToError(NotFoundException.class); // AF-1: the turn is not evaluated
                    return;
                }
                show(whole.get(), asPlayer == null ? Optional.of(whole.get())
                        : service.forGameMaster(gameNumber, username, whole.get().turnNumber(), asPlayer), asPlayer);
            }
        }
    }

    private void notStarted(int gameNumber) {
        title = "Galaxy map · Game " + gameNumber + " | Ashes of Empire";
        Paragraph text = new Paragraph(NOT_STARTED);
        text.addClassName("game-read-only-note");
        addContent(new H1("Galaxy map"), text, footer(gameNumber));
    }

    private void show(GalaxyMap whole, Optional<GalaxyMap> shown, Integer asPlayer) {
        int gameNumber = whole.gameNumber();
        title = "Galaxy map · Game " + gameNumber + " | Ashes of Empire";
        H1 heading = new H1("Galaxy map, turn " + whole.turnNumber());
        Paragraph subtitle = new Paragraph("Game " + gameNumber + " · as the game master");
        subtitle.addClassName("turn-report-subtitle");
        Div header = new Div(heading, subtitle);
        header.addClassName("turn-report-header");

        Select<Integer> turnSelect = new Select<>();
        turnSelect.setLabel("Turn");
        turnSelect.setItems(whole.turns().reversed());
        turnSelect.setItemLabelGenerator(n -> "Turn " + n);
        turnSelect.setValue(whole.turnNumber());
        turnSelect.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                navigate(gameNumber, e.getValue(), asPlayer);
            }
        });
        turnSelect.addClassName("turn-report-select");

        List<Integer> views = new ArrayList<>();
        views.add(0);
        whole.empires().forEach(e -> views.add(e.playerNumber()));
        Select<Integer> viewSelect = new Select<>();
        viewSelect.setLabel("View");
        viewSelect.setItems(views);
        viewSelect.setItemLabelGenerator(n -> n == 0 ? WHOLE_GALAXY : "As player " + n + " sees it ("
                + whole.empires().stream().filter(e -> e.playerNumber() == n).findFirst()
                .map(GalaxyMap.Empire::rulerName).orElse("Player " + n) + ")");
        viewSelect.setValue(asPlayer == null ? 0 : asPlayer);
        viewSelect.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                navigate(gameNumber, whole.turnNumber(), e.getValue() == 0 ? null : e.getValue());
            }
        });
        viewSelect.addClassName("galaxy-map-view-select");
        Div selects = new Div(turnSelect, viewSelect);
        selects.addClassName("galaxy-map-selects");
        Div bar = new Div(selects);
        bar.addClassName("turn-report-bar");
        addContent(header, bar);

        if (shown.isPresent()) {
            if (asPlayer != null) {
                Paragraph note = new Paragraph("Read-only: the map exactly as player " + asPlayer + " sees it.");
                note.addClassName("game-read-only-note");
                addContent(note);
            }
            addContent(new GalaxyMapPanel(shown.get(), null, null));
        } else {
            Paragraph out = new Paragraph(OUT_OF_GAME);
            out.addClassName("game-read-only-note");
            addContent(out);
        }
        addContent(footer(gameNumber));
    }

    private void navigate(int gameNumber, int turn, Integer asPlayer) {
        QueryParameters query = asPlayer == null ? QueryParameters.empty()
                : QueryParameters.of(AS_PARAMETER, String.valueOf(asPlayer));
        getUI().ifPresent(ui -> ui.navigate(GmGalaxyMapView.class, of(gameNumber, turn), query));
    }

    private Div footer(int gameNumber) {
        Div footer = new Div(new RouterLink("Back to the game", GameAdminView.class, GameAdminView.game(gameNumber)),
                new Button("Log out", e -> authentication.logout()));
        footer.addClassName("public-page-footer");
        return footer;
    }
}
