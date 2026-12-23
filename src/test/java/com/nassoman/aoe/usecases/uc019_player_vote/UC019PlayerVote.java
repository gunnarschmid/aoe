package com.nassoman.aoe.usecases.uc019_player_vote;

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
 * UC-019: Player Votes (spec/use-cases/use-case-019-player-vote.md), the part built with the
 * order sheet (UC-006): the Votes section, Main Flow steps 1–4 and AF-3.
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
        assertThat(paragraphTexts()).contains(OrderSheetView.AUTOSAVE);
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
