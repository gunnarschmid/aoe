package com.nassoman.aoe.games;

import com.nassoman.aoe.bots.BotType;
import com.nassoman.aoe.bots.BotTypes;
import com.nassoman.aoe.games.StartGameResult.Field;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.ui.PublicPage;
import com.nassoman.aoe.waitinglist.GameWishes;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridMultiSelectionModel;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.notification.NotificationVariant;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.NotFoundException;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The game master fills the game from the waiting list and starts it (UC-011 Main Flow
 * steps 1–3). The admin sees it read-only (BR-09).
 */
@Route(value = "games/:gameNumber(\\d+)/setup", autoLayout = false)
@PermitAll
public class GameSetupView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    /** Main Flow step 3: the suggested first deadline is the days between turns ahead, in the evening. */
    static final LocalTime DEFAULT_DEADLINE_TIME = LocalTime.of(20, 0);
    static final String EARLY_HINT = "games.setup.earlyHint";

    static final String LIST_CHANGED = "games.setup.listChanged";
    static final String ALREADY_STARTED = "games.setup.alreadyStarted";

    final Grid<SetupCandidate> players = new Grid<>();
    final Paragraph chosen = new Paragraph();
    final Div wishSummary = new Div();
    final IntegerField turnInterval = new IntegerField(getTranslation("games.fact.daysBetweenTurns"));
    final Checkbox earlyEvaluation = new Checkbox(getTranslation("games.setup.earlyEvaluation"));
    final DateTimePicker deadline = new DateTimePicker(getTranslation("games.setup.firstDeadline"));
    final RadioButtonGroup<String> strategy = new RadioButtonGroup<>(getTranslation("games.fact.neutralPlanets"));
    final TextArea ruleQuestions = new TextArea(getTranslation("games.setup.ruleQuestions"));
    final Button start = new Button(getTranslation("games.setup.start"));
    /** UC-034 Main Flow step 1: the seats the game master gives to bots, one type each. */
    final List<Select<String>> botSeats = new ArrayList<>();
    private final Map<Select<String>, Button> botRemovers = new HashMap<>();
    final Div bots = new Div();
    final Button addBot = new Button(getTranslation("games.setup.addBot"), VaadinIcon.PLUS.create());

    public static final String BOTS_INTRO = "games.setup.botsIntro";

    private final GameSetupService service;
    private final NeutralStrategies strategies;
    private final BotTypes botTypes;
    private final AuthenticationContext authentication;
    private int gameNumber;
    private GameRole role;
    private boolean enoughPlayers;
    private ZoneId zone;
    /** Main Flow step 3: proposals follow the chosen players until the game master changes the field. */
    private boolean intervalTouched;
    private boolean earlyTouched;
    private boolean deadlineTouched;
    private String title = Texts.t("games.setup.pageTitle");

    public GameSetupView(GameSetupService service, NeutralStrategies strategies, BotTypes botTypes,
                         AuthenticationContext authentication) {
        this.service = service;
        this.strategies = strategies;
        this.botTypes = botTypes;
        this.authentication = authentication;
        useWideColumn();
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        Optional<Integer> number = event.getRouteParameters().getInteger("gameNumber");
        Optional<GameRole> access = number.flatMap(n ->
                service.role(n, authentication.getPrincipalName().orElse(null), authentication.hasRole("ADMIN")));
        Optional<GameOverview> game = access.flatMap(r -> service.overview(number.get()));
        if (game.isEmpty()) {
            event.rerouteToError(NotFoundException.class); // BR-09
            return;
        }
        if (game.get().status() != GameStatus.SETUP) {
            event.forwardTo(GameAdminView.class, GameAdminView.game(number.get()));
            return;
        }
        gameNumber = number.get();
        role = access.get();
        zone = BrowserTime.zone();
        title = getTranslation("games.setup.pageTitleNumber", gameNumber);
        build(game.get());
    }

    @Override
    public String getPageTitle() {
        return title;
    }

    private void build(GameOverview game) {
        clearContent();
        addContent(new H1(getTranslation("games.setup.heading", game.gameNumber(), game.name())));
        if (!role.canChange()) {
            Paragraph note = new Paragraph(getTranslation(GameAdminView.READ_ONLY_NOTE));
            note.addClassName("game-read-only-note");
            addContent(note);
        }

        // Main Flow steps 1–2
        Function<Integer, String> planet = service.planetLabel();
        players.addColumn(SetupCandidate::position).setHeader(getTranslation("games.col.no")).setAutoWidth(true).setFlexGrow(0);
        players.addColumn(SetupCandidate::username).setHeader(getTranslation("games.col.player")).setAutoWidth(true).setFlexGrow(0);
        players.addColumn(c -> c.preferences().isEmpty() ? getTranslation("games.setup.noWishes")
                : c.preferences().stream().map(planet).collect(Collectors.joining(", ")))
                .setHeader(getTranslation("games.col.homePlanetWishes")).setFlexGrow(1);
        players.addColumn(c -> wishes(c.wishes())).setHeader(getTranslation("games.col.gameWishes")).setAutoWidth(true)
                .setFlexGrow(0);
        players.setAllRowsVisible(true);
        players.setEmptyStateText(getTranslation("games.setup.nobodyWaiting"));
        players.addClassName("setup-players");
        Paragraph playersIntro = new Paragraph(getTranslation(role.canChange() ? "games.setup.playersIntroGm"
                : "games.setup.playersIntro", GameSetupService.EMPIRES));
        chosen.addClassName("setup-chosen");
        wishSummary.addClassName("setup-wishes");

        // Main Flow step 3
        intervalTouched = false;
        earlyTouched = false;
        deadlineTouched = false;
        turnInterval.setMin(GameSettings.MIN_DAYS);
        turnInterval.setMax(GameSettings.MAX_DAYS);
        turnInterval.setSuffixComponent(new Span(getTranslation("games.setup.days")));
        turnInterval.setHelperText(getTranslation("games.setup.intervalHelp"));
        turnInterval.setRequiredIndicatorVisible(true);
        String badInterval = getTranslation(GameSetupService.BAD_INTERVAL);
        turnInterval.setI18n(new IntegerField.IntegerFieldI18n().setBadInputErrorMessage(badInterval)
                .setMinErrorMessage(badInterval).setMaxErrorMessage(badInterval).setRequiredErrorMessage(badInterval));
        turnInterval.addClassName("setup-interval");
        turnInterval.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                intervalTouched = true;
            }
            proposeDeadline();
        });
        earlyEvaluation.setHelperText(getTranslation(EARLY_HINT));
        earlyEvaluation.addValueChangeListener(e -> earlyTouched |= e.isFromClient());
        deadline.addValueChangeListener(e -> deadlineTouched |= e.isFromClient());
        deadline.setMin(LocalDateTime.now(zone));
        deadline.setHelperText(getTranslation("games.setup.deadlineHelp", zone.getId()));
        deadline.setRequiredIndicatorVisible(true);
        deadline.setStep(Duration.ofMinutes(30));

        strategy.setItems(strategies.options());
        strategy.setRenderer(new ComponentRenderer<>(key -> strategyOption(strategies, key)));
        strategy.setValue(NeutralStrategies.DEFAULT);
        strategy.addClassName("setup-strategies");

        ruleQuestions.setHelperText(getTranslation("games.setup.ruleQuestionsHelp"));
        ruleQuestions.setMaxLength(GameSetupService.EMPIRES * GameSetupService.MAX_QUESTION_LENGTH);
        ruleQuestions.addClassName("setup-rule-questions");

        loadPlayers();
        proposeDeadline();

        Div form = new Div(turnInterval, earlyEvaluation, deadline, strategy, ruleQuestions);
        form.addClassName("setup-form");

        RouterLink cancel = new RouterLink(getTranslation("games.backToGame"), GameAdminView.class, GameAdminView.game(gameNumber));
        Div footer = new Div(cancel, new Button(getTranslation("common.logOut"), e -> authentication.logout())); // UC-009 BR-03
        footer.addClassName("public-page-footer");

        addContent(new H2(getTranslation("games.setup.players")), playersIntro, players);
        if (role.canChange() && !botTypes.all().isEmpty()) { // UC-034 AF-8: no bots without a bot type
            Paragraph botsIntro = new Paragraph(getTranslation(BOTS_INTRO));
            botsIntro.addClassName("setup-bots-intro");
            bots.addClassName("setup-bots");
            addBot.addThemeVariants(ButtonVariant.TERTIARY);
            addBot.addClassName("setup-add-bot");
            addBot.addClickListener(e -> addBotSeat());
            addContent(new H2(getTranslation("games.setup.bots")), botsIntro, bots, addBot);
        }
        addContent(chosen, wishSummary, new H2(getTranslation("games.setup.gameSettings")), form);
        if (role.canChange()) {
            start.addThemeVariants(ButtonVariant.PRIMARY);
            start.addClickListener(e -> start());
            Div actions = new Div(start);
            actions.addClassName("public-page-actions");
            addContent(actions);
        } else {
            turnInterval.setReadOnly(true);
            earlyEvaluation.setReadOnly(true);
            deadline.setReadOnly(true);
            strategy.setReadOnly(true);
            ruleQuestions.setReadOnly(true);
        }
        addContent(footer);
    }

    /** UC-026 Main Flow step 1: a strategy with its description; also used on the game page. */
    static Div strategyOption(NeutralStrategies strategies, String key) {
        Span name = new Span(strategies.label(key));
        name.addClassName("setup-strategy-name");
        Span description = new Span(strategies.description(key));
        description.addClassName("setup-strategy-description");
        Div option = new Div(name, description);
        option.addClassName("setup-strategy");
        return option;
    }

    private void loadPlayers() {
        List<SetupCandidate> candidates = service.candidates(gameNumber);
        enoughPlayers = candidates.size() >= GameSetupService.EMPIRES;
        List<SetupCandidate> proposal = candidates.subList(0, Math.min(GameSetupService.EMPIRES, candidates.size()));
        if (role.canChange()) {
            players.setSelectionMode(Grid.SelectionMode.MULTI);
            // Exactly eight seats: "select all" would never be right.
            ((GridMultiSelectionModel<SetupCandidate>) players.getSelectionModel())
                    .setSelectAllCheckboxVisibility(GridMultiSelectionModel.SelectAllCheckboxVisibility.HIDDEN);
            players.setItems(candidates);
            players.asMultiSelect().setValue(new LinkedHashSet<>(proposal));
            players.addSelectionListener(e -> updateChosen());
        } else {
            players.setSelectionMode(Grid.SelectionMode.NONE);
            players.setItems(proposal);
        }
        updateChosen();
    }

    /** UC-034 Main Flow step 1: one more seat for a bot, of the first type until the game master picks another. */
    private void addBotSeat() {
        Select<String> type = new Select<>();
        type.setItems(botTypes.all().stream().map(BotType::key).toList());
        type.setItemLabelGenerator(botTypes::label);
        type.setValue(botTypes.all().getFirst().key());
        type.setHelperText(botTypes.description(type.getValue()));
        type.addValueChangeListener(e -> type.setHelperText(botTypes.description(e.getValue())));
        type.addClassName("setup-bot-type");
        Button remove = new Button(getTranslation("games.seat.remove"));
        remove.addThemeVariants(ButtonVariant.TERTIARY);
        Div row = new Div(type, remove);
        row.addClassName("setup-bot");
        remove.addClickListener(e -> {
            botSeats.remove(type);
            botRemovers.remove(type);
            bots.remove(row);
            numberBots();
            updateChosen();
        });
        botSeats.add(type);
        botRemovers.put(type, remove);
        bots.add(row);
        numberBots();
        updateChosen();
    }

    private void numberBots() {
        for (int i = 0; i < botSeats.size(); i++) {
            botSeats.get(i).setLabel(getTranslation("games.setup.botLabel", i + 1));
            botRemovers.get(botSeats.get(i)).setAriaLabel(getTranslation("games.setup.removeBotAria", i + 1));
        }
    }

    /** AF-1 and the count of chosen players and bots (UC-034 BR-01). */
    private void updateChosen() {
        int count = role.canChange() ? players.getSelectedItems().size() : Math.min(GameSetupService.EMPIRES,
                players.getListDataView().getItemCount());
        int botCount = botSeats.size();
        int seats = count + botCount;
        chosen.removeClassName("setup-chosen-error");
        addBot.setEnabled(seats < GameSetupService.EMPIRES);
        if (botCount > 0) {
            String which = getTranslation("games.setup.seatsChosen", seats, GameSetupService.EMPIRES, count, botCount);
            chosen.setText(seats == GameSetupService.EMPIRES ? which
                    : which + " " + getTranslation("games.setup.chooseExactly", GameSetupService.EMPIRES));
            if (seats != GameSetupService.EMPIRES) {
                chosen.addClassName("setup-chosen-error");
            }
        } else if (!enoughPlayers) {
            int waiting = role.canChange() ? players.getListDataView().getItemCount() : count;
            int missing = GameSetupService.EMPIRES - waiting;
            chosen.setText(getTranslation("games.setup.morePlayersNeeded", missing));
            chosen.addClassName("setup-chosen-error");
        } else if (count != GameSetupService.EMPIRES) {
            chosen.setText(getTranslation("games.setup.playersChosenChoose", count, GameSetupService.EMPIRES));
            chosen.addClassName("setup-chosen-error");
        } else {
            chosen.setText(getTranslation("games.setup.playersChosen", count, GameSetupService.EMPIRES));
        }
        start.setEnabled(seats == GameSetupService.EMPIRES);
        proposeSettings();
    }

    /** BR-12: the wishes of the chosen players, and step 3: the settings they suggest. */
    private void proposeSettings() {
        List<SetupCandidate> chosenPlayers = role.canChange() ? List.copyOf(players.getSelectedItems())
                : players.getListDataView().getItems().limit(GameSetupService.EMPIRES).toList();
        WishSummary summary = WishSummary.of(chosenPlayers.stream().map(SetupCandidate::wishes).toList());
        wishSummary.removeAll();
        Span heading = new Span(getTranslation("games.setup.wishesHeading"));
        heading.addClassName("setup-wishes-heading");
        wishSummary.add(heading, new Span(summary.describeDays()), new Span(summary.describeEarly()));
        GameSettings proposal = summary.proposal();
        if (!intervalTouched) {
            turnInterval.setValue(proposal.turnIntervalDays());
        }
        if (!earlyTouched) {
            earlyEvaluation.setValue(proposal.earlyEvaluation());
        }
    }

    /** Step 3: the first deadline is the days between turns ahead at 20:00, until the game master sets it. */
    private void proposeDeadline() {
        Integer days = turnInterval.getValue();
        if (deadlineTouched || days == null || days < GameSettings.MIN_DAYS || days > GameSettings.MAX_DAYS) {
            return;
        }
        deadline.setValue(LocalDateTime.of(LocalDate.now(zone).plusDays(days), DEFAULT_DEADLINE_TIME));
    }

    /** "7 days · early: yes", or "–" without wishes. */
    static String wishes(GameWishes wishes) {
        if (wishes.isEmpty()) {
            return "–";
        }
        List<String> parts = new ArrayList<>();
        if (wishes.turnIntervalDays() != null) {
            parts.add(Texts.t("games.setup.wishDays", wishes.turnIntervalDays()));
        }
        if (wishes.earlyEvaluation() != null) {
            parts.add(Texts.t("games.setup.wishEarly", Texts.t(wishes.earlyEvaluation() ? "games.yes" : "games.no")));
        }
        return String.join(" · ", parts);
    }

    private void start() {
        deadline.setInvalid(false);
        ruleQuestions.setInvalid(false);
        turnInterval.setInvalid(false);
        Integer days = turnInterval.getValue();
        List<Long> entryIds = players.getSelectedItems().stream().map(SetupCandidate::entryId).toList();
        List<String> questions = Arrays.asList(ruleQuestions.getValue().split("\\R"));
        StartGameResult result = service.start(gameNumber, authentication.getPrincipalName().orElse(null), entryIds,
                deadline.getValue() == null ? null : deadline.getValue().atZone(zone).toInstant(),
                strategy.getValue(), questions,
                new GameSettings(days == null ? 0 : days, earlyEvaluation.getValue()),
                botSeats.stream().map(Select::getValue).toList());
        switch (result) {
            case StartGameResult.Started started -> {
                getUI().ifPresent(ui -> ui.navigate(GameAdminView.class, GameAdminView.game(started.gameNumber())));
                Notification.show(getTranslation("games.setup.started", started.gameNumber()), 5000, Notification.Position.BOTTOM_START)
                        .addThemeVariants(NotificationVariant.SUCCESS);
            }
            case StartGameResult.Invalid invalid -> showErrors(invalid.errors());
            case StartGameResult.ListChanged changed -> {
                getUI().ifPresent(ui -> ui.refreshCurrentRoute(false)); // a new page with the current list
                Notification.show(getTranslation(LIST_CHANGED), 8000, Notification.Position.MIDDLE)
                        .addThemeVariants(NotificationVariant.WARNING);
            }
            case StartGameResult.AlreadyStarted started -> {
                getUI().ifPresent(ui -> ui.navigate(GameAdminView.class, GameAdminView.game(gameNumber)));
                Notification.show(getTranslation(ALREADY_STARTED), 5000, Notification.Position.BOTTOM_START);
            }
        }
    }

    private void showErrors(Map<Field, String> errors) {
        if (errors.containsKey(Field.DEADLINE)) {
            deadline.setErrorMessage(errors.get(Field.DEADLINE));
            deadline.setInvalid(true);
        }
        if (errors.containsKey(Field.TURN_INTERVAL)) {
            turnInterval.setErrorMessage(errors.get(Field.TURN_INTERVAL));
            turnInterval.setInvalid(true);
        }
        if (errors.containsKey(Field.RULE_QUESTIONS)) {
            ruleQuestions.setErrorMessage(errors.get(Field.RULE_QUESTIONS));
            ruleQuestions.setInvalid(true);
        }
        if (errors.containsKey(Field.PLAYERS)) {
            chosen.setText(errors.get(Field.PLAYERS));
            chosen.addClassName("setup-chosen-error");
        }
    }
}
