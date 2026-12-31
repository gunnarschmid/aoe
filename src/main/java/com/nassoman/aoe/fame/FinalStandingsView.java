package com.nassoman.aoe.fame;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.report.TurnReportView;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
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
 * UC-023 UI Surface: the final standings of an ended game, for every logged-in user.
 */
@Route(value = "games/:gameNumber(\\d+)/standings", autoLayout = false)
@PermitAll
public class FinalStandingsView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    static final String CANCELLED = "fame.cancelled";
    static final String NONE_RECORDED = "fame.noneRecorded";

    private final HallOfFameService service;
    private final AuthenticationContext authentication;
    private String title;

    public FinalStandingsView(HallOfFameService service, AuthenticationContext authentication) {
        this.service = service;
        this.authentication = authentication;
        useWideColumn();
        addClassName("fame-page");
    }

    public static RouteParameters of(int gameNumber) {
        return new RouteParameters("gameNumber", String.valueOf(gameNumber));
    }

    @Override
    public String getPageTitle() {
        return title == null ? getTranslation("fame.standings.pageTitle") : title;
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<GameStandings> standings = event.getRouteParameters().getInteger("gameNumber").flatMap(service::standings);
        if (standings.isEmpty()) {
            event.rerouteToError(NotFoundException.class); // a running game has no final standings yet
            return;
        }
        show(standings.get());
    }

    private void show(GameStandings game) {
        clearContent();
        title = getTranslation("fame.standings.pageTitleGame", game.gameNumber());
        H1 heading = new H1(getTranslation("fame.gameTitle", game.gameNumber(), game.gameName()));
        Paragraph subtitle = new Paragraph(getTranslation("fame.standings.subtitle",
                game.result() == null ? getTranslation("fame.standings.ended") : game.result(), game.turns(),
                BrowserTime.format(game.endedAt())));
        subtitle.addClassName("fame-subtitle");
        addContent(heading, subtitle);
        if (game.gmMessage() != null) { // UC-003 UI Surface
            Paragraph notice = new Paragraph(GameStandings.notice(BrowserTime.format(game.endedAt()), game.gmMessage()));
            notice.addClassName("game-end-notice");
            addContent(notice);
        }
        if (game.entries().isEmpty()) {
            addContent(new Paragraph(getTranslation(game.result() == null ? NONE_RECORDED : CANCELLED)));
        } else {
            addContent(grid(game));
        }
        Div links = new Div(new RouterLink("Hall of Fame", HallOfFameView.class), // UC-036 BR-02: a name
                new RouterLink(getTranslation("common.backToStart"), StartView.class));
        links.addClassName("fame-footer-links");
        Div footer = new Div(links, new Button(getTranslation("common.logOut"), e -> authentication.logout()));
        footer.addClassName("public-page-footer");
        addContent(footer);
    }

    private static Grid<FameEntry> grid(GameStandings game) {
        Grid<FameEntry> grid = new Grid<>();
        grid.addClassName("fame-grid");
        grid.addColumn(FameEntry::finalRank).setHeader(Texts.t("fame.column.place")).setAutoWidth(true).setFlexGrow(0)
                .setTextAlign(ColumnTextAlign.END);
        grid.addColumn(FameEntry::rulerName).setHeader(Texts.t("fame.column.ruler")).setAutoWidth(true).setFlexGrow(1);
        grid.addColumn(FameEntry::empireName).setHeader(Texts.t("fame.column.empire")).setAutoWidth(true).setFlexGrow(1);
        grid.addColumn(FameEntry::username).setHeader(Texts.t("fame.column.player")).setAutoWidth(true).setFlexGrow(1);
        grid.addColumn(e -> TurnReportView.gnpText(e.finalGnp())).setHeader(Texts.t("fame.column.finalGnp")).setAutoWidth(true).setFlexGrow(0)
                .setTextAlign(ColumnTextAlign.END);
        grid.addComponentColumn(HallOfFameView::victory).setHeader(Texts.t("fame.column.victory")).setAutoWidth(true).setFlexGrow(0);
        grid.setItems(game.entries());
        grid.setAllRowsVisible(true);
        grid.setPartNameGenerator(e -> e.winner() ? "fame-winner" : null);
        return grid;
    }
}
