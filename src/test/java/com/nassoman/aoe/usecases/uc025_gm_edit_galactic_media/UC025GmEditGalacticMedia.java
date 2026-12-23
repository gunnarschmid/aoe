package com.nassoman.aoe.usecases.uc025_gm_edit_galactic_media;

import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.evaluation.TurnEvaluationService.Result;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetState;
import com.nassoman.aoe.orders.OrderSheetView;
import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.grid.Grid;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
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
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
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

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

import com.nassoman.aoe.media.GalacticMediaService;
import com.nassoman.aoe.media.GalacticMediaView;
import com.nassoman.aoe.media.MediaDesk;
import com.nassoman.aoe.media.MediaResult;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.nassoman.aoe.orders.OrderIssue;
import com.nassoman.aoe.report.TurnReport;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
/**
 * UC-025: Game Master Edits the Galactic Media (spec/use-cases/use-case-025-gm-edit-galactic-media.md).
 * <p>
 * Hydra runs the game; Alpha … Hotel are players 1 … 8. The editor works on the open turn 1.
 */
@SpringBootTest
@WithMockUser(username = "Hydra", roles = "USER")
class UC025GmEditGalacticMedia extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired OrderSheetService service;
    @Autowired GalacticMediaService media;
    @Autowired RecordingMailer mailer;
    @Autowired TurnEvaluationService evaluation;
    @Autowired TurnReportService reports;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired GameRepository games;
    @Autowired GameTurnRepository turns;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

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
        mailer.reset();
    }

    @AfterEach
    void cleanUp() {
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

    static final String PRESS = "Bravo's fleets come in peace.";

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_step1_theGmSeesQueuedPressWithItsAuthorAndTheNewNames() {
        service.savePress(gameNumber, "Bravo", PRESS, "A friend");
        service.saveName(gameNumber, "Bravo", RenameTarget.EMPIRE, null, "Crabland");
        service.saveName(gameNumber, "Charlie", RenameTarget.PLANET, 3, "Eastgate");

        MediaDesk desk = media.desk(gameNumber, "Hydra", false).orElseThrow();

        assertThat(desk.turnNumber()).isEqualTo(1);
        assertThat(desk.canChange()).isTrue();
        assertThat(desk.press()).singleElement().satisfies(p -> {
            assertThat(p.author()).isEqualTo("Player 2 · Ruler 2 (Bravo)");
            assertThat(p.signature()).isEqualTo("A friend");
            assertThat(p.body()).isEqualTo(PRESS);
        });
        assertThat(desk.names()).extracting(n -> n.what() + ": " + n.oldName() + " → " + n.newName())
                .containsExactly("Empire: Empire 2 → Crabland", "Planet 3: Eastside → Eastgate");
        assertThat(desk.published()).as("the setup news of turn 0").isNotEmpty();
        assertThat(desk.reportTurn()).isZero();

        openMedia();
        assertThat(text()).contains("Player press (1)", "Player 2 · Ruler 2 (Bravo)", "signed \"A friend\"", PRESS,
                "New names (2)", "Empire: Empire 2 → Crabland", "Published with the report of turn 0");
    }

    @Test
    void mainFlow_step1_onlyTheGmAndTheAdminOpenTheEditor() {
        assertThat(media.desk(gameNumber, "Bravo", false)).isEmpty();
        assertThat(media.desk(gameNumber, "Bravo", true)).hasValueSatisfying(d -> assertThat(d.canChange()).isFalse());
        assertThat(media.writeEditorial(gameNumber, "Bravo", null, "Hi")).isInstanceOf(MediaResult.NotFound.class);
    }

    @Test
    void mainFlow_steps2to5_editorialsArePublishedWithTheReport_toAllOrToOneEmpire() {
        openMedia();
        test($(TextArea.class).withClassName("media-editorial").single()).setValue("Peace talks open on Earth.");
        test($(Button.class).withText("Save editorial").single()).click();
        assertThat(media.writeEditorial(gameNumber, "Hydra", 3, "Charlie, check your mail.")).isInstanceOf(MediaResult.Done.class);

        assertThat(sqlText("SELECT CONCAT(source, ':', category, ':', review_status) FROM news_item WHERE body = ?",
                "Peace talks open on Earth.")).isEqualTo("GAME_MASTER:EDITORIAL:PENDING");
        assertThat(text()).contains("To All empires", "Peace talks open on Earth.");
        assertThat(media.desk(gameNumber, "Hydra", false).orElseThrow().editorials()).extracting(MediaDesk.Editorial::to)
                .containsExactly("All empires", "Player 3 · Ruler 3");

        evaluate();

        assertThat(news(1, "Alpha")).contains(new TurnReport.News("Game master", "Peace talks open on Earth."))
                .noneMatch(n -> n.body().startsWith("Charlie"));
        assertThat(news(1, "Charlie")).contains(new TurnReport.News("Game master", "Charlie, check your mail."));
    }

    @Test
    void mainFlow_step2_editorialChecksAndRemoval() {
        assertThat(media.writeEditorial(gameNumber, "Hydra", null, "  ")).isInstanceOf(MediaResult.Rejected.class);
        assertThat(media.writeEditorial(gameNumber, "Hydra", null, "x".repeat(GalacticMediaService.MAX_EDITORIAL + 1)))
                .isInstanceOf(MediaResult.Rejected.class);
        assertThat(media.writeEditorial(gameNumber, "Hydra", 9, "Hi")).isInstanceOf(MediaResult.Rejected.class);

        openMedia();
        test($(TextArea.class).withClassName("media-editorial").single()).setValue(" ");
        test($(Button.class).withText("Save editorial").single()).click();
        assertThat($(TextArea.class).withClassName("media-editorial").single().getErrorMessage())
                .isEqualTo("Write the editorial first.");

        media.writeEditorial(gameNumber, "Hydra", null, "Oops");
        openMedia();
        test($(Button.class).withText("Remove").single()).click();
        assertThat(sql1("SELECT COUNT(*) FROM news_item WHERE source = 'GAME_MASTER'")).isZero();
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_rejectedPressIsNotPublishedAndTheAuthorIsToldPrivately() {
        service.savePress(gameNumber, "Bravo", PRESS, "The truth");
        openMedia();
        test($(Button.class).withText("Reject…").single()).click();
        Dialog dialog = $(Dialog.class).single();
        test($(Button.class, dialog).withText("Reject").single()).click();
        assertThat($(TextField.class, dialog).single().getErrorMessage()).as("a reason is needed")
                .isEqualTo("Give a short reason; the author sees it.");
        test($(TextField.class, dialog).single()).setValue("Another player's name as signature");
        test($(Button.class, dialog).withText("Reject").single()).click();

        assertThat(sqlText("SELECT CONCAT(review_status, ':', rejection_reason) FROM news_item WHERE source = 'PLAYER'"))
                .isEqualTo("REJECTED:Another player's name as signature");
        assertThat(text()).contains("Rejected", "Reason: Another player's name as signature");
        assertThat(mailer.sent()).singleElement().satisfies(m -> {
            assertThat(m.to()).isEqualTo("bravo@example.org");
            assertThat(m.body()).contains("Another player's name as signature", "/games/" + gameNumber + "/orders");
        });
        assertThat(service.state(gameNumber, "Bravo").orElseThrow().issues()).extracting(OrderIssue::message)
                .contains("The game master rejected your press: Another player's name as signature. "
                        + "It is not published unless you change it.");
        assertThat(service.state(gameNumber, "Charlie").orElseThrow().issues()).extracting(OrderIssue::message)
                .noneMatch(m -> m.contains("rejected"));

        evaluate();
        assertThat(news(1, "Alpha")).noneMatch(n -> n.body().equals(PRESS));
    }

    @Test
    void af1_theAuthorCanChangeRejectedPress_andTheGmCanAcceptItAgain() {
        service.savePress(gameNumber, "Bravo", PRESS, "");
        long id = media.desk(gameNumber, "Hydra", false).orElseThrow().press().getFirst().id();
        media.rejectPress(gameNumber, "Hydra", id, "Bad taste");

        service.savePress(gameNumber, "Bravo", PRESS, "");
        assertThat(status()).as("unchanged text stays rejected").isEqualTo("REJECTED");
        service.savePress(gameNumber, "Bravo", "A milder text.", "");
        assertThat(status()).as("reviewed again").isEqualTo("PENDING");

        media.rejectPress(gameNumber, "Hydra", id, "Still bad");
        openMedia();
        test($(Button.class).withText("Accept again").single()).click();
        assertThat(status()).isEqualTo("PENDING");

        evaluate();
        assertThat(news(1, "Alpha")).extracting(TurnReport.News::body).contains("A milder text.");
    }

    @Test
    void af2_aRejectedNameIsNotApplied() {
        service.saveName(gameNumber, "Bravo", RenameTarget.RULER, null, "Lord Rude");
        service.saveName(gameNumber, "Bravo", RenameTarget.PLANET, 2, "Crabbia");
        openMedia();
        test($(Button.class).withText("Reject").first()).click(); // the ruler name comes first
        assertThat(text()).contains("Ruler: Ruler 2 → Lord Rude", "Accept again");
        assertThat(sql1("SELECT COUNT(*) FROM rename_order WHERE rejected = TRUE AND new_name = 'Lord Rude'")).isEqualTo(1);
        assertThat(service.state(gameNumber, "Bravo").orElseThrow().issues()).extracting(OrderIssue::message)
                .contains("The game master rejected the name \"Lord Rude\" for your ruler; the previous name stays.");

        service.submit(gameNumber, "Bravo");
        evaluate();

        assertThat(reports.report(gameNumber, "Bravo", 1).orElseThrow().rulerName()).isEqualTo("Ruler 2");
        assertThat(sqlText("SELECT p.name FROM planet_turn_state p JOIN game_turn t ON t.id = p.turn_id "
                + "WHERE t.game_id = ? AND t.turn_number = 1 AND p.planet_number = 2", game().getId())).isEqualTo("Crabbia");
    }

    @Test
    void af2_aNewNameIsReviewedAgain_andARejectionCanBeUndone() {
        service.saveName(gameNumber, "Bravo", RenameTarget.EMPIRE, null, "Rudeland");
        long id = media.desk(gameNumber, "Hydra", false).orElseThrow().names().getFirst().id();
        media.rejectName(gameNumber, "Hydra", id, true);
        service.saveName(gameNumber, "Bravo", RenameTarget.EMPIRE, null, "Crabland");
        assertThat(media.desk(gameNumber, "Hydra", false).orElseThrow().names().getFirst().rejected()).isFalse();

        media.rejectName(gameNumber, "Hydra", id, true);
        assertThat(media.rejectName(gameNumber, "Hydra", id, false)).isInstanceOf(MediaResult.Done.class);
        service.submit(gameNumber, "Bravo");
        evaluate();
        assertThat(reports.report(gameNumber, "Bravo", 1).orElseThrow().empireName()).isEqualTo("Crabland");
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_systemNewsCanOnlyBeCommentedOn() {
        long system = jdbc.queryForObject("SELECT MIN(id) FROM news_item WHERE source = 'SYSTEM'", Long.class);
        assertThat(media.removeEditorial(gameNumber, "Hydra", system)).isInstanceOf(MediaResult.NotFound.class);
        assertThat(media.rejectPress(gameNumber, "Hydra", system, "No")).isInstanceOf(MediaResult.NotFound.class);

        openMedia();
        Div published = $(Div.class).withClassName("media-published").first();
        assertThat($(Button.class, published).withText("Remove").exists()).isFalse();
        test($(Button.class, published).withText("Comment").single()).click();
        assertThat($(TextArea.class).withClassName("media-editorial").single().getValue()).startsWith("On \"");
    }

    @Test
    void br02_theRecipientChoiceListsAllEmpiresAndEachActiveOne() {
        openMedia();
        @SuppressWarnings("unchecked")
        Select<MediaDesk.Recipient> to = $(Select.class).withClassName("media-recipient").single();
        assertThat(to.getEmptySelectionCaption()).isEqualTo("All empires");
        assertThat(to.getListDataView().getItems()).hasSize(8);
        test(to).selectItem("Player 4 · Ruler 4");
        test($(TextArea.class).withClassName("media-editorial").single()).setValue("For Delta only.");
        test($(Button.class).withText("Save editorial").single()).click();
        assertThat(sql1("SELECT COUNT(*) FROM news_item WHERE recipient_empire_id = ?", empireId(4))).isEqualTo(1);
    }

    @Test
    void br03_theAuthorStaysAnonymousToThePlayers() {
        service.savePress(gameNumber, "Bravo", PRESS, "");
        evaluate();
        assertThat(news(1, "Alpha")).contains(new TurnReport.News("Anonymous", PRESS));
    }

    @Test
    void br04_whenTheGmDoesNothingThePressIsPublishedUnchanged() {
        service.savePress(gameNumber, "Bravo", PRESS, "A friend");
        evaluate();
        assertThat(news(1, "Alpha")).contains(new TurnReport.News("A friend", PRESS));
    }

    @Test
    void noChangesWhileTheTurnIsBeingEvaluated() {
        service.savePress(gameNumber, "Bravo", PRESS, "");
        long id = media.desk(gameNumber, "Hydra", false).orElseThrow().press().getFirst().id();
        sql("UPDATE game_turn SET status = 'EVALUATING' WHERE game_id = ? AND turn_number = 1", game().getId());

        assertThat(media.desk(gameNumber, "Hydra", false).orElseThrow().canChange()).isFalse();
        assertThat(media.rejectPress(gameNumber, "Hydra", id, "Too late")).isInstanceOf(MediaResult.NotFound.class);
        openMedia();
        assertThat(text()).contains("The turn is being evaluated");
        assertThat($(Button.class).withText("Save editorial").exists()).isFalse();
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openMedia() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/media");
        assertThat(getCurrentView()).isInstanceOf(GalacticMediaView.class);
    }

    private String text() {
        return getCurrentView().getElement().getTextRecursively();
    }

    private List<TurnReport.News> news(int turnNumber, String player) {
        return reports.report(gameNumber, player, turnNumber).orElseThrow().news();
    }

    private String status() {
        return sqlText("SELECT review_status FROM news_item WHERE source = 'PLAYER'");
    }

    private long empireId(int player) {
        return jdbc.queryForObject("SELECT id FROM empire WHERE game_id = ? AND player_number = ?", Long.class,
                game().getId(), player);
    }

    private void passDeadline() {
        sql("UPDATE game_turn SET deadline = ? WHERE game_id = ? AND status = 'OPEN'",
                LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1), game().getId());
    }

    private List<Result> evaluate() {
        passDeadline();
        return evaluation.startDue();
    }

    private void sql(String statement, Object... args) {
        jdbc.update(statement, args);
    }

    private int sql1(String query, Object... args) {
        return jdbc.queryForObject(query, Integer.class, args);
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
