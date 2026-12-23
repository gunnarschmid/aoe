package com.nassoman.aoe.usecases.uc018_player_send_press_and_messages;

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
import com.nassoman.aoe.orders.PressOrders;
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
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.checkbox.Checkbox;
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

/**
 * UC-018: Player Writes Galactic Media Press and Secret Messages
 * (spec/use-cases/use-case-018-player-send-press-and-messages.md), with publishing and delivery
 * in the evaluation (UC-021 step 12).
 * <p>
 * Alpha is player 1 (Ruler 1), Bravo player 2 (Ruler 2).
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC018PlayerSendPressAndMessages extends SpringBrowserlessTest {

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
        for (String table : List.of("game_turn", "empire", "game", "home_planet_preference", "waiting_list_entry",
                "password_reset", "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    static final String THREE_LINES = "Hear ye, rulers of the galaxy!\nThe Empire of Earth wants peace.\nFor now.";

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_steps1to2_5to6_pressWithLineCounterIsStoredUnpublished() {
        openPress();
        assertThat(field("Signature").getValue()).as("own name by default").isEqualTo("Ruler 1");
        assertThat(saveButton().isEnabled()).isFalse();

        test($(TextArea.class).withCaption("Press").single()).setValue(THREE_LINES);
        test(field("Signature")).setValue("The Watcher");
        assertThat(lineCounter()).isEqualTo("3 of 8 lines");
        test(saveButton()).click();

        assertThat(jdbc.queryForList("SELECT CONCAT(source, ':', category, ':', review_status, ':', signature, ':', "
                + "author_empire_id) FROM news_item WHERE source = 'PLAYER'", String.class))
                .containsExactly("PLAYER:PRESS:PENDING:The Watcher:" + empireId(1));
        assertThat(press().body()).isEqualTo(THREE_LINES);
        assertThat(summaryText()).contains("Press3 of 8 lines, signed The Watcher");
    }

    @Test
    void mainFlow_steps3to6_queuedMessage() {
        openPress();
        @SuppressWarnings("unchecked")
        ComboBox<PressOrders.Recipient> to = $(ComboBox.class).withCaption("To").single();
        test(to).selectItem("2 Ruler 2");
        test($(TextArea.class).withCaption("Message").single()).setValue("Shall we split Crab's neighbours?");
        test($(Checkbox.class).withCaption("Show my name").single()).click(); // hide the sender
        test($(Button.class).withText("Send").single()).click();

        assertThat(messages()).containsExactly("2:Shall we split Crab's neighbours?:FALSE:FALSE:undelivered");
        assertThat($(Div.class).withClassName("press-item").single().getElement().getTextRecursively())
                .isEqualTo("To 2 Ruler 2 · anonymousQueuedShall we split Crab's neighbours?Remove");
        assertThat(summaryText()).contains("To 2 Ruler 2Queued");

        test($(Button.class).withText("Remove").single()).click();
        assertThat(messages()).isEmpty();
    }

    @Test
    void mainFlow_step7_evaluationPublishesPressAndDeliversMessages() {
        service.savePress(gameNumber, "Alpha", THREE_LINES, "The Watcher");
        service.sendMessage(gameNumber, "Alpha", 2, "Signed message", true, false);
        service.sendMessage(gameNumber, "Alpha", 2, "Anonymous message", false, false);

        evaluate();

        assertThat(sqlText("SELECT review_status FROM news_item WHERE source = 'PLAYER'")).isEqualTo("PUBLISHED");
        assertThat(sql1("SELECT COUNT(*) FROM secret_message WHERE delivered_at IS NULL")).isZero();
        TurnReport bravo = reports.report(gameNumber, "Bravo", 1).orElseThrow();
        assertThat(bravo.news()).contains(new TurnReport.News("The Watcher", THREE_LINES));
        assertThat(bravo.messages()).containsExactly(new TurnReport.Message("Ruler 1", "Signed message", false),
                new TurnReport.Message("Unknown sender", "Anonymous message", false));
        assertThat(reports.report(gameNumber, "Charlie", 1).orElseThrow().messages()).isEmpty();
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_pressTooLong() {
        String nine = "1\n2\n3\n4\n5\n6\n7\n8\n9";
        assertThat(service.savePress(gameNumber, "Alpha", nine, "X"))
                .isEqualTo(new OrderResult.Rejected("Press has at most 8 lines; this text has 9."));
        assertThat(PressOrders.lines("x".repeat(81) + "\n\n\n")).as("a long line counts twice, trailing lines not")
                .isEqualTo(2);

        openPress();
        test($(TextArea.class).withCaption("Press").single()).setValue("1\n2\n3\n4\n5\n6\n7\n" + "y".repeat(90));
        assertThat(lineCounter()).isEqualTo("9 of 8 lines");
        assertThat(saveButton().isEnabled()).as("blocked").isFalse();
        assertThat($(TextArea.class).withCaption("Press").single().isInvalid()).isTrue();
        assertThat(sql1("SELECT COUNT(*) FROM news_item WHERE source = 'PLAYER'")).isZero();
    }

    @Test
    void af2_expressMessageIsDeliveredAtOnce() {
        assertThat(service.sendMessage(gameNumber, "Alpha", 2, "Now!", true, true)).isInstanceOf(OrderResult.Saved.class);

        assertThat(messages()).containsExactly("2:Now!:TRUE:TRUE:delivered");
        assertThat(service.state(gameNumber, "Bravo").orElseThrow().press().received())
                .extracting(PressOrders.MessageItem::other, PressOrders.MessageItem::body)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Ruler 1", "Now!"));
        long id = jdbc.queryForObject("SELECT id FROM secret_message", Long.class);
        assertThat(service.removeMessage(gameNumber, "Alpha", id))
                .isEqualTo(new OrderResult.Rejected("This message was already delivered."));

        evaluate();
        assertThat(reports.report(gameNumber, "Bravo", 1).orElseThrow().messages())
                .containsExactly(new TurnReport.Message("Ruler 1", "Now!", true));
    }

    @Test
    void af3_eliminatedOrResignedEmpiresAreNoRecipients() {
        sql("UPDATE empire SET status = 'ELIMINATED' WHERE id = ?", empireId(3));
        sql("UPDATE empire SET status = 'RESIGNED' WHERE id = ?", empireId(4));

        assertThat(press().recipients()).extracting(PressOrders.Recipient::playerNumber).containsExactly(2, 5, 6, 7, 8);
        assertThat(service.sendMessage(gameNumber, "Alpha", 3, "Hello?", true, false))
                .isEqualTo(new OrderResult.Rejected("Pick an empire that is still in the game."));
        assertThat(service.sendMessage(gameNumber, "Alpha", 1, "Me", true, false)).as("not to oneself")
                .isInstanceOf(OrderResult.Rejected.class);
    }

    @Test
    void af4ofUc006_readOnlyAfterTheDeadline() {
        passDeadline();

        assertThat(service.savePress(gameNumber, "Alpha", "Late", "X")).isEqualTo(new OrderResult.Locked(1));
        assertThat(service.sendMessage(gameNumber, "Alpha", 2, "Late", true, true)).isEqualTo(new OrderResult.Locked(1));
        openPress();
        assertThat($(TextArea.class).withCaption("Press").single().isReadOnly()).isTrue();
        assertThat($(Button.class).withText("Send").exists()).isFalse();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_emptyTextRemovesThePress() {
        service.savePress(gameNumber, "Alpha", THREE_LINES, "X");
        service.savePress(gameNumber, "Alpha", "  \n", "X");

        assertThat(sql1("SELECT COUNT(*) FROM news_item WHERE source = 'PLAYER'")).isZero();
        assertThat(press().hasPress()).isFalse();
    }

    @Test
    void br02_neverAnotherPlayersName_authorHidden() {
        assertThat(service.savePress(gameNumber, "Alpha", "Hi", "ruler 2"))
                .isEqualTo(new OrderResult.Rejected("You cannot sign with another player's name."));
        assertThat(service.savePress(gameNumber, "Alpha", "Hi", "Bravo")).as("a user name")
                .isInstanceOf(OrderResult.Rejected.class);
        assertThat(service.savePress(gameNumber, "Alpha", "Hi", "Alpha")).as("the own name")
                .isInstanceOf(OrderResult.Saved.class);
        assertThat(service.savePress(gameNumber, "Alpha", "Hi", "x".repeat(51)))
                .isEqualTo(new OrderResult.Rejected("Signatures have at most 50 characters."));

        evaluate();
        assertThat(reports.report(gameNumber, "Bravo", 1).orElseThrow().news())
                .filteredOn(n -> n.body().equals("Hi")).extracting(TurnReport.News::source).containsExactly("Alpha");
    }

    @Test
    void br04_pressAndMessagesLeaveASubmittedSheetSubmitted() {
        service.submit(gameNumber, "Alpha");

        assertThat(service.savePress(gameNumber, "Alpha", "Hi", "X")).isEqualTo(new OrderResult.Saved(false));
        service.sendMessage(gameNumber, "Alpha", 2, "Hi", true, false);
        assertThat(state().status()).isEqualTo(OrderSheetStatus.SUBMITTED);
    }

    @Test
    void br05_pressTheGmRejectedIsNotPublished() {
        service.savePress(gameNumber, "Alpha", "Rude words", "X");
        sql("UPDATE news_item SET review_status = 'REJECTED', rejection_reason = 'Bad taste' WHERE source = 'PLAYER'");

        evaluate();

        assertThat(sqlText("SELECT review_status FROM news_item WHERE source = 'PLAYER'")).isEqualTo("REJECTED");
        assertThat(reports.report(gameNumber, "Bravo", 1).orElseThrow().news())
                .extracting(TurnReport.News::body).doesNotContain("Rude words");
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openPress() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/orders");
        assertThat(getCurrentView()).isInstanceOf(OrderSheetView.class);
        test($(Button.class).withText(state().editable() ? "Edit" : "View").all().get(5)).click(); // after Special orders
        assertThat($(Div.class).withClassName("press-section").exists()).isTrue();
    }

    private Button saveButton() {
        return $(Button.class).withText("Save press").single();
    }

    private String lineCounter() {
        return $(Span.class).withClassName("press-lines").single().getText();
    }

    private PressOrders press() {
        return state().press();
    }

    private List<String> messages() {
        return jdbc.queryForList("SELECT CONCAT(r.player_number, ':', m.body, ':', m.is_express, ':', m.show_sender, ':', "
                + "CASE WHEN m.delivered_at IS NULL THEN 'undelivered' ELSE 'delivered' END) FROM secret_message m "
                + "JOIN empire r ON r.id = m.recipient_empire_id ORDER BY m.id", String.class);
    }

    private OrderSheetState state() {
        return service.state(gameNumber, "Alpha").orElseThrow();
    }

    private TextField field(String label) {
        return $(TextField.class).withCaption(label).single();
    }

    private String summaryText() {
        return $(Div.class).withClassName("order-summary").single().getElement().getTextRecursively();
    }

    private long empireId(int player) {
        return jdbc.queryForObject("SELECT id FROM empire WHERE game_id = ? AND player_number = ?", Long.class,
                game().getId(), player);
    }

    private void passDeadline() {
        sql("UPDATE game_turn SET deadline = ? WHERE id = ?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1),
                turn(1).getId());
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
