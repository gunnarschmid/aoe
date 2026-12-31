package com.nassoman.aoe.fame;

import com.nassoman.aoe.i18n.Texts;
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
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;

import java.util.List;

/**
 * UC-023 UI Surface: all players of all games with their final GNP, best first.
 */
@Route(value = "hall-of-fame", autoLayout = false)
@PermitAll
public class HallOfFameView extends PublicPage implements HasDynamicTitle {

    static final String EMPTY = "fame.empty";
    static final String EXPLANATION = "fame.explanation";

    public HallOfFameView(HallOfFameService service, AuthenticationContext authentication) {
        useWideColumn();
        addClassName("fame-page");
        addContent(new H1("Hall of Fame"));
        List<FameEntry> entries = service.hallOfFame();
        if (entries.isEmpty()) {
            addContent(new Paragraph(getTranslation(EMPTY)));
        } else {
            Paragraph explanation = new Paragraph(getTranslation(EXPLANATION));
            explanation.addClassName("fame-explanation");
            addContent(explanation, grid(entries));
        }
        Div footer = new Div(new RouterLink(getTranslation("common.backToStart"), StartView.class),
                new Button(getTranslation("common.logOut"), e -> authentication.logout()));
        footer.addClassName("public-page-footer");
        addContent(footer);
    }

    @Override
    public String getPageTitle() {
        return getTranslation("fame.pageTitle");
    }

    private static Grid<FameEntry> grid(List<FameEntry> entries) {
        Grid<FameEntry> grid = new Grid<>();
        grid.addClassName("fame-grid");
        grid.addColumn(FameEntry::username).setHeader(Texts.t("fame.column.player")).setAutoWidth(true).setFlexGrow(1);
        grid.addColumn(e -> TurnReportView.gnpText(e.finalGnp())).setHeader(Texts.t("fame.column.finalGnp")).setAutoWidth(true).setFlexGrow(0)
                .setTextAlign(ColumnTextAlign.END);
        grid.addColumn(FameEntry::finalRank).setHeader(Texts.t("fame.column.place")).setAutoWidth(true).setFlexGrow(0)
                .setTextAlign(ColumnTextAlign.END);
        grid.addColumn(FameEntry::rulerName).setHeader(Texts.t("fame.column.ruler")).setAutoWidth(true).setFlexGrow(1);
        grid.addComponentColumn(e -> new RouterLink(Texts.t("fame.gameTitle", e.gameNumber(), e.gameName()), FinalStandingsView.class,
                FinalStandingsView.of(e.gameNumber()))).setHeader(Texts.t("fame.column.game")).setAutoWidth(true).setFlexGrow(1);
        grid.addComponentColumn(HallOfFameView::victory).setHeader(Texts.t("fame.column.victory")).setAutoWidth(true).setFlexGrow(0);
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
            case PLANET_VICTORY -> Texts.t("fame.victory.planetVictory");
            case TURN_LIMIT -> Texts.t("fame.victory.turnLimit");
            case MAJORITY_ABORT -> Texts.t("fame.victory.majorityAbort");
            case GM_ABORT -> Texts.t("fame.victory.gmAbort");
        };
    }
}
