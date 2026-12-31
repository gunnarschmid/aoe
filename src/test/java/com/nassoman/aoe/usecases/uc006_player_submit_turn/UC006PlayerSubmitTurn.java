package com.nassoman.aoe.usecases.uc006_player_submit_turn;

import com.nassoman.aoe.dashboard.DashboardService;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.vote.Vote;
import com.nassoman.aoe.model.vote.VoteBallot;
import com.nassoman.aoe.model.vote.VoteStatus;
import com.nassoman.aoe.model.vote.VoteType;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.orders.OrderIssue;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSection;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetView;
import com.nassoman.aoe.report.TurnReportView;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.vote.VoteRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberFieldTester;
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
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

/**
 * UC-006: Player Submits (and Revises) Their Orders for a Turn
 * (spec/use-cases/use-case-006-player-submit-turn.md).
 * <p>
 * Every player wishes for a different home planet, so Alpha is player 1. The game has the
 * game-length vote and one rule question.
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC006PlayerSubmitTurn extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");
    static final String RULE_QUESTION = "Allow cargo through hostile orbits?";

    @Autowired OrderSheetService service;
    @Autowired DashboardService dashboard;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired GameRepository games;
    @Autowired GameTurnRepository turns;
    @Autowired EmpireRepository empires;
    @Autowired VoteRepository votes;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean OrderSheetRepository sheets;

    int gameNumber;

    @BeforeEach
    void setUp() {
        cleanUp();
        AppUser hydra = users.save(account("Hydra"));
        users.save(account("Medusa"));
        for (int i = 0; i < PLAYERS.size(); i++) {
            users.save(account(PLAYERS.get(i)));
            waitingList.join(PLAYERS.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        gameNumber = ((CreateGameResult.Created) gameCreation.createGame("Dawn", hydra.getId())).gameNumber();
        List<Long> seats = setup.candidates(gameNumber).stream().map(SetupCandidate::entryId).toList();
        setup.start(gameNumber, "Hydra", seats, Instant.now().plus(7, ChronoUnit.DAYS), NeutralStrategies.DEFAULT,
                List.of(RULE_QUESTION));
    }

    @AfterEach
    void cleanUp() {
        reset(sheets);
        for (String table : List.of("vote_ballot", "order_sheet", "gnp_entry", "news_item", "vote", "fleet",
                "political_relation", "empire_turn_state", "planet_turn_state", "game_turn", "empire", "game",
                "home_planet_preference", "waiting_list_entry", "password_reset", "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_step1_summaryOfAllSectionsWithWarnings() {
        openOrders();

        assertThat($(H1.class).single().getText()).isEqualTo("Orders for turn 1");
        assertThat($(H3.class).all().stream().map(H3::getText))
                .containsExactlyElementsOf(Arrays.stream(OrderSection.values()).map(OrderSection::label).toList());
        assertThat(summaryText()).contains("Game lengthNot voted", RULE_QUESTION + "Not voted",
                "ProductionEditNo orders.", "FlightsEditNo flights ordered.", "CargoEditNo cargo ordered.", "DiplomacyEditNo changes.", "Special ordersEditNo orders.", "Press & messagesEditNo press or messages.");
        assertThat($(ListItem.class).all().stream().map(ListItem::getText))
                .anyMatch(text -> text.startsWith("Warning: You have not voted on the game length."));
        assertThat(bannerText()).contains("Draft", "Not submitted yet.");
    }

    @Test
    void mainFlow_steps2to5_submit() {
        setNmr(2);
        Instant before = Instant.now();
        openOrders();

        test($(Button.class).withText("Submit orders").single()).click();

        OrderSheet sheet = sheet();
        assertThat(sheet.getStatus()).isEqualTo(OrderSheetStatus.SUBMITTED);
        assertThat(sheet.getSubmittedAt()).isBetween(before, Instant.now()); // BR-05: server time
        assertThat(alpha().getConsecutiveNmr()).as("step 5").isZero();
    }

    @Test
    void mainFlow_step6_confirmationAndBanner() {
        openOrders();

        test($(Button.class).withText("Submit orders").single()).click();

        assertThat(lastNotification()).startsWith("Orders submitted. You can change them until ");
        assertThat(bannerText()).contains("Submitted", "Submitted at", "You can change them until");
        assertThat($(Button.class).withText("Submit orders").exists()).isFalse();
        assertThat($(Button.class).withText("Withdraw submission").exists()).isTrue();
    }

    @Test
    void mainFlow_reachedFromTheTurnReport() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/report");

        RouterLink link = $(RouterLink.class).withText("Orders for turn 1").single();
        assertThat(link.getHref()).isEqualTo("games/" + gameNumber + "/orders");
        UI.getCurrent().navigate(link.getHref());
        assertThat(getCurrentView()).isInstanceOf(OrderSheetView.class);
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_blockingErrorsPreventSubmitting() {
        ballot(gameLengthVote(), 99); // only possible around the UI; stands in for any blocking error
        openOrders();

        test($(Button.class).withText("Submit orders").single()).click();

        assertThat(sheet().getStatus()).isEqualTo(OrderSheetStatus.DRAFT);
        assertThat(lastNotification()).isEqualTo(Texts.t(OrderSheetView.HAS_ERRORS));
        assertThat($(ListItem.class).all().stream().map(ListItem::getText))
                .contains("Error: Your ballot on \"" + gameLengthVote().getQuestion() + "\" must be between 10 and 30.");
        assertThat($(Button.class).withText("Edit").exists()).as("link to the section").isTrue();
    }

    @Test
    void af1_errorsComeFromTheSectionChecks() {
        ballot(gameLengthVote(), 5);

        OrderResult result = service.submit(gameNumber, "Alpha");

        assertThat(result).isInstanceOfSatisfying(OrderResult.Blocked.class, blocked ->
                assertThat(blocked.errors()).extracting(OrderIssue::section).containsExactly(OrderSection.VOTES));
    }

    @Test
    void af2_reviseSubmittedOrders() throws InterruptedException {
        service.submit(gameNumber, "Alpha");
        Instant submitted = sheet().getSubmittedAt();
        Thread.sleep(5);
        openOrders();

        new NumberFieldTester<>(gameLengthField()).setValue(20);

        OrderSheet sheet = sheet();
        assertThat(sheet.getStatus()).as("stays submitted").isEqualTo(OrderSheetStatus.SUBMITTED);
        assertThat(sheet.getSubmittedAt()).isAfter(submitted);
        assertThat(lastNotification()).isEqualTo(Texts.t(OrderSheetView.UPDATED));
    }

    @Test
    void af3_withdrawSubmission() {
        service.submit(gameNumber, "Alpha");
        openOrders();

        test($(Button.class).withText("Withdraw submission").single()).click();

        assertThat(sheet().getStatus()).isEqualTo(OrderSheetStatus.DRAFT);
        assertThat(lastNotification()).isEqualTo(Texts.t(OrderSheetView.WITHDRAWN));
        assertThat($(Button.class).withText("Submit orders").exists()).isTrue();
    }

    @Test
    void af3_withdrawNeedsASubmission() {
        assertThat(service.withdraw(gameNumber, "Alpha")).isInstanceOf(OrderResult.Rejected.class);
    }

    @Test
    void af4_deadlinePassedMakesTheSheetReadOnly() {
        service.submit(gameNumber, "Alpha");
        changeTurn(t -> t.setDeadline(Instant.now().minusSeconds(60)));
        openOrders();

        assertThat(bannerText()).contains("Locked", Texts.t(OrderSheetView.LOCKED, 1), "Your submitted orders count.");
        assertThat($(Button.class).withText("Submit orders").exists()).isFalse();
        assertThat($(Button.class).withText("Withdraw submission").exists()).isFalse();
        assertThat(gameLengthField().isReadOnly()).isTrue();
        assertThat(service.submit(gameNumber, "Alpha")).isEqualTo(new OrderResult.Locked(1));
        assertThat(service.withdraw(gameNumber, "Alpha")).isEqualTo(new OrderResult.Locked(1));
        assertThat(service.saveBallot(gameNumber, "Alpha", gameLengthVote().getId(), 20)).isEqualTo(new OrderResult.Locked(1));
    }

    @Test
    void af4_deadlinePassesWhileTheSheetIsOpen() {
        openOrders();
        changeTurn(t -> t.setDeadline(Instant.now().minusSeconds(1)));

        test($(Button.class).withText("Submit orders").single()).click();

        assertThat(lastNotification()).isEqualTo(Texts.t(OrderSheetView.LOCKED, 1));
        assertThat(sheets.findByEmpireAndTurn(alpha(), turnOne())).isEmpty();
        assertThat(bannerText()).as("the sheet becomes read-only").contains("Locked");
    }

    @Test
    void af4_evaluationStartedLocksTheSheet() {
        changeTurn(t -> t.setStatus(TurnStatus.EVALUATING));

        assertThat(service.state(gameNumber, "Alpha")).hasValueSatisfying(s -> assertThat(s.editable()).isFalse());
        assertThat(service.submit(gameNumber, "Alpha")).isEqualTo(new OrderResult.Locked(1));
    }

    @Test
    @WithMockUser(username = "Medusa", roles = "USER")
    void af5_userWithoutAnEmpireGetsNotFound() {
        assertThat(notFound("games/" + gameNumber + "/orders")).isTrue();
        assertThat(service.submit(gameNumber, "Medusa")).isInstanceOf(OrderResult.NotFound.class);
    }

    @Test
    @WithMockUser(username = "Hydra", roles = "USER")
    void af5_gameMasterGetsNotFound() {
        assertThat(notFound("games/" + gameNumber + "/orders")).isTrue();
    }

    @Test
    void af5_resignedEmpireOrEndedGameGetsNotFound() {
        changeEmpire(e -> e.setStatus(EmpireStatus.RESIGNED));
        assertThat(notFound("games/" + gameNumber + "/orders")).isTrue();
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/report");
        assertThat($(RouterLink.class).withText("Orders for turn 1").exists()).as("no link from the report").isFalse();

        changeEmpire(e -> e.setStatus(EmpireStatus.ACTIVE));
        Game game = games.findByGameNumber(gameNumber).orElseThrow();
        game.setStatus(GameStatus.ENDED);
        games.save(game);
        assertThat(notFound("games/" + gameNumber + "/orders")).isTrue();
    }

    @Test
    void af5_unknownGameGetsNotFound() {
        assertThat(notFound("games/999/orders")).isTrue();
    }

    @Test
    void af6_databaseErrorKeepsThePreviousState() {
        service.submit(gameNumber, "Alpha");
        openOrders();
        doThrow(new DataAccessResourceFailureException("down")).when(sheets).save(any(OrderSheet.class));

        test($(Button.class).withText("Withdraw submission").single()).click();

        assertThat(lastNotification()).isEqualTo(Texts.t(OrderSheetView.SAVE_FAILED));
        reset(sheets);
        assertThat(sheet().getStatus()).isEqualTo(OrderSheetStatus.SUBMITTED);
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br02_warningsDoNotBlock() {
        assertThat(service.state(gameNumber, "Alpha").orElseThrow().issues())
                .isNotEmpty().noneMatch(OrderIssue::blocking);

        assertThat(service.submit(gameNumber, "Alpha")).isInstanceOf(OrderResult.Submitted.class);
    }

    @Test
    void br03_reviseAndWithdrawAnyNumberOfTimes() {
        for (int i = 0; i < 3; i++) {
            assertThat(service.submit(gameNumber, "Alpha")).isInstanceOf(OrderResult.Submitted.class);
            assertThat(service.saveBallot(gameNumber, "Alpha", gameLengthVote().getId(), 10 + i))
                    .isEqualTo(new OrderResult.Saved(true));
            assertThat(service.withdraw(gameNumber, "Alpha")).isInstanceOf(OrderResult.Withdrawn.class);
        }
        assertThat(sheet().getStatus()).isEqualTo(OrderSheetStatus.DRAFT);
    }

    @Test
    void br04_oneSheetPerEmpireAndTurn() {
        service.saveBallot(gameNumber, "Alpha", gameLengthVote().getId(), 15);
        service.submit(gameNumber, "Alpha");
        service.withdraw(gameNumber, "Alpha");
        service.submit(gameNumber, "Alpha");

        assertThat(sheets.findByTurn(turnOne())).hasSize(1);
    }

    @Test
    void br06_onlySubmittedSheetsCountAsOrdersReceived() {
        service.saveBallot(gameNumber, "Alpha", gameLengthVote().getId(), 15);
        assertThat(dashboard.gamesOf("Alpha").getFirst().ordersDue()).as("a draft is not received").isTrue();

        service.submit(gameNumber, "Alpha");
        assertThat(dashboard.gamesOf("Alpha").getFirst().ordersDue()).isFalse();
        assertThat(sheets.findByTurnAndStatus(turnOne(), OrderSheetStatus.SUBMITTED)).hasSize(1);
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openOrders() {
        navigate(StartView.class); // leave any view built before the test data
        UI.getCurrent().navigate("games/" + gameNumber + "/orders");
        assertThat(getCurrentView()).isInstanceOf(OrderSheetView.class);
    }

    private String bannerText() {
        return $(Div.class).withClassName("order-status").single().getElement().getTextRecursively();
    }

    private String summaryText() {
        return $(Div.class).withClassName("order-summary").single().getElement().getTextRecursively();
    }

    private String lastNotification() {
        return test($(Notification.class).last()).getText();
    }

    /** Opens the Votes tab through the summary's link (AF-1: links to the sections). */
    private IntegerField gameLengthField() {
        // the Votes section is the last one
        Button link = $(Button.class).withText("Edit").exists() ? $(Button.class).withText("Edit").last()
                : $(Button.class).withText("View").last();
        test(link).click();
        return $(IntegerField.class).single();
    }

    private boolean notFound(String path) {
        navigate(StartView.class);
        UI.getCurrent().navigate(path);
        return getCurrentView() instanceof HasErrorParameter<?>;
    }

    private Game game() {
        return games.findByGameNumber(gameNumber).orElseThrow();
    }

    private Empire alpha() {
        return empires.findByGameAndPlayerNumber(game(), 1).orElseThrow();
    }

    private GameTurn turnOne() {
        return turns.findByGameAndTurnNumber(game(), 1).orElseThrow();
    }

    private OrderSheet sheet() {
        return sheets.findByEmpireAndTurn(alpha(), turnOne()).orElseThrow();
    }

    private Vote gameLengthVote() {
        return votes.findByGameAndStatus(game(), VoteStatus.OPEN).stream()
                .filter(v -> v.getVoteType() == VoteType.GAME_LENGTH).findFirst().orElseThrow();
    }

    private void ballot(Vote vote, int value) {
        OrderSheet sheet = new OrderSheet();
        sheet.setEmpire(alpha());
        sheet.setTurn(turnOne());
        sheet.setStatus(OrderSheetStatus.DRAFT);
        VoteBallot ballot = new VoteBallot();
        ballot.setVote(vote);
        ballot.setBallotValue(value);
        sheet.addVoteBallot(ballot);
        sheets.save(sheet);
    }

    private void setNmr(int nmr) {
        changeEmpire(e -> e.setConsecutiveNmr(nmr));
    }

    private void changeEmpire(Consumer<Empire> change) {
        Empire empire = alpha();
        change.accept(empire);
        empires.save(empire);
    }

    private void changeTurn(Consumer<GameTurn> change) {
        GameTurn turn = turnOne();
        change.accept(turn);
        turns.save(turn);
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
