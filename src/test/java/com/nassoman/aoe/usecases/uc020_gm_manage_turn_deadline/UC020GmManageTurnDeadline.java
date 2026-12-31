package com.nassoman.aoe.usecases.uc020_gm_manage_turn_deadline;

import com.nassoman.aoe.dashboard.DashboardGame;
import com.nassoman.aoe.dashboard.DashboardService;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.NewsSource;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetView;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.turns.TurnChange;
import com.nassoman.aoe.turns.TurnManagementService;
import com.nassoman.aoe.turns.TurnManagementView;
import com.nassoman.aoe.turns.TurnOverview;
import com.nassoman.aoe.turns.TurnSchedule;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberFieldTester;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.router.HasErrorParameter;
import com.vaadin.flow.router.RouterLink;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-020: Game Master Manages the Turn Deadline
 * (spec/use-cases/use-case-020-gm-manage-turn-deadline.md).
 * <p>
 * Hydra runs game "Dawn" with Alpha … Hotel; turn 1 is open with a deadline a week ahead.
 * Starting the evaluation (Main Flow step 5, AF-2 steps 3–4, BR-07) comes with UC-021.
 */
@SpringBootTest
@WithMockUser(username = "Hydra", roles = "USER")
class UC020GmManageTurnDeadline extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired TurnManagementService service;
    @Autowired TurnSchedule schedule;
    @Autowired OrderSheetService orders;
    @Autowired DashboardService dashboard;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired GameRepository games;
    @Autowired GameTurnRepository turns;
    @Autowired NewsItemRepository news;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    int gameNumber;
    Instant deadline;

    @BeforeEach
    void setUp() {
        cleanUp();
        users.save(account("boss", Role.ADMIN));
        AppUser hydra = users.save(account("Hydra", Role.USER));
        users.save(account("Medusa", Role.USER));
        for (int i = 0; i < PLAYERS.size(); i++) {
            users.save(account(PLAYERS.get(i), Role.USER));
            waitingList.join(PLAYERS.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        gameNumber = ((CreateGameResult.Created) gameCreation.createGame("Dawn", hydra.getId())).gameNumber();
        List<Long> seats = setup.candidates(gameNumber).stream().map(SetupCandidate::entryId).toList();
        deadline = Instant.now().plus(7, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
        setup.start(gameNumber, "Hydra", seats, deadline, NeutralStrategies.DEFAULT, List.of());
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("flight_order", "production_order", "vote_ballot", "order_sheet", "gnp_entry",
                "news_item", "vote", "fleet", "political_relation", "empire_turn_state", "planet_turn_state", "game_turn",
                "empire", "game", "home_planet_preference", "waiting_list_entry", "password_reset", "email_confirmation",
                "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_step1_turnDeadlineAndSubmissions() {
        orders.submit(gameNumber, "Alpha");
        orders.saveBallot(gameNumber, "Bravo", gameLengthVote(), 15); // a draft

        TurnOverview turn = service.overview(gameNumber, "Hydra", false).orElseThrow();
        assertThat(turn.turnNumber()).isEqualTo(1);
        assertThat(turn.deadline()).isEqualTo(deadline);
        assertThat(turn.turnIntervalDays()).isEqualTo(7);
        assertThat(turn.earlyEvaluation()).isFalse();
        assertThat(turn.empires()).extracting(e -> e.username() + ":" + e.status())
                .startsWith("Alpha:SUBMITTED", "Bravo:DRAFT", "Charlie:NONE").hasSize(8);
        assertThat(turn.submitted()).isEqualTo(1);

        openTurn();
        assertThat(factsText()).contains("Deadline" + format(deadline),
                "Evaluation starts" + format(deadline) + " (at the deadline)", "Orders submitted1 of 8");
        @SuppressWarnings("unchecked") Grid<TurnOverview.EmpireOrders> grid = $(Grid.class).single();
        assertThat(cell(grid, 0)).startsWith("Submitted").contains(String.valueOf(LocalDateTime.now(ZoneOffset.UTC).getYear()));
        assertThat(cell(grid, 1)).isEqualTo("Draft");
        assertThat(cell(grid, 2)).isEqualTo("None yet");
    }

    @Test
    void mainFlow_step1_reachedFromTheGamePage() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/admin");
        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);

        test($(Button.class).withText("Manage turn").single()).click();

        assertThat(getCurrentView()).isInstanceOf(TurnManagementView.class);
        assertThat($(Button.class).withText("Log out").exists()).as("UC-009 BR-03").isTrue();
    }

    @Test
    void mainFlow_steps2to4_newDeadlineIsShownToEveryPlayer() {
        Instant earlier = deadline.minus(2, ChronoUnit.DAYS);

        assertThat(service.changeDeadline(gameNumber, "Hydra", earlier, null, ZoneOffset.UTC))
                .isEqualTo(new TurnChange.Saved());

        assertThat(turnOne().getDeadline()).isEqualTo(earlier);
        assertThat(orders.state(gameNumber, "Alpha").orElseThrow().deadline()).isEqualTo(earlier);
        assertThat(news()).extracting(NewsItem::getBody).containsExactly(
                "The deadline for turn 1 has been moved forward to " + format(earlier) + ".");  // UC-036: each reader sees their own zone
    }

    @Test
    void mainFlow_steps2to4_fromThePage() {
        openTurn();
        LocalDateTime earlier = LocalDateTime.ofInstant(deadline.minus(1, ChronoUnit.DAYS), ZoneOffset.UTC);

        test($(DateTimePicker.class).single()).setValue(earlier);
        test($(Button.class).withText("Save deadline").single()).click();

        assertThat($(Dialog.class).exists()).as("no reason needed").isFalse();
        assertThat(turnOne().getDeadline()).isEqualTo(earlier.toInstant(ZoneOffset.UTC));
    }

    @Test
    void mainFlow_step3_deadlineMustBeInTheFuture() {
        assertThat(service.changeDeadline(gameNumber, "Hydra", Instant.now().minusSeconds(60), null, ZoneOffset.UTC))
                .isEqualTo(new TurnChange.Invalid("The deadline must be in the future."));
        assertThat(turnOne().getDeadline()).isEqualTo(deadline);

        openTurn();
        test($(DateTimePicker.class).single()).setValue(LocalDateTime.now(ZoneOffset.UTC).minusHours(1));
        test($(Button.class).withText("Save deadline").single()).click();
        assertThat($(DateTimePicker.class).single().isInvalid()).isTrue();
        assertThat(turnOne().getDeadline()).isEqualTo(deadline);
        assertThat(news()).isEmpty();
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_postponingNeedsAReasonAndIsAnnounced() {
        Instant later = deadline.plus(3, ChronoUnit.DAYS);

        assertThat(service.changeDeadline(gameNumber, "Hydra", later, "  ", ZoneOffset.UTC))
                .isEqualTo(new TurnChange.ReasonNeeded());
        assertThat(turnOne().getDeadline()).isEqualTo(deadline);

        assertThat(service.changeDeadline(gameNumber, "Hydra", later, "Server outage", ZoneOffset.UTC))
                .isEqualTo(new TurnChange.Saved());
        assertThat(turnOne().getDeadline()).isEqualTo(later);
        NewsItem item = news().getFirst();
        assertThat(item.getBody()).isEqualTo("The deadline for turn 1 has been postponed to " + format(later)
                + ". Reason: Server outage");
        assertThat(item.getSource()).isEqualTo(NewsSource.GAME_MASTER);
        assertThat(item.getCategory()).isEqualTo(NewsCategory.SCHEDULE);
        assertThat(jdbc.queryForObject("SELECT t.turn_number FROM news_item n JOIN game_turn t ON t.id = n.turn_id "
                + "WHERE n.id = ?", Integer.class, item.getId())).as("in the report players read now").isZero();
    }

    @Test
    void af1_reasonIsAskedForOnThePage() {
        openTurn();
        test($(DateTimePicker.class).single()).setValue(LocalDateTime.ofInstant(deadline.plus(2, ChronoUnit.DAYS),
                ZoneOffset.UTC));
        test($(Button.class).withText("Save deadline").single()).click();

        assertThat($(Dialog.class).single().getHeaderTitle()).isEqualTo("Postpone the deadline?");
        test($(Button.class).withText("Postpone").single()).click();
        assertThat($(TextArea.class).single().isInvalid()).as("reason required").isTrue();
        assertThat(turnOne().getDeadline()).isEqualTo(deadline);

        test($(TextArea.class).single()).setValue("Holidays");
        test($(Button.class).withText("Postpone").single()).click();
        assertThat(turnOne().getDeadline()).isEqualTo(deadline.plus(2, ChronoUnit.DAYS));
        assertThat(news().getFirst().getBody()).endsWith("Reason: Holidays");
    }

    @Test
    void af2_earlyStartOneHourAfterTheLastSubmission() {
        earlyEvaluation(true);
        PLAYERS.forEach(name -> orders.submit(gameNumber, name));
        Instant last = Instant.now().plus(1, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS);
        jdbc.update("UPDATE order_sheet SET submitted_at = ?", utc(last.minus(5, ChronoUnit.MINUTES)));
        jdbc.update("UPDATE order_sheet SET submitted_at = ? WHERE empire_id = (SELECT id FROM empire WHERE player_number = 3)",
                utc(last));

        assertThat(schedule.earlyStart(game(), turnOne())).contains(last.plus(1, ChronoUnit.HOURS));
        assertThat(service.overview(gameNumber, "Hydra", false).orElseThrow().evaluationStart())
                .as("BR-05").isEqualTo(last.plus(1, ChronoUnit.HOURS));
    }

    @Test
    void af2_aChangeRestartsTheHourAndAWithdrawalStopsIt() {
        earlyEvaluation(true);
        PLAYERS.forEach(name -> orders.submit(gameNumber, name));
        jdbc.update("UPDATE order_sheet SET submitted_at = ?", utc(Instant.now().minus(30, ChronoUnit.MINUTES)));
        Instant before = Instant.now();

        orders.saveBallot(gameNumber, "Delta", gameLengthVote(), 20); // change of a submitted sheet
        assertThat(schedule.earlyStart(game(), turnOne()).orElseThrow())
                .isBetween(before.plus(TurnSchedule.EARLY_DELAY), Instant.now().plus(TurnSchedule.EARLY_DELAY));

        orders.withdraw(gameNumber, "Delta");
        assertThat(schedule.earlyStart(game(), turnOne())).isEmpty();
    }

    @Test
    void af2_onlyWithEarlyEvaluationOnAndAllActiveEmpiresIn() {
        PLAYERS.forEach(name -> orders.submit(gameNumber, name));
        assertThat(schedule.earlyStart(game(), turnOne())).as("switched off").isEmpty();

        earlyEvaluation(true);
        jdbc.update("DELETE FROM order_sheet WHERE empire_id = (SELECT id FROM empire WHERE player_number = 8)");
        assertThat(schedule.earlyStart(game(), turnOne())).as("Hotel is missing").isEmpty();

        jdbc.update("UPDATE empire SET status = 'RESIGNED' WHERE player_number = 8");
        assertThat(schedule.earlyStart(game(), turnOne())).as("BR-06: resigned empires do not count").isPresent();
    }

    @Test
    void af2_neverAfterTheDeadline() {
        earlyEvaluation(true);
        PLAYERS.forEach(name -> orders.submit(gameNumber, name));
        jdbc.update("UPDATE game_turn SET deadline = ? WHERE turn_number = 1",
                utc(Instant.now().plus(30, ChronoUnit.MINUTES)));

        assertThat(schedule.earlyStart(game(), turnOne())).isEmpty();
    }

    @Test
    void af2_playersSeeThePlannedEarlyStart() {
        earlyEvaluation(true);
        PLAYERS.forEach(name -> orders.submit(gameNumber, name));
        Instant early = schedule.earlyStart(game(), turnOne()).orElseThrow();

        assertThat(orders.state(gameNumber, "Alpha").orElseThrow().earlyStart()).isEqualTo(early);
        DashboardGame card = dashboard.gamesOf("Alpha").getFirst();
        assertThat(card.earlyStart()).isEqualTo(early);
        assertThat(service.overview(gameNumber, "Hydra", false).orElseThrow().earlyStart()).isEqualTo(early);

        openTurn();
        assertThat(factsText()).contains("Evaluation starts" + format(early) + " (early: all orders are in)");
    }

    @Test
    @WithMockUser(username = "Alpha", roles = "USER")
    void af2_orderSheetBannerShowsTheEarlyStart() {
        earlyEvaluation(true);
        PLAYERS.forEach(name -> orders.submit(gameNumber, name));
        Instant early = schedule.earlyStart(game(), turnOne()).orElseThrow();

        UI.getCurrent().navigate("waiting-list"); // leave the start page built before the test data
        navigate(StartView.class);
        assertThat($(RouterLink.class).withClassName("dashboard-game").single().getElement().getTextRecursively())
                .contains("Evaluated early at " + format(early));
        UI.getCurrent().navigate("games/" + gameNumber + "/orders");
        assertThat(getCurrentView()).isInstanceOf(OrderSheetView.class);
        assertThat($(Paragraph.class).withClassName("order-status-early").single().getText())
                .isEqualTo("All orders are in. The turn is evaluated at " + format(early) + " unless orders change.");
    }

    @Test
    void af3_changeTheGameSettings() {
        assertThat(service.changeSettings(gameNumber, "Hydra", 10, true)).isEqualTo(new TurnChange.Saved());

        assertThat(game().getTurnIntervalDays()).isEqualTo(10);
        assertThat(game().isEarlyEvaluation()).isTrue();
        assertThat(turnOne().getDeadline()).as("the current deadline stays").isEqualTo(deadline);
        assertThat(news()).extracting(NewsItem::getBody).containsExactly(
                "From the next turn on, turns are evaluated every 10 days.",
                "Turns are now evaluated early when all orders are in: one hour after the last change.");

        service.changeSettings(gameNumber, "Hydra", 10, false);
        assertThat(news()).last().extracting(NewsItem::getBody)
                .isEqualTo("Turns are no longer evaluated early. They are evaluated at the deadline.");
        service.changeSettings(gameNumber, "Hydra", 10, false);
        assertThat(news()).as("nothing changed, nothing announced").hasSize(3);

        assertThat(service.changeSettings(gameNumber, "Hydra", 29, false))
                .isEqualTo(new TurnChange.Invalid("Enter 1 to 28 days."));
    }

    @Test
    void af3_fromThePage() {
        openTurn();
        new NumberFieldTester<>($(IntegerField.class).withCaption("Days between turns").single()).setValue(14);
        test($(Checkbox.class).withCaption("Evaluate early when all orders are in").single()).click();
        test($(Button.class).withText("Save settings").single()).click();

        assertThat(game().getTurnIntervalDays()).isEqualTo(14);
        assertThat(game().isEarlyEvaluation()).isTrue();

        new NumberFieldTester<>($(IntegerField.class).withCaption("Days between turns").single()).clear();
        test($(Button.class).withText("Save settings").single()).click();
        assertThat($(IntegerField.class).withCaption("Days between turns").single().isInvalid()).isTrue();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br04_onlyTheGamesOwnGameMasterChangesIt() {
        assertThat(service.overview(gameNumber, "Medusa", false)).isEmpty();
        assertThat(service.changeDeadline(gameNumber, "Medusa", deadline.minusSeconds(3600), null, ZoneOffset.UTC))
                .isEqualTo(new TurnChange.NotFound());
        assertThat(service.changeSettings(gameNumber, "Alpha", 3, true)).isEqualTo(new TurnChange.NotFound());
        assertThat(service.changeDeadline(gameNumber, "boss", deadline.minusSeconds(3600), null, ZoneOffset.UTC))
                .as("the admin reads only").isEqualTo(new TurnChange.NotFound());
        assertThat(turnOne().getDeadline()).isEqualTo(deadline);
        assertThat(game().getTurnIntervalDays()).isEqualTo(7);
    }

    @Test
    @WithMockUser(username = "Medusa", roles = "USER")
    void br04_otherUsersGetNotFound() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/turn");
        assertThat(getCurrentView()).isInstanceOf(HasErrorParameter.class);
    }

    @Test
    @WithMockUser(username = "boss", roles = "ADMIN")
    void br04_theAdminSeesItReadOnly() {
        openTurn();

        assertThat($(Paragraph.class).withClassName("game-read-only-note").exists()).isTrue();
        assertThat($(DateTimePicker.class).single().isReadOnly()).isTrue();
        assertThat($(IntegerField.class).single().isReadOnly()).isTrue();
        assertThat($(Button.class).withText("Save deadline").exists()).isFalse();
        assertThat($(Button.class).withText("Save settings").exists()).isFalse();
    }

    @Test
    void br05_evaluationStartsAtTheDeadlineWithoutEarlyStart() {
        assertThat(schedule.evaluationStart(game(), turnOne())).isEqualTo(deadline);
        assertThat(TurnSchedule.EARLY_DELAY).as("BR-06").isEqualTo(Duration.ofHours(1));
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openTurn() {
        navigate(StartView.class); // leave any view built before the test data
        UI.getCurrent().navigate("games/" + gameNumber + "/turn");
        assertThat(getCurrentView()).isInstanceOf(TurnManagementView.class);
    }

    private String cell(Grid<TurnOverview.EmpireOrders> grid, int row) {
        return test(grid).getCellComponent(row, 3).getElement().getTextRecursively();
    }

    private String factsText() {
        return $(DescriptionList.class).withClassName("game-facts").single().getElement().getTextRecursively();
    }

    private static String format(Instant instant) {
        return com.nassoman.aoe.ui.BrowserTime.format(instant, ZoneOffset.UTC);
    }

    /** As Hibernate stores it: UTC, whatever the JVM's zone is. */
    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private void earlyEvaluation(boolean on) {
        jdbc.update("UPDATE game SET early_evaluation = ?", on);
    }

    private long gameLengthVote() {
        return jdbc.queryForObject("SELECT id FROM vote WHERE vote_type = 'GAME_LENGTH'", Long.class);
    }

    private List<NewsItem> news() {
        return news.findAll().stream().filter(n -> n.getCategory() == NewsCategory.SCHEDULE)
                .sorted(java.util.Comparator.comparing(NewsItem::getId)).toList();
    }

    private Game game() {
        return games.findByGameNumber(gameNumber).orElseThrow();
    }

    private GameTurn turnOne() {
        return turns.findByGameAndTurnNumber(game(), 1).orElseThrow();
    }

    private AppUser account(String username, Role role) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(username.toLowerCase() + "@example.org");
        user.setRole(role);
        user.setEnabled(true);
        user.setPasswordHash(passwordEncoder.encode("correct-horse-battery"));
        user.setCreatedAt(Instant.now());
        user.setEmailConfirmedAt(Instant.now());
        return user;
    }
}
