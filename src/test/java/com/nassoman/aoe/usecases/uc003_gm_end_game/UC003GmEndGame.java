package com.nassoman.aoe.usecases.uc003_gm_end_game;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameEndService;
import com.nassoman.aoe.games.GameEndService.Choice;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.EndReason;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.report.TurnReport;
import com.nassoman.aoe.report.TurnReportService;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.TextArea;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

/**
 * UC-003: Game Master Ends a Game Manually (spec/use-cases/use-case-003-gm-end-game.md).
 * <p>
 * Hydra runs game "Dawn"; Alpha … Hotel are players 1 … 8. Turn 1 is evaluated before each
 * test, so turn 2 is open.
 */
@SpringBootTest
@WithMockUser(username = "Hydra", roles = "USER")
class UC003GmEndGame extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");
    static final String REASON = "Too many players left.";

    @Autowired GameEndService ending;
    @Autowired com.nassoman.aoe.dashboard.DashboardService dashboard;
    @Autowired RecordingMailer mailer;
    @Autowired OrderSheetService orders;
    @Autowired TurnReportService reports;
    @Autowired TurnEvaluationService evaluation;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired GameTurnRepository turns;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean GameRepository games;

    int gameNumber;

    @BeforeEach
    void setUp() {
        cleanUp();
        AppUser hydra = users.save(account("Hydra"));
        for (int i = 0; i < PLAYERS.size(); i++) {
            users.save(account(PLAYERS.get(i)));
            waitingList.join(PLAYERS.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        gameNumber = ((CreateGameResult.Created) gameCreation.createGame("Dawn", hydra.getId())).gameNumber();
        List<Long> seats = setup.candidates(gameNumber).stream().map(SetupCandidate::entryId).toList();
        setup.start(gameNumber, "Hydra", seats, Instant.now().plus(7, ChronoUnit.DAYS), NeutralStrategies.DEFAULT, List.of());
        evaluate();
        assertThat(turn(2).getStatus()).isEqualTo(TurnStatus.OPEN);
        mailer.reset();
        mailer.setFailing(false);
    }

    @AfterEach
    void cleanUp() {
        reset(games);
        for (String table : List.of("hall_of_fame_entry", "rule_variant", "secret_message", "spy_report", "combat_participant",
                "combat_report", "political_points_order", "rename_order", "home_planet_order", "relation_order",
                "cargo_order", "flight_order", "production_order", "vote_ballot", "order_sheet", "gnp_entry", "news_item",
                "vote", "cargo_shipment", "fleet", "political_relation", "empire_turn_state", "planet_turn_state")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("UPDATE game SET winner_empire_id = NULL");
        for (String table : List.of("game_turn", "seat_departure", "empire", "game", "home_planet_preference", "waiting_list_entry",
                "password_reset", "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_endWithResult_theGnpLeaderWinsAndEveryPlayerGoesIntoTheHallOfFame() {
        openGamePage();
        test($(Button.class).withText("End game").single()).click();
        Dialog dialog = $(Dialog.class).single();
        assertThat(dialog.getHeaderTitle()).isEqualTo("End game " + gameNumber);
        @SuppressWarnings("unchecked")
        RadioButtonGroup<Choice> choice = $(RadioButtonGroup.class).single();
        assertThat(choice.getValue()).as("step 1: End with result first").isEqualTo(Choice.WITH_RESULT);
        assertThat(dialog.getElement().getTextRecursively()).contains("End with result", "Cancel game", "Hall of Fame");

        test($(TextArea.class).single()).setValue(REASON);
        confirm();

        Game game = game();
        assertThat(game.getStatus()).isEqualTo(GameStatus.ENDED); // step 3
        assertThat(game.getEndReason()).isEqualTo(EndReason.GM_ABORT);
        assertThat(game.getEndedAt()).isNotNull();
        long leader = sqlLong("SELECT empire_id FROM gnp_entry WHERE turn_id = ? ORDER BY gnp, empire_id LIMIT 1", turn(1).getId());
        assertThat(sqlLong("SELECT winner_empire_id FROM game WHERE id = ?", game.getId())).isEqualTo(leader);
        assertThat(turn(2).getStatus()).isEqualTo(TurnStatus.CLOSED); // step 4
        assertThat(sql1("SELECT COUNT(*) FROM planet_turn_state WHERE turn_id = ?", turn(2).getId())).as("BR-04").isZero();
        assertThat(dashboard.gamesOf("Alpha")).singleElement().satisfies(g -> assertThat(g.currentTurn())
                .as("the last evaluated turn, not the closed one").isEqualTo(1));

        // step 5: the reason is kept beside the reports, which never change (UC-012 BR-05)
        assertThat(sqlText("SELECT end_message FROM game WHERE id = ?", game.getId())).isEqualTo(REASON);
        assertThat(sql1("SELECT COUNT(*) FROM news_item WHERE category = 'GAME_END'")).isZero();

        assertThat(sql1("SELECT COUNT(*) FROM hall_of_fame_entry WHERE game_id = ?", game.getId())).isEqualTo(8); // step 6
        assertThat(sqlText("SELECT victory_type FROM hall_of_fame_entry WHERE final_rank = 1")).isEqualTo("GM_ABORT");
        assertThat(sql1("SELECT COUNT(*) FROM hall_of_fame_entry WHERE victory_type IS NOT NULL")).isEqualTo(1);

        assertThat(lastNotification()).isEqualTo("The game has ended."); // step 8
        assertThat($(Button.class).withText("End game").exists()).isFalse();
        assertThat(text()).contains("Ended by the game master. Winner: ", "Turns played1").doesNotContain("open for orders");
    }

    @Test
    void mainFlow_cancelGame_hasNoWinnerAndNoHallOfFame() {
        openGamePage();
        test($(Button.class).withText("End game").single()).click();
        @SuppressWarnings("unchecked")
        RadioButtonGroup<Choice> choice = $(RadioButtonGroup.class).single();
        choice.setValue(Choice.CANCEL);
        test($(TextArea.class).single()).setValue("The galaxy was lost in a server fire");
        confirm();

        Game game = game();
        assertThat(game.getStatus()).isEqualTo(GameStatus.ENDED);
        assertThat(game.getEndReason()).isEqualTo(EndReason.GM_ABORT);
        assertThat(game.getWinner()).isNull();
        assertThat(sql1("SELECT COUNT(*) FROM hall_of_fame_entry")).isZero();
        assertThat(sqlText("SELECT end_message FROM game WHERE id = ?", game.getId()))
                .as("a full stop is added").isEqualTo("The galaxy was lost in a server fire.");
        assertThat(lastNotification()).isEqualTo("The game has been cancelled.");
        assertThat(text()).contains("Ended by the game master.").doesNotContain("Winner:");
    }

    @Test
    void mainFlow_step4_theOpenTurnsSheetsAreKeptButNeverEvaluated() {
        assertThat(orders.submit(gameNumber, "Alpha")).isInstanceOf(OrderResult.Submitted.class);

        assertThat(ending.end(gameNumber, "Hydra", Choice.WITH_RESULT, REASON)).isInstanceOf(GameEndService.Result.Done.class);

        assertThat(sqlText("SELECT status FROM order_sheet WHERE turn_id = ?", turn(2).getId())).isEqualTo("SUBMITTED");
        passDeadline();
        assertThat(evaluation.startDue()).as("BR-04: the closed turn is never evaluated").isEmpty();
        assertThat(turn(2).getStatus()).isEqualTo(TurnStatus.CLOSED);
    }

    @Test
    void mainFlow_endingBeforeTheFirstEvaluation_usesTheStartingTable() {
        cleanUp();
        AppUser hydra = users.save(account("Hydra"));
        for (int i = 0; i < PLAYERS.size(); i++) {
            users.save(account(PLAYERS.get(i)));
            waitingList.join(PLAYERS.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        gameNumber = ((CreateGameResult.Created) gameCreation.createGame("Dawn", hydra.getId())).gameNumber();
        setup.start(gameNumber, "Hydra", setup.candidates(gameNumber).stream().map(SetupCandidate::entryId).toList(),
                Instant.now().plus(7, ChronoUnit.DAYS), NeutralStrategies.DEFAULT, List.of());

        assertThat(ending.end(gameNumber, "Hydra", Choice.WITH_RESULT, REASON)).isInstanceOf(GameEndService.Result.Done.class);

        assertThat(game().getWinner()).isNotNull();
        assertThat(turn(1).getStatus()).isEqualTo(TurnStatus.CLOSED);
        assertThat(game().getEndMessage()).isEqualTo(REASON);
    }

    @Test
    void mainFlow_everyPlayerGetsAnEmail_withTheReasonAndTheWinner() {
        sql("UPDATE app_user SET enabled = FALSE WHERE username = 'Hotel'");

        ending.end(gameNumber, "Hydra", Choice.WITH_RESULT, REASON);

        assertThat(mailer.sent()).extracting(RecordingMailer.Mail::to)
                .containsExactlyInAnyOrder("alpha@example.org", "bravo@example.org", "charlie@example.org", "delta@example.org",
                        "echo@example.org", "foxtrot@example.org", "golf@example.org"); // not the disabled account
        RecordingMailer.Mail alpha = mailer.sent().stream().filter(m -> m.to().equals("alpha@example.org")).findFirst().orElseThrow();
        assertThat(alpha.subject()).isEqualTo("Ashes of Empire: game " + gameNumber + " has ended");
        assertThat(alpha.body()).startsWith("Hello Alpha,\n\nThe game master has ended game " + gameNumber + ", \"Dawn\": " + REASON)
                .contains("The winner is Ruler ", "The final standings:", "/games/" + gameNumber + "/standings");
    }

    @Test
    void mainFlow_aCancelledGameSaysSoInTheEmail() {
        ending.end(gameNumber, "Hydra", Choice.CANCEL, "Server move");

        assertThat(mailer.sent()).hasSize(8);
        assertThat(mailer.last().body()).contains(": Server move.", "cancelled without a result").doesNotContain("winner");
    }

    @Test
    void mainFlow_aFailingMailDoesNotUndoTheEnd() {
        mailer.setFailing(true);

        assertThat(ending.end(gameNumber, "Hydra", Choice.CANCEL, REASON)).isInstanceOf(GameEndService.Result.Done.class);

        assertThat(game().getStatus()).isEqualTo(GameStatus.ENDED);
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_backClosesTheDialogWithoutChanges() {
        openGamePage();
        test($(Button.class).withText("End game").single()).click();
        test($(TextArea.class).single()).setValue(REASON);

        test($(Button.class).withText("Back").single()).click();

        assertThat($(Dialog.class).exists()).isFalse();
        assertThat(game().getStatus()).isEqualTo(GameStatus.ACTIVE);
        assertThat(turn(2).getStatus()).isEqualTo(TurnStatus.OPEN);
    }

    @Test
    void af2_anEndedGameCannotBeEndedAgain() {
        ending.end(gameNumber, "Hydra", Choice.CANCEL, REASON);

        assertThat(ending.check(gameNumber, "Hydra")).hasValue("This game has already ended.");
        assertThat(ending.end(gameNumber, "Hydra", Choice.WITH_RESULT, REASON))
                .isEqualTo(new GameEndService.Result.Rejected("This game has already ended."));
        assertThat(game().getEndMessage()).isEqualTo(REASON);
    }

    @Test
    @WithMockUser(username = "Alpha", roles = "USER")
    void af3_br01_onlyTheGamesGmCanEndIt() {
        assertThat(ending.end(gameNumber, "Alpha", Choice.CANCEL, REASON))
                .isEqualTo(new GameEndService.Result.Rejected("You do not have permission to end this game."));
        assertThat(ending.end(gameNumber, "Root", Choice.CANCEL, REASON)).isInstanceOf(GameEndService.Result.Rejected.class);
        assertThat(ending.check(gameNumber, null)).hasValue("You do not have permission to end this game.");
        assertThat(game().getStatus()).isEqualTo(GameStatus.ACTIVE);
    }

    @Test
    @WithMockUser(username = "Root", roles = "ADMIN")
    void af3_theAdminSeesNoEndButton() {
        users.save(admin("Root"));
        openGamePage();
        assertThat($(Button.class).withText("End game").exists()).isFalse();
    }

    @Test
    void af4_br02_notWhileATurnIsBeingEvaluated() {
        openGamePage();
        sql("UPDATE game_turn SET status = 'EVALUATING' WHERE id = ?", turn(2).getId());

        test($(Button.class).withText("End game").single()).click();

        assertThat($(Dialog.class).exists()).isFalse();
        assertThat(lastNotification()).isEqualTo("Wait until the evaluation has finished.");
        assertThat(ending.end(gameNumber, "Hydra", Choice.CANCEL, REASON))
                .isEqualTo(new GameEndService.Result.Rejected("Wait until the evaluation has finished."));
        assertThat(game().getStatus()).isEqualTo(GameStatus.ACTIVE);
    }

    @Test
    void af5_databaseErrorKeepsTheGameActive() {
        openGamePage();
        test($(Button.class).withText("End game").single()).click();
        test($(TextArea.class).single()).setValue(REASON);
        doThrow(new DataAccessResourceFailureException("down")).when(games).save(any(Game.class));

        confirm();

        assertThat(lastNotification()).isEqualTo(Texts.t(GameAdminView.END_FAILED));
        assertThat($(Dialog.class).exists()).as("the GM can try again").isTrue();
        reset(games);
        assertThat(game().getStatus()).isEqualTo(GameStatus.ACTIVE);
        assertThat(turn(2).getStatus()).isEqualTo(TurnStatus.OPEN);
        assertThat(sql1("SELECT COUNT(*) FROM hall_of_fame_entry")).isZero();
        assertThat(mailer.sent()).as("no mail when nothing was stored").isEmpty();
    }

    @Test
    void step2_aReasonIsRequired() {
        openGamePage();
        test($(Button.class).withText("End game").single()).click();

        confirm();

        TextArea reason = $(TextArea.class).single();
        assertThat(reason.isInvalid()).isTrue();
        assertThat(reason.getErrorMessage()).isEqualTo("Enter a reason.");
        assertThat(game().getStatus()).isEqualTo(GameStatus.ACTIVE);
        assertThat(ending.end(gameNumber, "Hydra", Choice.CANCEL, "x".repeat(GameEndService.MAX_REASON + 1)))
                .isEqualTo(new GameEndService.Result.Rejected(GameEndService.reasonTooLong()));
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br02_aGameInSetUpCannotBeEnded() {
        sql("UPDATE game SET status = 'SETUP' WHERE id = ?", game().getId());
        assertThat(ending.end(gameNumber, "Hydra", Choice.CANCEL, REASON)).isInstanceOf(GameEndService.Result.Rejected.class);
    }

    @Test
    void br03_noMoreOrdersAfterTheEnd() {
        ending.end(gameNumber, "Hydra", Choice.WITH_RESULT, REASON);

        assertThat(orders.submit(gameNumber, "Alpha")).isInstanceOf(OrderResult.NotFound.class);
        assertThat(orders.state(gameNumber, "Alpha")).isEmpty();
    }

    @Test
    @WithMockUser(username = "Alpha", roles = "USER")
    void br05_playersCanStillReadTheirReports_unchanged_withTheReasonBesideThem() {
        List<String> before = reports.report(gameNumber, "Alpha", null).orElseThrow().news().stream()
                .map(TurnReport.News::body).toList();

        ending.end(gameNumber, "Hydra", Choice.WITH_RESULT, REASON);

        TurnReport report = reports.report(gameNumber, "Alpha", null).orElseThrow();
        assertThat(report.turnNumber()).isEqualTo(1);
        assertThat(report.news()).extracting(TurnReport.News::body).as("UC-012 BR-05").isEqualTo(before);
        assertThat(reports.report(gameNumber, "Alpha", 0)).isPresent();

        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/report");
        assertThat(text()).contains("The game master ended the game on ", ": " + REASON, "Final standings");
        UI.getCurrent().navigate("games/" + gameNumber + "/standings");
        assertThat(text()).contains("The game master ended the game on ", ": " + REASON);
    }

    @Test
    @WithMockUser(username = "Alpha", roles = "USER")
    void br05_aCancelledGameShowsTheReasonOnTheStandingsPage() {
        ending.end(gameNumber, "Hydra", Choice.CANCEL, "Server fire");

        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/standings");
        assertThat(text()).contains("The game master ended the game on ", ": Server fire.", "no final standings");
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void confirm() {
        test($(Dialog.class).single().getFooter().getElement().getChildren()
                .map(e -> e.getComponent().orElseThrow()).filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.getText().equals("End game")).findFirst().orElseThrow()).click();
    }

    private void openGamePage() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/admin");
        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);
    }

    private String lastNotification() {
        return test($(Notification.class).last()).getText();
    }

    private String text() {
        return getCurrentView().getElement().getTextRecursively();
    }

    private void passDeadline() {
        sql("UPDATE game_turn SET deadline = ? WHERE game_id = ? AND status = 'OPEN'",
                LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1), game().getId());
    }

    private void evaluate() {
        passDeadline();
        evaluation.startDue();
    }

    private void sql(String statement, Object... args) {
        jdbc.update(statement, args);
    }

    private int sql1(String query, Object... args) {
        return jdbc.queryForObject(query, Integer.class, args);
    }

    private long sqlLong(String query, Object... args) {
        return jdbc.queryForObject(query, Long.class, args);
    }

    private String sqlText(String query, Object... args) {
        return jdbc.queryForObject(query, String.class, args);
    }

    private Game game() {
        return games.findByGameNumber(gameNumber).orElseThrow();
    }

    private GameTurn turn(int number) {
        return turns.findByGameAndTurnNumber(game(), number).orElseThrow();
    }

    private AppUser admin(String username) {
        AppUser user = account(username);
        user.setRole(Role.ADMIN);
        return user;
    }

    private AppUser account(String username) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(username.toLowerCase() + "@example.org");
        user.setRole(Role.USER);
        user.setEnabled(true);
        user.setPasswordHash(passwordEncoder.encode("correct-horse-battery"));
        user.setCreatedAt(Instant.now());
        user.setEmailConfirmedAt(Instant.now());
        return user;
    }
}
