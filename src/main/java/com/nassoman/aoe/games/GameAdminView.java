package com.nassoman.aoe.games;

import com.nassoman.aoe.fame.FinalStandingsView;
import com.nassoman.aoe.i18n.Texts;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.nassoman.aoe.bots.BotTypes;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.seats.SeatService;
import com.nassoman.aoe.seats.SeatResult;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.media.GalacticMediaView;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.dialog.Dialog;
import com.nassoman.aoe.turns.TurnManagementView;
import com.nassoman.aoe.galaxymap.GmGalaxyMapView;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import org.springframework.dao.DataAccessException;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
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

import java.util.Map;
import java.util.Optional;

/**
 * The administration page of one game (UC-011 UI Surface): its game master, or the
 * admin read-only (BR-09).
 */
@Route(value = "games/:gameNumber(\\d+)/admin", autoLayout = false)
@PermitAll
public class GameAdminView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    public static final String END_FAILED = "games.end.failed";
    /** A key: show it with {@code getTranslation(READ_ONLY_NOTE)}. */
    public static final String READ_ONLY_NOTE = "games.readOnlyNote";

    private final GameSetupService service;
    private final SeatService seats;
    private final NeutralStrategyService neutral;
    private final NeutralStrategies strategies;
    private final GameEndService ending;
    private final GameEmpiresService empireService;
    private final AuthenticationContext authentication;
    private final GameMasterReplacement replacement;
    private final BotTypes botTypes;
    private String title = Texts.t("games.admin.pageTitle");
    private int gameNumberShown;

    public GameAdminView(GameSetupService service, SeatService seats, NeutralStrategyService neutral,
                         NeutralStrategies strategies, GameEndService ending, GameEmpiresService empireService,
                         AuthenticationContext authentication, GameMasterReplacement replacement, BotTypes botTypes) {
        this.replacement = replacement;
        this.botTypes = botTypes;
        this.empireService = empireService;
        this.ending = ending;
        this.service = service;
        this.seats = seats;
        this.neutral = neutral;
        this.strategies = strategies;
        this.authentication = authentication;
        useWideColumn();
        addClassName("game-admin-page"); // UC-007: room for all columns of the empires
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<Integer> number = event.getRouteParameters().getInteger("gameNumber");
        Optional<GameRole> role = number.flatMap(n ->
                service.role(n, authentication.getPrincipalName().orElse(null), authentication.hasRole("ADMIN")));
        Optional<GameOverview> game = role.flatMap(r -> service.overview(number.get()));
        if (game.isEmpty()) {
            event.rerouteToError(NotFoundException.class); // BR-09
            return;
        }
        show(game.get(), role.get());
    }

    @Override
    public String getPageTitle() {
        return title;
    }

    public static RouteParameters game(int gameNumber) {
        return new RouteParameters("gameNumber", String.valueOf(gameNumber));
    }

    private void show(GameOverview game, GameRole role) {
        clearContent();
        gameNumberShown = game.gameNumber();
        title = getTranslation("games.admin.pageTitleNumber", game.gameNumber());
        addContent(new H1(getTranslation("games.admin.heading", game.gameNumber(), game.name())));
        if (!role.canChange()) {
            Paragraph note = new Paragraph(getTranslation(READ_ONLY_NOTE));
            note.addClassName("game-read-only-note");
            addContent(note);
        }

        DescriptionList facts = new DescriptionList();
        facts.addClassName("game-facts");
        fact(facts, getTranslation("games.fact.status"), GamesView.statusLabel(game.status()));
        if (role == GameRole.ADMIN_READ_ONLY && game.status() != GameStatus.ENDED) { // UC-033 UI Surface
            Button replace = new Button(getTranslation("games.admin.replaceGameMaster"), e -> replaceGameMaster(game));
            replace.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
            replace.addClassName("replace-game-master");
            facts.add(new DescriptionList.Term(getTranslation("games.fact.gameMaster")),
                    new DescriptionList.Description(new Span(game.gameMaster()), replace));
        } else {
            fact(facts, getTranslation("games.fact.gameMaster"), game.gameMaster());
        }
        if (game.status() != GameStatus.SETUP) {
            if (game.status() == GameStatus.ENDED) {
                fact(facts, getTranslation("games.fact.turnsPlayed"), String.valueOf(game.lastEvaluatedTurn()));
            } else {
                fact(facts, getTranslation("games.fact.turn"), turnLabel(game));
            }
            if (game.result() != null) {
                fact(facts, getTranslation("games.fact.result"), game.result());
            } else {
                fact(facts, getTranslation("games.fact.nextDeadline"), BrowserTime.format(game.deadline()));
            }
            fact(facts, getTranslation("games.fact.daysBetweenTurns"), String.valueOf(game.turnIntervalDays()));
            fact(facts, getTranslation("games.fact.earlyEvaluation"),
                    getTranslation(game.earlyEvaluation() ? "games.fact.on" : "games.fact.off"));
            fact(facts, getTranslation("games.fact.neutralPlanets"), game.neutralStrategy());
        }
        addContent(facts);

        if (game.status() == GameStatus.SETUP) {
            addContent(new Paragraph(getTranslation("games.admin.waitsForPlayers")));
            Button setUp = new Button(getTranslation("games.admin.setUp"), e -> getUI().ifPresent(ui ->
                    ui.navigate(GameSetupView.class, game(game.gameNumber()))));
            setUp.addThemeVariants(ButtonVariant.PRIMARY);
            Div actions = new Div(setUp);
            actions.addClassName("public-page-actions");
            addContent(actions); // the admin opens the set-up page read-only (BR-09)
        } else {
            if (game.status() == GameStatus.ACTIVE) {
                Button manage = new Button(getTranslation("games.admin.manageTurn"), e -> getUI().ifPresent(ui ->
                        ui.navigate(TurnManagementView.class, TurnManagementView.game(game.gameNumber())))); // UC-020
                manage.addThemeVariants(ButtonVariant.PRIMARY);
                Button media = new Button("Galactic Media", e -> getUI().ifPresent(ui ->
                        ui.navigate(GalacticMediaView.class, GalacticMediaView.game(game.gameNumber())))); // UC-025
                Div actions = new Div(manage, media);
                if (role.canChange()) { // UC-035 AF-6
                    actions.add(mapButton(game.gameNumber()));
                }
                Optional<NeutralSetting> setting = neutral.setting(game.gameNumber(), username(), authentication.hasRole("ADMIN"));
                if (role.canChange()) {
                    setting.ifPresent(n -> actions.add(strategyButton(n))); // UC-026
                    actions.add(endButton()); // UC-003
                }
                actions.addClassName("public-page-actions");
                addContent(actions);
                addContent(new H2(getTranslation("games.admin.empires")), empires(game, role.canChange(), standings(game, role)));
                setting.filter(n -> !n.draws().isEmpty()).ifPresent(n -> addContent(new H2(getTranslation("games.fact.neutralPlanets")), draws(n)));
            } else {
                if (game.status() == GameStatus.ENDED) { // UC-023 UI Surface
                    RouterLink standingsLink = new RouterLink(getTranslation("games.admin.finalStandings"), FinalStandingsView.class,
                            FinalStandingsView.of(game.gameNumber()));
                    standingsLink.addClassName("game-standings-link");
                    addContent(standingsLink);
                }
                if (role.canChange()) { // UC-035 AF-6
                    Div actions = new Div(mapButton(game.gameNumber()));
                    actions.addClassName("public-page-actions");
                    addContent(actions);
                }
                addContent(new H2(getTranslation("games.admin.empires")), empires(game, false, standings(game, role)));
            }
        }
        addContent(footer(role));
    }

    /** UC-035 AF-6 */
    private Button mapButton(int gameNumber) {
        Button map = new Button(getTranslation("games.admin.galaxyMap"), e -> getUI().ifPresent(ui ->
                ui.navigate(GmGalaxyMapView.class, GmGalaxyMapView.of(gameNumber))));
        map.addClassName("game-map-button");
        return map;
    }

    /** UC-003 trigger. */
    private Button endButton() {
        Button button = new Button(getTranslation("games.admin.endGame"), e -> ending.check(gameNumber(), username()).ifPresentOrElse(
                message -> notifyError(message), this::endDialog)); // AF-2 … AF-4
        button.addThemeVariants(ButtonVariant.ERROR);
        button.addClassName("game-end-button");
        return button;
    }

    /** UC-003 Main Flow steps 1–2, AF-1, AF-5. */
    private void endDialog() {
        Dialog dialog = new Dialog(getTranslation("games.end.dialogTitle", gameNumber()));
        dialog.addClassName("game-end-dialog");
        RadioButtonGroup<GameEndService.Choice> choice = new RadioButtonGroup<>(getTranslation("games.end.how"));
        choice.setItems(GameEndService.Choice.values());
        choice.setRenderer(new ComponentRenderer<>(GameAdminView::endOption));
        choice.setValue(GameEndService.Choice.WITH_RESULT);
        choice.addClassName("game-end-choice");
        TextArea reason = new TextArea(getTranslation("games.end.reason"));
        reason.setHelperText(getTranslation("games.end.reasonHelp"));
        reason.setRequired(true);
        reason.setMaxLength(GameEndService.MAX_REASON);
        reason.addClassName("game-end-reason");
        Paragraph warning = new Paragraph(getTranslation("games.end.warning"));
        warning.addClassName("game-end-warning");
        dialog.add(choice, reason, warning);

        Button confirm = new Button(getTranslation("games.admin.endGame"), e -> {
            GameEndService.Result result;
            try {
                result = ending.end(gameNumber(), username(), choice.getValue(), reason.getValue());
            } catch (DataAccessException ex) {
                notifyError(getTranslation(END_FAILED)); // AF-5
                return;
            }
            switch (result) {
                case GameEndService.Result.Done done -> {
                    dialog.close();
                    Notification.show(done.message(), 5000, Notification.Position.BOTTOM_START)
                            .addThemeVariants(NotificationVariant.SUCCESS);
                    getUI().ifPresent(ui -> ui.refreshCurrentRoute(false)); // Main Flow step 8
                }
                case GameEndService.Result.Rejected rejected -> {
                    if (rejected.message().equals(Texts.t(GameEndService.REASON_REQUIRED))
                            || rejected.message().equals(GameEndService.reasonTooLong())) {
                        reason.setInvalid(true);
                        reason.setErrorMessage(rejected.message());
                    } else {
                        dialog.close();
                        notifyError(rejected.message());
                        getUI().ifPresent(ui -> ui.refreshCurrentRoute(false));
                    }
                }
            }
        });
        confirm.addThemeVariants(ButtonVariant.PRIMARY, ButtonVariant.ERROR);
        dialog.getFooter().add(new Button(getTranslation("games.back"), e -> dialog.close()), confirm); // AF-1
        dialog.open();
    }

    private static Component endOption(GameEndService.Choice choice) {
        boolean withResult = choice == GameEndService.Choice.WITH_RESULT;
        Span label = new Span(Texts.t(withResult ? "games.end.withResult" : "games.end.cancelGame"));
        label.addClassName("game-end-option-label");
        Span description = new Span(Texts.t(withResult ? "games.end.withResultDescription" : "games.end.cancelDescription"));
        description.addClassName("game-end-option-description");
        Div option = new Div(label, description);
        option.addClassName("game-end-option");
        return option;
    }

    private static void notifyError(String message) {
        Notification.show(message, 6000, Notification.Position.BOTTOM_START).addThemeVariants(NotificationVariant.ERROR);
    }

    /** UC-026 trigger; AF-2: disabled while the turn is being evaluated. */
    private Button strategyButton(NeutralSetting setting) {
        Button button = new Button(getTranslation("games.strategy.title"), e -> strategyDialog(setting));
        if (setting.evaluating()) {
            button.setEnabled(false);
            button.setTooltipText(getTranslation(NeutralStrategyService.EVALUATING_HINT));
        }
        return button;
    }

    /** Main Flow steps 1–2, AF-1. */
    private void strategyDialog(NeutralSetting setting) {
        Dialog dialog = new Dialog(getTranslation("games.strategy.title"));
        dialog.addClassName("game-strategy-dialog");
        RadioButtonGroup<String> choice = new RadioButtonGroup<>(getTranslation("games.fact.neutralPlanets"));
        choice.setItems(strategies.options());
        choice.setRenderer(new ComponentRenderer<>(key -> GameSetupView.strategyOption(strategies, key)));
        choice.setValue(setting.key());
        choice.addClassName("setup-strategies");
        Paragraph warning = new Paragraph(getTranslation(NeutralStrategyService.APPLIES_NEXT));
        warning.addClassName("game-strategy-warning");
        dialog.add(choice, warning);
        Button save = new Button(getTranslation("games.save"), e -> {
            dialog.close();
            NeutralStrategyService.Result result = neutral.change(gameNumber(), username(), choice.getValue());
            switch (result) {
                case NeutralStrategyService.Result.Done done -> Notification.show(done.message(), 5000,
                        Notification.Position.BOTTOM_START).addThemeVariants(NotificationVariant.SUCCESS);
                case NeutralStrategyService.Result.Rejected rejected -> Notification.show(rejected.message(), 6000,
                        Notification.Position.BOTTOM_START).addThemeVariants(NotificationVariant.ERROR);
                case NeutralStrategyService.Result.NotFound ignored -> { }
            }
            getUI().ifPresent(ui -> ui.refreshCurrentRoute(false));
        });
        save.addThemeVariants(ButtonVariant.PRIMARY);
        dialog.getFooter().add(new Button(getTranslation("games.cancel"), e -> dialog.close()), save);
        dialog.open();
    }

    /** Main Flow step 5 for RANDOM: GM only (BR-05). */
    private Component draws(NeutralSetting setting) {
        Paragraph note = new Paragraph(getTranslation("games.strategy.drawsNote", strategies.label(NeutralStrategies.RANDOM)));
        note.addClassName("game-strategy-note");
        Grid<NeutralSetting.Draw> grid = new Grid<>();
        grid.addClassName("game-neutral-draws");
        grid.addColumn(NeutralSetting.Draw::planetNumber).setHeader(getTranslation("games.col.no")).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(NeutralSetting.Draw::planetName).setHeader(getTranslation("games.col.planet")).setFlexGrow(1);
        grid.addColumn(NeutralSetting.Draw::strategy).setHeader(getTranslation("games.col.strategy")).setAutoWidth(true).setFlexGrow(0);
        grid.setItems(setting.draws());
        grid.setAllRowsVisible(true);
        return new Div(note, grid);
    }

    /** UC-033: the admin hands the game to another game master. */
    private void replaceGameMaster(GameOverview game) {
        new ReplaceGameMasterDialog(replacement, game.gameNumber(), game.gameMaster(), username(), result -> {
            String message = switch (result) {
                case GameMasterReplacement.Result.Done done -> done.message();
                case GameMasterReplacement.Result.Rejected rejected -> rejected.message();
            };
            Notification notification = Notification.show(message, 5000, Notification.Position.BOTTOM_START);
            if (result instanceof GameMasterReplacement.Result.Rejected) {
                notification.addThemeVariants(NotificationVariant.ERROR);
            }
            service.overview(game.gameNumber()).ifPresent(g -> show(g, GameRole.ADMIN_READ_ONLY));
        }).open();
    }

    private static void fact(DescriptionList list, String term, String value) {
        list.add(new DescriptionList.Term(term), new DescriptionList.Description(value));
    }

    /** UC-011 BR-06; UC-024 UI Surface: status, missed turns and the GM's seat actions. */
    /** UC-007 Main Flow steps 1–2: what only the game's own game master sees (BR-01). */
    private Map<Integer, EmpireStanding> standings(GameOverview game, GameRole role) {
        return role.canChange() ? empireService.standings(game.gameNumber(), username()).orElse(Map.of()) : Map.of();
    }

    private Grid<EmpireSummary> empires(GameOverview game, boolean manage, Map<Integer, EmpireStanding> standings) {
        Grid<EmpireSummary> grid = new Grid<>();
        grid.addClassName("game-seats");
        boolean gm = !standings.isEmpty();
        grid.addColumn(EmpireSummary::playerNumber).setHeader(getTranslation("games.col.no")).setAutoWidth(true).setFlexGrow(0);
        if (gm) { // UC-007 Main Flow step 3: open the empire
            grid.addComponentColumn(e -> {
                RouterLink link = new RouterLink(e.rulerName(), GmEmpireView.class, GmEmpireView.of(game.gameNumber(), e.playerNumber()));
                link.addClassName("game-seat-link");
                return link;
            }).setHeader(getTranslation("games.col.ruler")).setAutoWidth(true).setFlexGrow(1);
            grid.addColumn(e -> standings.get(e.playerNumber()).empireName()).setHeader(getTranslation("games.col.empire")).setAutoWidth(true).setFlexGrow(1);
        } else {
            grid.addColumn(EmpireSummary::rulerName).setHeader(getTranslation("games.col.ruler")).setFlexGrow(1);
        }
        grid.addColumn(EmpireSummary::homePlanet).setHeader(getTranslation("games.col.homePlanet")).setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(e -> e.username().isEmpty() ? "—" : e.username()).setHeader(getTranslation("games.col.player")).setAutoWidth(true)
                .setFlexGrow(0); // BR-06
        if (gm) {
            grid.addColumn(e -> Optional.ofNullable(standings.get(e.playerNumber()).email()).orElse("—"))
                    .setHeader(getTranslation("games.col.email")).setAutoWidth(true).setFlexGrow(0);
        }
        if (game.status() != GameStatus.SETUP) {
            grid.addColumn(GameAdminView::seatStatus).setHeader(getTranslation("games.col.status")).setAutoWidth(true).setFlexGrow(0);
            grid.addColumn(EmpireSummary::missedTurns).setHeader(getTranslation("games.col.missedTurns")).setAutoWidth(true).setFlexGrow(0)
                    .setTextAlign(ColumnTextAlign.END);
        }
        if (gm) {
            if (game.status() == GameStatus.ACTIVE) {
                grid.addColumn(e -> orderStatus(standings.get(e.playerNumber()))).setHeader(getTranslation("games.col.orders"))
                        .setAutoWidth(true).setFlexGrow(0);
            }
            grid.addColumn(e -> standings.get(e.playerNumber()).planets()).setHeader(getTranslation("games.col.planets")).setAutoWidth(true)
                    .setFlexGrow(0).setTextAlign(ColumnTextAlign.END);
            grid.addColumn(e -> Optional.ofNullable(standings.get(e.playerNumber()).gnpPosition()).map(String::valueOf)
                    .orElse("—")).setHeader("GNP").setAutoWidth(true).setFlexGrow(0).setTextAlign(ColumnTextAlign.END);
        }
        if (manage) {
            // A fixed width: a seat's actions stack instead of pushing the table wider (UC-034 adds up to two).
            grid.addComponentColumn(this::seatActions).setHeader("").setWidth("10rem").setFlexGrow(0);
        }
        grid.setItems(game.empires());
        grid.setAllRowsVisible(true);
        return grid;
    }

    /** E.g. "1 open for orders · last evaluated: 0": the turn players work on, and the turn of the latest report. */
    static String turnLabel(GameOverview game) {
        String last = Texts.t("games.turn.lastEvaluated", game.lastEvaluatedTurn());
        if (game.openTurn() == null) {
            return last;
        }
        return Texts.t(game.evaluating() ? "games.turn.evaluating" : "games.turn.open", game.openTurn(), last);
    }

    /** UC-007 Main Flow step 2: the order sheet of the current turn. */
    static String orderStatus(EmpireStanding standing) {
        if (standing.sheetStatus() == null) {
            return "—";
        }
        return switch (standing.sheetStatus()) {
            case DRAFT -> Texts.t("games.orders.draft");
            case SUBMITTED, PROCESSED -> Texts.t("games.orders.submitted", BrowserTime.format(standing.submittedAt()));
        };
    }

    static String seatStatus(EmpireSummary seat) {
        return switch (seat.status()) {
            case ACTIVE -> Texts.t(seat.accountDisabled() ? "games.seat.activeDisabled" : "games.seat.active");
            case VACANT -> seat.offeredTo() == null ? Texts.t("games.seat.vacant")
                    : Texts.t("games.seat.vacantOffered", seat.offeredTo());
            case ELIMINATED -> Texts.t("games.seat.eliminated");
            case RESIGNED -> Texts.t("games.seat.resigned");
        };
    }

    private Component seatActions(EmpireSummary seat) {
        Div actions = new Div();
        actions.addClassName("game-seat-actions");
        if (seat.removable()) {
            Button remove = new Button(getTranslation("games.seat.remove"), e -> confirmRemoval(seat));
            remove.addThemeVariants(ButtonVariant.ERROR, ButtonVariant.TERTIARY);
            remove.setAriaLabel(getTranslation("games.seat.removeAria", seat.username(), seat.playerNumber()));
            actions.add(remove);
        }
        if (seat.offerable()) {
            Button offer = new Button(getTranslation("games.seat.offer"), e -> handle(
                    seats.offer(gameNumber(), username(), seat.playerNumber())));
            offer.addThemeVariants(ButtonVariant.TERTIARY);
            offer.setAriaLabel(getTranslation("games.seat.offerAria", seat.playerNumber()));
            actions.add(offer);
        }
        if (seat.offeredTo() != null) {
            Button withdraw = new Button(getTranslation("games.seat.withdraw"), e -> confirmWithdrawal(seat));
            withdraw.addThemeVariants(ButtonVariant.TERTIARY);
            withdraw.setAriaLabel(getTranslation("games.seat.withdrawAria", seat.playerNumber()));
            actions.add(withdraw);
        }
        boolean bots = !botTypes.all().isEmpty(); // UC-034 AF-8
        if (bots && seat.givableToBot()) {
            String give = getTranslation("games.seat.giveToBotTitle", seat.playerNumber());
            actions.add(seatButton(getTranslation("games.seat.giveToBot"), give, () -> new BotSeatDialog(
                    botTypes, give,
                    getTranslation("games.seat.giveToBotText", seat.rulerName())
                            + (seat.offeredTo() == null ? "" : " " + getTranslation("games.seat.giveToBotWithdrawn", seat.offeredTo())),
                    getTranslation("games.seat.giveSeat"), null, type -> handle(seats.giveToBot(gameNumber(), username(), seat.playerNumber(), type)))));
        }
        if (bots && seat.replaceableByBot()) {
            actions.add(seatButton(getTranslation("games.seat.replaceWithBot"),
                    getTranslation("games.seat.replaceWithBotAria", seat.username()), () -> new BotSeatDialog(
                    botTypes, getTranslation("games.seat.replaceWithBotTitle", seat.username()),
                    getTranslation("games.seat.replaceWithBotText", seat.username(), seat.rulerName()),
                    getTranslation("games.seat.replace"), null, type -> handle(seats.replaceWithBot(gameNumber(), username(), seat.playerNumber(), type)))));
        }
        if (seat.botSeat() && seat.status() == EmpireStatus.ACTIVE) {
            if (bots) {
                actions.add(seatButton(getTranslation("games.seat.changeBot"),
                        getTranslation("games.seat.changeBotAria", seat.playerNumber()),
                        () -> new BotSeatDialog(botTypes, getTranslation("games.seat.changeBotTitle", seat.playerNumber()),
                                getTranslation("games.seat.changeBotText"), getTranslation("games.seat.change"),
                                seat.bot(), type -> handle(seats.changeBotType(gameNumber(), username(),
                                        seat.playerNumber(), type)))));
            }
            Button remove = new Button(getTranslation("games.seat.removeBot"), e -> confirmBotRemoval(seat));
            remove.addThemeVariants(ButtonVariant.ERROR, ButtonVariant.TERTIARY);
            remove.setAriaLabel(getTranslation("games.seat.removeBotAria", seat.playerNumber()));
            actions.add(remove);
        }
        return actions;
    }

    private static Button seatButton(String text, String ariaLabel, java.util.function.Supplier<Dialog> dialog) {
        Button button = new Button(text, e -> dialog.get().open());
        button.addThemeVariants(ButtonVariant.TERTIARY);
        button.setAriaLabel(ariaLabel);
        return button;
    }

    /** UC-034 AF-3 */
    private void confirmBotRemoval(EmpireSummary seat) {
        ConfirmDialog dialog = new ConfirmDialog(getTranslation("games.seat.removeBotTitle", seat.playerNumber()),
                getTranslation("games.seat.removeBotText"),
                getTranslation("games.seat.remove"), e -> handle(seats.removeBot(gameNumber(), username(), seat.playerNumber())));
        dialog.setConfirmButtonTheme("error primary");
        cancelable(dialog);
        dialog.open();
    }

    /** UC-024: the GM takes back an offer that is not answered. */
    private void confirmWithdrawal(EmpireSummary seat) {
        ConfirmDialog dialog = new ConfirmDialog(getTranslation("games.seat.withdrawTitle", seat.offeredTo()),
                getTranslation("games.seat.withdrawText", seat.offeredTo(), SeatService.OFFER_VALIDITY.toDays()),
                getTranslation("games.seat.withdrawConfirm"),
                e -> handle(seats.withdrawOffer(gameNumber(), username(), seat.playerNumber())));
        cancelable(dialog);
        dialog.open();
    }

    /** UC-024 Main Flow step 3. */
    private void confirmRemoval(EmpireSummary seat) {
        String why = seat.missedTurns() >= EmpireSummary.MISSED_TURNS_FOR_REMOVAL
                ? getTranslation("games.seat.whyMissed", seat.missedTurns()) : getTranslation("games.seat.whyDisabled");
        ConfirmDialog dialog = new ConfirmDialog(getTranslation("games.seat.removeTitle", seat.username()),
                getTranslation("games.seat.removeText", seat.username(), seat.rulerName(), why),
                getTranslation("games.seat.remove"), e -> handle(seats.remove(gameNumber(), username(), seat.playerNumber())));
        dialog.setConfirmButtonTheme("error primary");
        cancelable(dialog);
        dialog.open();
    }

    /** A "Cancel" button in the language in effect. */
    private void cancelable(ConfirmDialog dialog) {
        dialog.setCancelable(true);
        dialog.setCancelText(getTranslation("games.cancel"));
    }

    private void handle(SeatResult result) {
        switch (result) {
            case SeatResult.Done done -> Notification.show(done.message(), 4000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.SUCCESS);
            case SeatResult.Rejected rejected -> Notification.show(rejected.message(), 6000, Notification.Position.BOTTOM_START)
                    .addThemeVariants(NotificationVariant.ERROR);
            case SeatResult.NotFound ignored -> { }
        }
        getUI().ifPresent(ui -> ui.refreshCurrentRoute(false));
    }

    private int gameNumber() {
        return gameNumberShown;
    }

    private String username() {
        return authentication.getPrincipalName().orElse(null);
    }

    private Component footer(GameRole role) {
        RouterLink back = role.canChange()
                ? new RouterLink(getTranslation("games.myGames"), MyGamesView.class)
                : new RouterLink(getTranslation("games.allGames"), GamesView.class);
        Div footer = new Div(back, new Button(getTranslation("common.logOut"), e -> authentication.logout())); // UC-009 BR-03
        footer.addClassName("public-page-footer");
        return footer;
    }
}
