package com.nassoman.aoe.usecases.uc019_player_vote;

import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.turns.TurnManagementService;
import com.nassoman.aoe.turns.TurnOverview;
import com.nassoman.aoe.turns.TurnChange;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.orders.VoteRequests;
import com.nassoman.aoe.orders.OrderSheetState;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.EndReason;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.vote.Vote;
import com.nassoman.aoe.model.vote.VoteStatus;
import com.nassoman.aoe.model.vote.VoteType;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.BallotItem;
import com.nassoman.aoe.orders.OrderIssue;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetView;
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
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberFieldTester;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;

/**
 * UC-019: Player Votes (spec/use-cases/use-case-019-player-vote.md): the Votes section of the
 * order sheet (Main Flow steps 1–4, AF-3), extension and abort requests (AF-1, AF-2) and their
 * votes at evaluation (BR-02 … BR-04), and the GM's tie-break (BR-05). Closing GAME_LENGTH and
 * RULE_QUESTION votes is covered in UC021SystemEvaluateTurn.
 * <p>
 * Every player wishes for a different home planet, so Alpha is player 1. The game has the
 * game-length vote and one rule question.
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC019PlayerVote extends SpringBrowserlessTest {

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
    @Autowired TurnEvaluationService evaluation;
    @Autowired TurnManagementService turnManagement;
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
        for (String table : List.of("hall_of_fame_entry", "rule_variant", "secret_message", "spy_report",
                "combat_participant", "combat_report", "political_points_order", "rename_order", "home_planet_order",
                "relation_order", "cargo_order", "flight_order", "production_order", "vote_ballot", "order_sheet",
                "gnp_entry", "news_item", "vote", "cargo_shipment", "fleet", "political_relation", "empire_turn_state",
                "planet_turn_state")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("UPDATE game SET winner_empire_id = NULL");
        for (String table : List.of("game_turn", "empire", "game", "home_planet_preference", "waiting_list_entry",
                "password_reset", "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    // --- Main flow (steps 1–4; closing the votes, steps 5–6, comes with the evaluation) ----------

    @Test
    void mainFlow_step1_openVotesWithTheirRange() {
        List<BallotItem> ballots = service.state(gameNumber, "Alpha").orElseThrow().ballots();

        assertThat(ballots).extracting(BallotItem::type).containsExactly(VoteType.GAME_LENGTH, VoteType.RULE_QUESTION);
        assertThat(ballots.getFirst()).satisfies(b -> {
            assertThat(b.min()).isEqualTo(10);
            assertThat(b.max()).isEqualTo(30);
            assertThat(b.value()).isNull();
        });
        assertThat(ballots.getLast().question()).isEqualTo(RULE_QUESTION);
        assertThat(ballots.getLast().yesNo()).isTrue();

        openOrders();
        IntegerField length = gameLengthField();
        assertThat(length.getMin()).isEqualTo(10);
        assertThat(length.getMax()).isEqualTo(30);
        assertThat(length.getHelperText()).isEqualTo("10 to 30 turns. The result stays secret.");
        assertThat($(RadioButtonGroup.class).single().getLabel()).isEqualTo(RULE_QUESTION);
    }

    @Test
    void mainFlow_steps2to4_gameLengthBallotIsStored() {
        openOrders();

        new NumberFieldTester<>(gameLengthField()).setValue(18);

        assertThat(ballotValues()).containsExactly(18);
        assertThat($(Notification.class).exists()).as("drafts are saved silently").isFalse();
        assertThat(paragraphTexts()).contains(Texts.t(OrderSheetView.AUTOSAVE));
        assertThat(summaryText()).contains("Game length18 turns");
        assertThat(sheet().getStatus()).as("a ballot alone is no submission").isEqualTo(OrderSheetStatus.DRAFT);
    }

    @Test
    void mainFlow_steps2to4_ruleQuestionYesOrNo() {
        openOrders();
        gameLengthField();

        @SuppressWarnings("unchecked")
        RadioButtonGroup<Integer> choice = $(RadioButtonGroup.class).single();
        test(choice).selectItem("Yes");
        assertThat(ballotValues()).containsExactly(1);
        assertThat(summaryText()).contains(RULE_QUESTION + "Yes");

        test(choice).selectItem("No");
        assertThat(ballotValues()).containsExactly(0);
    }

    @Test
    void mainFlow_step4_oneBallotPerVoteCanBeChangedAndRemoved() {
        long vote = gameLengthVote().getId();
        service.saveBallot(gameNumber, "Alpha", vote, 18);
        service.saveBallot(gameNumber, "Alpha", vote, 25);
        assertThat(ballotValues()).containsExactly(25);

        openOrders();
        new NumberFieldTester<>(gameLengthField()).clear();
        assertThat(ballotValues()).isEmpty();
    }

    @Test
    void mainFlow_step2_valuesOutsideTheRangeAreRejected() {
        assertThat(service.saveBallot(gameNumber, "Alpha", gameLengthVote().getId(), 31))
                .isEqualTo(new OrderResult.Rejected("Enter a value from 10 to 30."));

        openOrders();
        IntegerField length = gameLengthField();
        new NumberFieldTester<>(length).setValue(9);
        assertThat(length.isInvalid()).isTrue();
        assertThat(sheets.findByEmpireAndTurn(alpha(), turnOne())).as("nothing stored").isEmpty();
    }

    @Test
    void mainFlow_step1_closedVotesTakeNoBallots() {
        Vote vote = gameLengthVote();
        vote.setStatus(VoteStatus.CLOSED);
        votes.save(vote);

        assertThat(service.saveBallot(gameNumber, "Alpha", vote.getId(), 20)).isInstanceOf(OrderResult.Rejected.class);
        assertThat(service.state(gameNumber, "Alpha").orElseThrow().ballots()).extracting(BallotItem::type)
                .containsExactly(VoteType.RULE_QUESTION);
    }

    @Test
    void af3_noBallotIsOnlyAWarning() {
        assertThat(service.state(gameNumber, "Alpha").orElseThrow().issues())
                .extracting(OrderIssue::blocking).containsOnly(false);
    }

    // --- Helpers ----------------------------------------------------------------------------

    // --- AF-1, BR-02, BR-03: extensions -------------------------------------------------------

    @Test
    void af1_extensionNeedsTheGameLengthFirst() {
        VoteRequests.Request request = state("Alpha").requests().extension();
        assertThat(request.possible()).isFalse();
        assertThat(request.note()).isEqualTo("Extensions can be requested once the length of the game is decided, "
                + "after the first turn.");
        assertThat(service.requestExtension(gameNumber, "Alpha")).isInstanceOf(OrderResult.Rejected.class);
    }

    @Test
    void af1_requestIsAnnouncedAndVotedOnNextTurn() {
        evaluate(); // turn 1: the game length is decided
        openOrders();
        votesTab();
        test($(Button.class).withText("Request extension").single()).click();
        test($(ConfirmDialog.class).single()).confirm();

        assertThat(sql1("SELECT COUNT(*) FROM vote WHERE vote_type = 'EXTENSION' AND opened_in_turn = 2")).isEqualTo(1);
        assertThat(state("Alpha").ballots()).as("voted on next turn").extracting(BallotItem::type)
                .doesNotContain(VoteType.EXTENSION);
        assertThat($(Button.class).withText("Request extension").single().isEnabled()).isFalse();
        assertThat(state("Bravo").requests().extension().note())
                .isEqualTo("An extension has been requested this turn. Every empire votes on it with the next orders.");
        assertThat(service.requestExtension(gameNumber, "Bravo")).as("one at a time").isInstanceOf(OrderResult.Rejected.class);

        evaluate();

        assertThat(news(2)).contains("An extension of the game has been requested. Every empire votes on it with the "
                + "next orders: 0 to 10 more turns.");
        assertThat(state("Alpha").ballots()).filteredOn(b -> b.type() == VoteType.EXTENSION).singleElement()
                .satisfies(b -> {
                    assertThat(b.min()).isZero();
                    assertThat(b.max()).isEqualTo(10);
                    assertThat(b.question()).isEqualTo(Texts.t(VoteRequests.EXTENSION_QUESTION));
                });
    }

    @Test
    void br02_averageOfTheValuesAboveZeroIsAdded_onlyTheDecisionIsPublished() {
        long vote = extensionVote(12);
        ballot("Alpha", vote, 4);
        ballot("Bravo", vote, 3);
        ballot("Charlie", vote, 0);

        evaluate();

        assertThat(plannedTurns()).isEqualTo(12 + 3);
        assertThat(sql1("SELECT result FROM vote WHERE id = ?", vote)).isEqualTo(3);
        assertThat(news(3)).contains("The game has been extended.").noneMatch(n -> n.contains("15") || n.contains("3 "));
    }

    @Test
    void br02_aMajorityForZeroRejectsTheRequest() {
        long vote = extensionVote(12);
        ballot("Alpha", vote, 0);
        ballot("Bravo", vote, 0);
        ballot("Charlie", vote, 9);

        evaluate();

        assertThat(plannedTurns()).isEqualTo(12);
        assertThat(news(3)).contains("The request to extend the game has been rejected.");
    }

    @Test
    void br03_neverPastTurn30() {
        long vote = extensionVote(28);
        ballot("Alpha", vote, 10);

        evaluate();

        assertThat(plannedTurns()).isEqualTo(30);
        assertThat(sql1("SELECT result FROM vote WHERE id = ?", vote)).isEqualTo(2);
    }

    // --- AF-2, BR-04: ending the game ---------------------------------------------------------

    @Test
    void af2_proposingTheEndNeedsAnEmpireOut() {
        assertThat(state("Alpha").requests().abort().visible()).isFalse();
        assertThat(service.proposeAbort(gameNumber, "Alpha"))
                .isEqualTo(new OrderResult.Rejected("Ending the game can only be proposed once an empire is out."));

        resign(8);
        assertThat(state("Alpha").requests().abort().possible()).isTrue();
        assertThat(service.proposeAbort(gameNumber, "Alpha")).isInstanceOf(OrderResult.Saved.class);
        assertThat(service.proposeAbort(gameNumber, "Bravo")).isInstanceOf(OrderResult.Rejected.class);

        evaluate();

        assertThat(news(1)).anyMatch(n -> n.startsWith("Ending the game has been proposed."));
        assertThat(state("Alpha").ballots()).filteredOn(b -> b.type() == VoteType.ABORT).singleElement()
                .satisfies(b -> assertThat(b.yesNo()).isTrue());
    }

    @Test
    void br04_aMajorityOfTheRemainingEmpiresEndsTheGame() {
        long vote = abortVote();
        for (String player : List.of("Alpha", "Bravo", "Charlie", "Delta")) {
            ballot(player, vote, 1); // 4 of the 7 remaining empires
        }
        ballot("Echo", vote, 0);

        assertThat(evaluate()).containsExactly(new TurnEvaluationService.Result.Evaluated(2, true));

        Game game = game();
        assertThat(game.getStatus()).isEqualTo(GameStatus.ENDED);
        assertThat(game.getEndReason()).isEqualTo(EndReason.MAJORITY_ABORT);
        assertThat(game.getWinner()).as("the GNP leader").isNotNull();
        assertThat(news(2)).contains("The remaining empires voted to end the game, 4 of 7.")
                .anyMatch(n -> n.startsWith("The war for the galaxy is over! The remaining empires have voted to lay down their arms."));
    }

    @Test
    void br04_notVotingCountsAsNo() {
        long vote = abortVote();
        for (String player : List.of("Alpha", "Bravo", "Charlie")) {
            ballot(player, vote, 1); // 3 of 7: most ballots, but not most empires
        }

        assertThat(evaluate()).containsExactly(new TurnEvaluationService.Result.Evaluated(2, false));
        assertThat(game().getStatus()).isEqualTo(GameStatus.ACTIVE);
        assertThat(news(2)).contains("The proposal to end the game has been rejected: 3 of 7 remaining empires agreed.");
    }

    // --- BR-05: the GM breaks a tie -----------------------------------------------------------

    @Test
    void br05_aTieWaitsForTheGameMaster() {
        long question = ruleQuestion();
        ballot("Alpha", question, 1);
        ballot("Bravo", question, 0);

        evaluate();

        assertThat(sqlText("SELECT CONCAT(status, ':', COALESCE(CAST(result AS VARCHAR), '-')) FROM vote WHERE id = ?",
                question)).isEqualTo("CLOSED:-");
        assertThat(sql1("SELECT COUNT(*) FROM rule_variant")).as("the official rule applies").isZero();
        assertThat(news(1)).contains("Rule question \"" + RULE_QUESTION + "\": tied 1 to 1. The game master decides; "
                + "until then the official rule applies.");
        assertThat(turnManagement.overview(gameNumber, "Hydra", false).orElseThrow().ties())
                .containsExactly(new TurnOverview.Tie(question, RULE_QUESTION));

        assertThat(turnManagement.breakTie(gameNumber, "Alpha", question, true)).as("players cannot")
                .isInstanceOf(TurnChange.NotFound.class);
        assertThat(turnManagement.breakTie(gameNumber, "Hydra", question, true)).isInstanceOf(TurnChange.Saved.class);

        assertThat(sqlText("SELECT variant_value FROM rule_variant WHERE variant_key = ?", "RULE_QUESTION_" + question))
                .isEqualTo("YES");
        assertThat(sql1("SELECT result FROM vote WHERE id = ?", question)).isEqualTo(1);
        assertThat(news(1)).contains("Rule question \"" + RULE_QUESTION + "\": the game master broke the tie. "
                + "The rule is accepted.");
        assertThat(turnManagement.overview(gameNumber, "Hydra", false).orElseThrow().ties()).isEmpty();
        assertThat(turnManagement.breakTie(gameNumber, "Hydra", question, false)).isInstanceOf(TurnChange.Invalid.class);
    }

    // --- Helpers for the evaluation -----------------------------------------------------------

    private OrderSheetState state(String player) {
        return service.state(gameNumber, player).orElseThrow();
    }

    private void votesTab() {
        test($(Button.class).withText("Edit").last()).click();
    }

    /** A ballot counts only with submitted orders: a draft is NMR (UC-006 BR-06). */
    private void ballot(String player, long voteId, int value) {
        assertThat(service.saveBallot(gameNumber, player, voteId, value)).isInstanceOf(OrderResult.Saved.class);
        service.submit(gameNumber, player);
    }

    /** Turn 1 evaluated with the given game length, an extension requested and announced in turn 2: turn 3 is open. */
    private long extensionVote(int plannedTurns) {
        evaluate();
        jdbc.update("UPDATE game SET planned_turn_count = ? WHERE id = ?", plannedTurns, game().getId());
        service.requestExtension(gameNumber, "Alpha");
        evaluate();
        return jdbc.queryForObject("SELECT id FROM vote WHERE vote_type = 'EXTENSION'", Long.class);
    }

    /** Player 8 resigned, the end proposed in turn 1 and announced: turn 2 is open. */
    private long abortVote() {
        resign(8);
        service.proposeAbort(gameNumber, "Alpha");
        evaluate();
        return jdbc.queryForObject("SELECT id FROM vote WHERE vote_type = 'ABORT'", Long.class);
    }

    private long ruleQuestion() {
        return jdbc.queryForObject("SELECT id FROM vote WHERE vote_type = 'RULE_QUESTION'", Long.class);
    }

    private void resign(int player) {
        jdbc.update("UPDATE empire SET status = 'RESIGNED' WHERE game_id = ? AND player_number = ?", game().getId(), player);
    }

    private List<TurnEvaluationService.Result> evaluate() {
        jdbc.update("UPDATE game_turn SET deadline = ? WHERE game_id = ? AND status = 'OPEN'",
                LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1), game().getId());
        return evaluation.startDue();
    }

    private int plannedTurns() {
        return game().getPlannedTurnCount();
    }

    private List<String> news(int turnNumber) {
        return jdbc.queryForList("SELECT n.body FROM news_item n JOIN game_turn t ON t.id = n.turn_id "
                + "WHERE t.game_id = ? AND t.turn_number = ? ORDER BY n.id", String.class, game().getId(), turnNumber);
    }

    private int sql1(String query, Object... args) {
        return jdbc.queryForObject(query, Integer.class, args);
    }

    private String sqlText(String query, Object... args) {
        return jdbc.queryForObject(query, String.class, args);
    }

    // --- Helpers ------------------------------------------------------------------------------

    private List<String> paragraphTexts() {
        return $(Paragraph.class).all().stream()
                .map(Paragraph::getText).toList();
    }

    private List<Integer> ballotValues() {
        return jdbc.queryForList("SELECT ballot_value FROM vote_ballot ORDER BY id", Integer.class);
    }

    private void openOrders() {
        navigate(StartView.class); // leave any view built before the test data
        UI.getCurrent().navigate("games/" + gameNumber + "/orders");
        assertThat(getCurrentView()).isInstanceOf(OrderSheetView.class);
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
