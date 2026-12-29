package com.nassoman.aoe.games;

import com.nassoman.aoe.fame.FinalStandingsView;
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

    public static final String END_FAILED = "Failed to end the game. Please try again.";
    public static final String READ_ONLY_NOTE = "You see this game read-only. Only its game master can change it.";

    private final GameSetupService service;
    private final SeatService seats;
    private final NeutralStrategyService neutral;
    private final NeutralStrategies strategies;
    private final GameEndService ending;
    private final GameEmpiresService empireService;
    private final AuthenticationContext authentication;
    private final GameMasterReplacement replacement;
    private final BotTypes botTypes;
    private String title = "Game | Ashes of Empire";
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
        title = "Game " + game.gameNumber() + " | Ashes of Empire";
        addContent(new H1("Game " + game.gameNumber() + ": " + game.name()));
        if (!role.canChange()) {
            Paragraph note = new Paragraph(READ_ONLY_NOTE);
            note.addClassName("game-read-only-note");
            addContent(note);
        }

        DescriptionList facts = new DescriptionList();
        facts.addClassName("game-facts");
        fact(facts, "Status", GamesView.statusLabel(game.status()));
        if (role == GameRole.ADMIN_READ_ONLY && game.status() != GameStatus.ENDED) { // UC-033 UI Surface
            Button replace = new Button("Replace game master", e -> replaceGameMaster(game));
            replace.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
            replace.addClassName("replace-game-master");
            facts.add(new DescriptionList.Term("Game master"),
                    new DescriptionList.Description(new Span(game.gameMaster()), replace));
        } else {
            fact(facts, "Game master", game.gameMaster());
        }
        if (game.status() != GameStatus.SETUP) {
            if (game.status() == GameStatus.ENDED) {
                fact(facts, "Turns played", String.valueOf(game.lastEvaluatedTurn()));
            } else {
                fact(facts, "Turn", turnLabel(game));
            }
            if (game.result() != null) {
                fact(facts, "Result", game.result());
            } else {
                fact(facts, "Next deadline", BrowserTime.format(game.deadline()));
            }
            fact(facts, "Days between turns", String.valueOf(game.turnIntervalDays()));
            fact(facts, "Early evaluation", game.earlyEvaluation() ? "On" : "Off");
            fact(facts, "Neutral planets", game.neutralStrategy());
        }
        addContent(facts);

        if (game.status() == GameStatus.SETUP) {
            addContent(new Paragraph("The game waits for its players. Fill it from the waiting list and start it."));
            Button setUp = new Button("Set up game", e -> getUI().ifPresent(ui ->
                    ui.navigate(GameSetupView.class, game(game.gameNumber()))));
            setUp.addThemeVariants(ButtonVariant.PRIMARY);
            Div actions = new Div(setUp);
            actions.addClassName("public-page-actions");
            addContent(actions); // the admin opens the set-up page read-only (BR-09)
        } else {
            if (game.status() == GameStatus.ACTIVE) {
                Button manage = new Button("Manage turn", e -> getUI().ifPresent(ui ->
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
                addContent(new H2("Empires"), empires(game, role.canChange(), standings(game, role)));
                setting.filter(n -> !n.draws().isEmpty()).ifPresent(n -> addContent(new H2("Neutral planets"), draws(n)));
            } else {
                if (game.status() == GameStatus.ENDED) { // UC-023 UI Surface
                    RouterLink standingsLink = new RouterLink("Final standings", FinalStandingsView.class,
                            FinalStandingsView.of(game.gameNumber()));
                    standingsLink.addClassName("game-standings-link");
                    addContent(standingsLink);
                }
                if (role.canChange()) { // UC-035 AF-6
                    Div actions = new Div(mapButton(game.gameNumber()));
                    actions.addClassName("public-page-actions");
                    addContent(actions);
                }
                addContent(new H2("Empires"), empires(game, false, standings(game, role)));
            }
        }
        addContent(footer(role));
    }

    /** UC-035 AF-6 */
    private Button mapButton(int gameNumber) {
        Button map = new Button("Galaxy map", e -> getUI().ifPresent(ui ->
                ui.navigate(GmGalaxyMapView.class, GmGalaxyMapView.of(gameNumber))));
        map.addClassName("game-map-button");
        return map;
    }

    /** UC-003 trigger. */
    private Button endButton() {
        Button button = new Button("End game", e -> ending.check(gameNumber(), username()).ifPresentOrElse(
                message -> notifyError(message), this::endDialog)); // AF-2 … AF-4
        button.addThemeVariants(ButtonVariant.ERROR);
        button.addClassName("game-end-button");
        return button;
    }

    /** UC-003 Main Flow steps 1–2, AF-1, AF-5. */
    private void endDialog() {
        Dialog dialog = new Dialog("End game " + gameNumber());
        dialog.addClassName("game-end-dialog");
        RadioButtonGroup<GameEndService.Choice> choice = new RadioButtonGroup<>("How should the game end?");
        choice.setItems(GameEndService.Choice.values());
        choice.setRenderer(new ComponentRenderer<>(GameAdminView::endOption));
        choice.setValue(GameEndService.Choice.WITH_RESULT);
        choice.addClassName("game-end-choice");
        TextArea reason = new TextArea("Reason");
        reason.setHelperText("Published in the Galactic Media.");
        reason.setRequired(true);
        reason.setMaxLength(GameEndService.MAX_REASON);
        reason.addClassName("game-end-reason");
        Paragraph warning = new Paragraph("The open turn is not evaluated. Players can no longer send orders. This cannot be undone.");
        warning.addClassName("game-end-warning");
        dialog.add(choice, reason, warning);

        Button confirm = new Button("End game", e -> {
            GameEndService.Result result;
            try {
                result = ending.end(gameNumber(), username(), choice.getValue(), reason.getValue());
            } catch (DataAccessException ex) {
                notifyError(END_FAILED); // AF-5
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
                    if (rejected.message().equals(GameEndService.REASON_REQUIRED)
                            || rejected.message().equals(GameEndService.REASON_TOO_LONG)) {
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
        dialog.getFooter().add(new Button("Back", e -> dialog.close()), confirm); // AF-1
        dialog.open();
    }

    private static Component endOption(GameEndService.Choice choice) {
        Span label = new Span(choice == GameEndService.Choice.WITH_RESULT ? "End with result" : "Cancel game");
        label.addClassName("game-end-option-label");
        Span description = new Span(choice == GameEndService.Choice.WITH_RESULT
                ? "The GNP leader of the last evaluated turn wins. The result goes into the Hall of Fame."
                : "No winner and no Hall of Fame entries.");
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
        Button button = new Button("Neutral strategy", e -> strategyDialog(setting));
        if (setting.evaluating()) {
            button.setEnabled(false);
            button.setTooltipText(NeutralStrategyService.EVALUATING_HINT);
        }
        return button;
    }

    /** Main Flow steps 1–2, AF-1. */
    private void strategyDialog(NeutralSetting setting) {
        Dialog dialog = new Dialog("Neutral strategy");
        dialog.addClassName("game-strategy-dialog");
        RadioButtonGroup<String> choice = new RadioButtonGroup<>("Neutral planets");
        choice.setItems(strategies.options());
        choice.setRenderer(new ComponentRenderer<>(key -> GameSetupView.strategyOption(strategies, key)));
        choice.setValue(setting.key());
        choice.addClassName("setup-strategies");
        Paragraph warning = new Paragraph(NeutralStrategyService.APPLIES_NEXT);
        warning.addClassName("game-strategy-warning");
        dialog.add(choice, warning);
        Button save = new Button("Save", e -> {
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
        dialog.getFooter().add(new Button("Cancel", e -> dialog.close()), save);
        dialog.open();
    }

    /** Main Flow step 5 for RANDOM: GM only (BR-05). */
    private Component draws(NeutralSetting setting) {
        Paragraph note = new Paragraph("Each neutral planet drew its own strategy. Players only see \"Random\".");
        note.addClassName("game-strategy-note");
        Grid<NeutralSetting.Draw> grid = new Grid<>();
        grid.addClassName("game-neutral-draws");
        grid.addColumn(NeutralSetting.Draw::planetNumber).setHeader("No.").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(NeutralSetting.Draw::planetName).setHeader("Planet").setFlexGrow(1);
        grid.addColumn(NeutralSetting.Draw::strategy).setHeader("Strategy").setAutoWidth(true).setFlexGrow(0);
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
        grid.addColumn(EmpireSummary::playerNumber).setHeader("No.").setAutoWidth(true).setFlexGrow(0);
        if (gm) { // UC-007 Main Flow step 3: open the empire
            grid.addComponentColumn(e -> {
                RouterLink link = new RouterLink(e.rulerName(), GmEmpireView.class, GmEmpireView.of(game.gameNumber(), e.playerNumber()));
                link.addClassName("game-seat-link");
                return link;
            }).setHeader("Ruler").setAutoWidth(true).setFlexGrow(1);
            grid.addColumn(e -> standings.get(e.playerNumber()).empireName()).setHeader("Empire").setAutoWidth(true).setFlexGrow(1);
        } else {
            grid.addColumn(EmpireSummary::rulerName).setHeader("Ruler").setFlexGrow(1);
        }
        grid.addColumn(EmpireSummary::homePlanet).setHeader("Home planet").setAutoWidth(true).setFlexGrow(0);
        grid.addColumn(e -> e.username().isEmpty() ? "—" : e.username()).setHeader("Player").setAutoWidth(true)
                .setFlexGrow(0); // BR-06
        if (gm) {
            grid.addColumn(e -> Optional.ofNullable(standings.get(e.playerNumber()).email()).orElse("—"))
                    .setHeader("Email").setAutoWidth(true).setFlexGrow(0);
        }
        if (game.status() != GameStatus.SETUP) {
            grid.addColumn(GameAdminView::seatStatus).setHeader("Status").setAutoWidth(true).setFlexGrow(0);
            grid.addColumn(EmpireSummary::missedTurns).setHeader("Missed turns").setAutoWidth(true).setFlexGrow(0)
                    .setTextAlign(ColumnTextAlign.END);
        }
        if (gm) {
            if (game.status() == GameStatus.ACTIVE) {
                grid.addColumn(e -> orderStatus(standings.get(e.playerNumber()))).setHeader("Orders")
                        .setAutoWidth(true).setFlexGrow(0);
            }
            grid.addColumn(e -> standings.get(e.playerNumber()).planets()).setHeader("Planets").setAutoWidth(true)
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
        String last = "last evaluated: " + game.lastEvaluatedTurn();
        if (game.openTurn() == null) {
            return last;
        }
        return game.openTurn() + (game.evaluating() ? " being evaluated" : " open for orders") + " · " + last;
    }

    /** UC-007 Main Flow step 2: the order sheet of the current turn. */
    static String orderStatus(EmpireStanding standing) {
        if (standing.sheetStatus() == null) {
            return "—";
        }
        return switch (standing.sheetStatus()) {
            case DRAFT -> "Draft";
            case SUBMITTED, PROCESSED -> "Submitted " + BrowserTime.format(standing.submittedAt());
        };
    }

    static String seatStatus(EmpireSummary seat) {
        return switch (seat.status()) {
            case ACTIVE -> seat.accountDisabled() ? "Active · account disabled" : "Active";
            case VACANT -> seat.offeredTo() == null ? "Vacant" : "Vacant · offered to " + seat.offeredTo();
            case ELIMINATED -> "Eliminated";
            case RESIGNED -> "Resigned";
        };
    }

    private Component seatActions(EmpireSummary seat) {
        Div actions = new Div();
        actions.addClassName("game-seat-actions");
        if (seat.removable()) {
            Button remove = new Button("Remove", e -> confirmRemoval(seat));
            remove.addThemeVariants(ButtonVariant.ERROR, ButtonVariant.TERTIARY);
            remove.setAriaLabel("Remove " + seat.username() + " from seat " + seat.playerNumber());
            actions.add(remove);
        }
        if (seat.offerable()) {
            Button offer = new Button("Offer to stand-by", e -> handle(
                    seats.offer(gameNumber(), username(), seat.playerNumber())));
            offer.addThemeVariants(ButtonVariant.TERTIARY);
            offer.setAriaLabel("Offer seat " + seat.playerNumber() + " to a stand-by player");
            actions.add(offer);
        }
        if (seat.offeredTo() != null) {
            Button withdraw = new Button("Withdraw offer", e -> confirmWithdrawal(seat));
            withdraw.addThemeVariants(ButtonVariant.TERTIARY);
            withdraw.setAriaLabel("Withdraw the offer of seat " + seat.playerNumber());
            actions.add(withdraw);
        }
        boolean bots = !botTypes.all().isEmpty(); // UC-034 AF-8
        if (bots && seat.givableToBot()) {
            actions.add(seatButton("Give to bot", "Give seat " + seat.playerNumber() + " to a bot", () -> new BotSeatDialog(
                    botTypes, "Give seat " + seat.playerNumber() + " to a bot",
                    "A bot takes over the empire of " + seat.rulerName() + " at once and gives orders for the open turn."
                            + (seat.offeredTo() == null ? "" : " The offer to " + seat.offeredTo() + " is withdrawn."),
                    "Give seat", null, type -> handle(seats.giveToBot(gameNumber(), username(), seat.playerNumber(), type)))));
        }
        if (bots && seat.replaceableByBot()) {
            actions.add(seatButton("Replace with bot", "Replace " + seat.username() + " with a bot", () -> new BotSeatDialog(
                    botTypes, "Replace " + seat.username() + " with a bot?",
                    seat.username() + " (" + seat.rulerName() + ") loses the seat, and a bot plays the empire from the open "
                            + "turn on. This cannot be undone.",
                    "Replace", null, type -> handle(seats.replaceWithBot(gameNumber(), username(), seat.playerNumber(), type)))));
        }
        if (seat.botSeat() && seat.status() == EmpireStatus.ACTIVE) {
            if (bots) {
                actions.add(seatButton("Change bot type", "Change the bot type of seat " + seat.playerNumber(),
                        () -> new BotSeatDialog(botTypes, "Change the bot of seat " + seat.playerNumber(),
                                "The new type gives the orders of the open turn again.", "Change",
                                seat.bot(), type -> handle(seats.changeBotType(gameNumber(), username(),
                                        seat.playerNumber(), type)))));
            }
            Button remove = new Button("Remove bot", e -> confirmBotRemoval(seat));
            remove.addThemeVariants(ButtonVariant.ERROR, ButtonVariant.TERTIARY);
            remove.setAriaLabel("Remove the bot from seat " + seat.playerNumber());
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
        ConfirmDialog dialog = new ConfirmDialog("Remove the bot from seat " + seat.playerNumber() + "?",
                "The seat becomes vacant and is offered to the first stand-by player. The bot's orders for the open turn "
                        + "are dropped.",
                "Remove", e -> handle(seats.removeBot(gameNumber(), username(), seat.playerNumber())));
        dialog.setConfirmButtonTheme("error primary");
        dialog.setCancelable(true);
        dialog.open();
    }

    /** UC-024: the GM takes back an offer that is not answered. */
    private void confirmWithdrawal(EmpireSummary seat) {
        ConfirmDialog dialog = new ConfirmDialog("Withdraw the offer to " + seat.offeredTo() + "?",
                seat.offeredTo() + " moves to the end of the stand-by list, and the seat is offered to the next "
                        + "stand-by player. Unanswered offers also pass on by themselves after "
                        + SeatService.OFFER_VALIDITY.toDays() + " days.",
                "Withdraw", e -> handle(seats.withdrawOffer(gameNumber(), username(), seat.playerNumber())));
        dialog.setCancelable(true);
        dialog.open();
    }

    /** UC-024 Main Flow step 3. */
    private void confirmRemoval(EmpireSummary seat) {
        String why = seat.missedTurns() >= EmpireSummary.MISSED_TURNS_FOR_REMOVAL
                ? "sent no orders for " + seat.missedTurns() + " turns in a row" : "has a disabled account";
        ConfirmDialog dialog = new ConfirmDialog("Remove " + seat.username() + "?",
                seat.username() + " (" + seat.rulerName() + ") " + why + ". They lose the seat, and it is offered to "
                        + "the first stand-by player. This cannot be undone.",
                "Remove", e -> handle(seats.remove(gameNumber(), username(), seat.playerNumber())));
        dialog.setConfirmButtonTheme("error primary");
        dialog.setCancelable(true);
        dialog.open();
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
                ? new RouterLink("My games", MyGamesView.class)
                : new RouterLink("All games", GamesView.class);
        Div footer = new Div(back, new Button("Log out", e -> authentication.logout())); // UC-009 BR-03
        footer.addClassName("public-page-footer");
        return footer;
    }
}
