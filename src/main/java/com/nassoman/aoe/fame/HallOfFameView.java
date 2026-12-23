package com.nassoman.aoe.fame;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.EndReason;
import com.nassoman.aoe.report.TurnReportView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;

import java.util.List;

/**
 * UC-023 UI Surface: all players of all games with their final GNP, best first.
 */
@Route(value = "hall-of-fame", autoLayout = false)
@PageTitle("Hall of Fame | Ashes of Empire")
@PermitAll
public class HallOfFameView extends PublicPage {

    static final String EMPTY = "No game has ended with a result yet.";
    static final String EXPLANATION = "Every player of every ended game, by final GNP: the average of the 12 GNP ranks, 1 is best.";

    public HallOfFameView(HallOfFameService service, AuthenticationContext authentication) {
        useWideColumn();
        addClassName("fame-page");
        addContent(new H1("Hall of Fame"));
        List<FameEntry> entries = service.hallOfFame();
        if (entries.isEmpty()) {
            addContent(new Paragraph(EMPTY));
        } else {
            Paragraph explanation = new Paragraph(EXPLANATION);
            explanation.addClassName("fame-explanation");
            addContent(explanation, grid(entries));
        }
        Div footer = new Div(new RouterLink("Back to start", StartView.class),
                new Button("Log out", e -> authentication.logout()));
        footer.addClassName("public-page-footer");
        addContent(footer);
    }

    private static Grid<FameEntry> grid(List<FameEntry> entries) {
        Grid<FameEntry> grid = new Grid<>();
        grid.addClassName("fame-grid");
        grid.addColumn(FameEntry::username).setHeader("Player").setAutoWidth(true).setFlexGrow(1);
        grid.addColumn(e -> TurnReportView.gnpText(e.finalGnp())).setHeader("Final GNP").setAutoWidth(true).setFlexGrow(0)
                .setTextAlign(ColumnTextAlign.END);
        grid.addColumn(FameEntry::finalRank).setHeader("Place").setAutoWidth(true).setFlexGrow(0)
                .setTextAlign(ColumnTextAlign.END);
        grid.addColumn(FameEntry::rulerName).setHeader("Ruler").setAutoWidth(true).setFlexGrow(1);
        grid.addComponentColumn(e -> new RouterLink("Game " + e.gameNumber() + ": " + e.gameName(), FinalStandingsView.class,
                FinalStandingsView.of(e.gameNumber()))).setHeader("Game").setAutoWidth(true).setFlexGrow(1);
        grid.addComponentColumn(HallOfFameView::victory).setHeader("Victory").setAutoWidth(true).setFlexGrow(0);
        grid.setItems(entries);
        grid.setAllRowsVisible(true);
        return grid;
    }

    static Span victory(FameEntry entry) {
        Span span = new Span(entry.winner() ? victoryLabel(entry.victory()) : "");
        if (entry.winner()) {
            span.addClassName("fame-victory");
        }
        return span;
    }

    static String victoryLabel(EndReason reason) {
        return switch (reason) {
            case PLANET_VICTORY -> "Winner (planet victory)";
            case TURN_LIMIT -> "Winner (turn limit)";
            case MAJORITY_ABORT -> "Winner (ended early)";
            case GM_ABORT -> "Winner (ended by the GM)";
        };
    }
}
