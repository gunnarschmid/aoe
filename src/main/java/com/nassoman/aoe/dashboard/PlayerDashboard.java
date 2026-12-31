package com.nassoman.aoe.dashboard;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.report.TurnReportView;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.waitinglist.OwnEntry;
import com.nassoman.aoe.waitinglist.WaitingListOverview;
import com.nassoman.aoe.waitinglist.WaitingListView;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.RouterLink;

import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * The player dashboard on the start page (UC-005): one card per game, leading to its latest
 * turn report (step 5–6), with "Leave game" on running games (UC-024 AF-1), and the player's
 * waiting-list entries (step 4).
 */
public class PlayerDashboard extends Div {

    /** Text keys (UC-036). */
    public static final String NO_GAMES = "dashboard.noGames";
    public static final String ORDERS_DUE = "dashboard.ordersDue";
    public static final String LEAVE_GAME = "dashboard.leaveGame";

    /**
     * @param onLeave called when the player clicks "Leave game" on a running game (UC-024 AF-1);
     *                the caller asks for confirmation
     */
    public PlayerDashboard(List<DashboardGame> games, WaitingListOverview waiting, Consumer<DashboardGame> onLeave) {
        addClassName("dashboard");
        add(new H2(Texts.t("dashboard.yourGames")));
        if (games.isEmpty()) {
            // AF-1
            Paragraph empty = new Paragraph(Texts.t(NO_GAMES) + " ");
            empty.add(new RouterLink(Texts.t("dashboard.joinWaitingList"), WaitingListView.class));
            empty.addClassName("dashboard-empty");
            add(empty);
        } else {
            Div cards = new Div();
            cards.addClassName("dashboard-games");
            games.forEach(game -> cards.add(card(game, onLeave)));
            add(cards);
        }
        List<String> entries = waitingEntries(waiting);
        if (!entries.isEmpty()) {
            Div section = new Div();
            section.addClassName("dashboard-waiting");
            entries.forEach(text -> section.add(new Paragraph(text)));
            section.add(new RouterLink(Texts.t("dashboard.manageWaitingLists"), WaitingListView.class));
            add(new H2(Texts.t("dashboard.waitingLists")), section);
        }
    }

    /** The card: the link to the latest report and, for a running game, its actions. */
    private static Component card(DashboardGame game, Consumer<DashboardGame> onLeave) {
        RouterLink card = new RouterLink(TurnReportView.class, TurnReportView.latest(game.gameNumber()));
        card.addClassName("dashboard-game");
        Div box = new Div(card);
        box.addClassName("dashboard-game-box");

        Div head = new Div();
        head.addClassName("dashboard-game-head");
        Span title = new Span(Texts.t("dashboard.gameTitle", game.gameNumber(), game.name()));
        title.addClassName("dashboard-game-title");
        head.add(title);
        if (game.ordersDue()) {
            // BR-03
            card.addClassName("orders-due");
            box.addClassName("orders-due");
            head.add(badge(Texts.t(ORDERS_DUE)));
        }
        Span ruler = new Span(Texts.t("dashboard.rulerPlayer", game.rulerName(), game.playerNumber()));
        ruler.addClassName("dashboard-game-ruler");

        Div facts = new Div();
        facts.addClassName("dashboard-game-facts");
        facts.add(fact(Texts.t("dashboard.status"), statusLabel(game), "status"),
                fact(Texts.t("dashboard.turn"), String.valueOf(game.currentTurn()), "turn"));
        if (game.playing()) {
            facts.add(fact(Texts.t("dashboard.orders"), ordersLabel(game), "orders"));
        }
        facts.add(fact(Texts.t("dashboard.gnpPosition"), game.gnpPosition() == null ? "–" : String.valueOf(game.gnpPosition()), "gnp"));
        if (game.playing()) { // BR-02: a seat the player left is read-only
            facts.add(fact(Texts.t("dashboard.deadline"), !game.turnOpen() ? Texts.t("dashboard.beingEvaluated") : game.earlyStart() != null
                    ? Texts.t("dashboard.evaluatedEarly", BrowserTime.format(game.earlyStart())) // UC-020 AF-2
                    : BrowserTime.format(game.deadline()), "deadline"));
        }
        card.add(head, ruler, facts);
        if (game.playing() && onLeave != null) {
            // UC-024 AF-1: a button can't sit inside the link, so the actions get a row of their own
            Button leave = new Button(Texts.t(LEAVE_GAME), e -> onLeave.accept(game));
            leave.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.ERROR, ButtonVariant.SMALL);
            leave.getElement().setAttribute("aria-label", Texts.t("dashboard.leaveGameAria", game.gameNumber(), game.name()));
            Div actions = new Div(leave);
            actions.addClassName("dashboard-game-actions");
            box.add(actions);
        }
        return box;
    }

    public static String statusLabel(DashboardGame game) {
        return switch (game.empireStatus()) {
            case RESIGNED -> Texts.t("dashboard.status.resigned");
            case ELIMINATED -> Texts.t("dashboard.status.eliminated");
            default -> Texts.t(game.gameStatus() == GameStatus.ENDED ? "dashboard.status.ended" : "dashboard.status.running");
        };
    }

    static String ordersLabel(DashboardGame game) {
        if (!game.turnOpen()) {
            return "–";
        }
        if (game.orders() == null) {
            return Texts.t("dashboard.orders.noneYet");
        }
        return switch (game.orders()) {
            case DRAFT -> Texts.t("dashboard.orders.draft");
            case SUBMITTED -> Texts.t("dashboard.orders.submitted");
            case PROCESSED -> Texts.t("dashboard.orders.processed");
        };
    }

    private static List<String> waitingEntries(WaitingListOverview overview) {
        return overview.own().values().stream()
                .sorted(Comparator.comparing(OwnEntry::listType))
                .map(entry -> Texts.t(entry.listType() == WaitingListType.NEW_GAME ? "dashboard.waiting.newGame" : "dashboard.waiting.standBy",
                        entry.position(), overview.waiting(entry.listType())))
                .toList();
    }

    private static Span badge(String text) {
        Span badge = new Span(text);
        badge.addClassName("dashboard-badge");
        return badge;
    }

    private static Div fact(String label, String value, String key) {
        Span l = new Span(label);
        l.addClassName("dashboard-fact-label");
        Span v = new Span(value);
        v.addClassName("dashboard-fact-value");
        Div fact = new Div(l, v);
        fact.addClassNames("dashboard-fact", "dashboard-fact-" + key);
        return fact;
    }
}
