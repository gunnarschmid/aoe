package com.nassoman.aoe.usecases.uc026_gm_select_neutral_strategy;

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

import com.nassoman.aoe.report.TurnReport;
import com.vaadin.flow.component.dialog.Dialog;
import com.nassoman.aoe.games.NeutralSetting;
import com.nassoman.aoe.games.NeutralStrategyService;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.report.TurnReportView;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
/**
 * UC-026: Game Master Selects the Neutral Planet Strategy
 * (spec/use-cases/use-case-026-gm-select-neutral-strategy.md). The choice at the start of a
 * game is covered in UC011GmSetUpGame; this class covers the change in a running game.
 * <p>
 * Hydra runs the game, with the default CLASSIC; Alpha … Hotel are players 1 … 8.
 */
@SpringBootTest
@WithMockUser(username = "Hydra", roles = "USER")
class UC026GmSelectNeutralStrategy extends SpringBrowserlessTest {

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
    @Autowired NeutralStrategyService neutral;
    @Autowired NeutralStrategies strategies;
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

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_step1_theRegistryListsItsStrategiesWithDescriptionsAndRandom() {
        assertThat(strategies.options()).containsExactly("CLASSIC", "DEFENSIVE", "AGGRESSIVE", "CHAOTIC", "RANDOM");
        assertThat(strategies.description("RANDOM")).contains("draws");

        openGamePage();
        test($(Button.class).withText("Neutral strategy").single()).click();
        @SuppressWarnings("unchecked")
        RadioButtonGroup<String> choice = $(RadioButtonGroup.class).single();
        assertThat(choice.getValue()).as("the default").isEqualTo("CLASSIC");
        assertThat(choice.getListDataView().getItems()).hasSize(5);
        assertThat($(Dialog.class).single().getElement().getTextRecursively())
                .contains("Neutral planets behave as in the rulebook. The default.", "Random")
                .contains("The new behaviour applies from the next evaluation."); // AF-1
    }

    @Test
    void mainFlow_steps2to5_theGmPicksAStrategyAndEveryNeutralPlanetGetsIt() {
        openGamePage();
        test($(Button.class).withText("Neutral strategy").single()).click();
        @SuppressWarnings("unchecked")
        RadioButtonGroup<String> choice = $(RadioButtonGroup.class).single();
        choice.setValue("DEFENSIVE");
        test($(Button.class, $(Dialog.class).single()).withText("Save").single()).click();

        assertThat(sqlText("SELECT neutral_strategy FROM game WHERE id = ?", game().getId())).isEqualTo("DEFENSIVE");
        assertThat(strategiesOf(0)).containsOnly("DEFENSIVE").hasSizeGreaterThan(10); // BR-02
        assertThat(sql1("SELECT COUNT(*) FROM planet_turn_state WHERE turn_id = ? AND owner_empire_id IS NOT NULL "
                + "AND neutral_strategy IS NOT NULL", turn(0).getId())).as("owned planets have none").isZero();
        openGamePage();
        assertThat(text()).contains("Neutral planetsDefensive");
        assertThat($(Grid.class).withClassName("game-neutral-draws").exists()).as("only for Random").isFalse();
    }

    @Test
    void mainFlow_step5_forRandomTheGmSeesEachPlanetsDraw() {
        assertThat(neutral.change(gameNumber, "Hydra", "RANDOM")).isInstanceOf(NeutralStrategyService.Result.Done.class);

        List<String> drawn = strategiesOf(0);
        assertThat(drawn).isSubsetOf("CLASSIC", "DEFENSIVE", "AGGRESSIVE", "CHAOTIC"); // BR-03: concrete ones only
        assertThat(drawn.stream().distinct().count()).as("a draw per planet").isGreaterThan(1);
        NeutralSetting setting = neutral.setting(gameNumber, "Hydra", false).orElseThrow();
        assertThat(setting.label()).isEqualTo("Random");
        assertThat(setting.draws()).hasSize(drawn.size()).allSatisfy(d -> assertThat(d.planetName()).isNotBlank());

        openGamePage();
        @SuppressWarnings("unchecked")
        Grid<NeutralSetting.Draw> grid = $(Grid.class).withClassName("game-neutral-draws").single();
        assertThat(test(grid).size()).isEqualTo(drawn.size());
        assertThat(text()).contains("Players only see \"Random\".");
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_aChangeDuringTheGameAppliesFromTheNextEvaluation() {
        evaluate();
        assertThat(neutral.change(gameNumber, "Hydra", "AGGRESSIVE"))
                .isEqualTo(new NeutralStrategyService.Result.Done(
                        "Neutral planets: Aggressive. The new behaviour applies from the next evaluation."));
        assertThat(strategiesOf(1)).containsOnly("AGGRESSIVE");
        assertThat(strategiesOf(0)).as("history stays").containsOnly("CLASSIC");

        evaluate();
        assertThat(strategiesOf(2)).as("copied by the evaluation").containsOnly("AGGRESSIVE");
    }

    @Test
    void af1_switchingFromRandomBackGivesEveryPlanetTheStrategy() {
        neutral.change(gameNumber, "Hydra", "RANDOM");
        neutral.change(gameNumber, "Hydra", "CHAOTIC");
        assertThat(strategiesOf(0)).containsOnly("CHAOTIC");
        assertThat(neutral.setting(gameNumber, "Hydra", false).orElseThrow().draws()).isEmpty();
    }

    @Test
    void af2_noChangeWhileTheTurnIsBeingEvaluated() {
        sql("UPDATE game_turn SET status = 'EVALUATING' WHERE game_id = ? AND turn_number = 1", game().getId());

        assertThat(neutral.change(gameNumber, "Hydra", "DEFENSIVE")).isInstanceOf(NeutralStrategyService.Result.Rejected.class);
        assertThat(sqlText("SELECT neutral_strategy FROM game WHERE id = ?", game().getId())).isEqualTo("CLASSIC");
        openGamePage();
        Button button = $(Button.class).withText("Neutral strategy").single();
        assertThat(button.isEnabled()).isFalse();
        assertThat(button.getTooltip().getText()).isEqualTo("Available again when the evaluation has finished.");
    }

    @Test
    void postcondition_onFailureTheSettingIsKept() {
        assertThat(neutral.change(gameNumber, "Hydra", "PEACEFUL")).isInstanceOf(NeutralStrategyService.Result.Rejected.class);
        assertThat(strategiesOf(0)).containsOnly("CLASSIC");
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br04_aPlanetThatBecomesNeutralGetsTheGamesStrategy() {
        neutral.change(gameNumber, "Hydra", "DEFENSIVE");
        // Alpha's Barnard's Arrow (planet 9) has no PDU and no ships: it revolts (UC-021 step 6)
        sql("UPDATE planet_turn_state SET pdu = 0 WHERE turn_id = ? AND planet_number = 9", turn(0).getId());
        sql("DELETE FROM fleet WHERE turn_id = ? AND destination_planet = 9", turn(0).getId());

        evaluate();

        assertThat(sqlText("SELECT CONCAT(COALESCE(CAST(owner_empire_id AS VARCHAR), '-'), ':', neutral_strategy) "
                + "FROM planet_turn_state WHERE turn_id = ? AND planet_number = 9", turn(1).getId())).isEqualTo("-:DEFENSIVE");
        assertThat(strategiesOf(1)).containsOnly("DEFENSIVE");
    }

    @Test
    @WithMockUser(username = "Alpha", roles = "USER")
    void br05_playersSeeTheSettingButNotTheDraws() {
        neutral.change(gameNumber, "Hydra", "RANDOM");
        evaluate();

        assertThat(reports.report(gameNumber, "Alpha", 1).orElseThrow().neutralStrategy()).isEqualTo("Random");
        assertThat(neutral.setting(gameNumber, "Alpha", false)).isEmpty();
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/report/1");
        assertThat(getCurrentView()).isInstanceOf(TurnReportView.class);
        assertThat($(Paragraph.class).withClassName("turn-report-neutral").single().getText())
                .isEqualTo("Neutral planets: Random");
        assertThat(text()).doesNotContain("Defensive", "Aggressive", "Chaotic");
    }

    @Test
    void br06_onlyTheGamesOwnGmChangesIt() {
        assertThat(neutral.change(gameNumber, "Alpha", "DEFENSIVE")).isInstanceOf(NeutralStrategyService.Result.NotFound.class);
        assertThat(neutral.setting(gameNumber, "Root", true)).hasValueSatisfying(s -> assertThat(s.canChange()).isFalse());
        assertThat(strategiesOf(0)).containsOnly("CLASSIC");
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openGamePage() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/admin");
        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);
    }

    /** The strategies of the neutral planets in a turn's snapshot. */
    private List<String> strategiesOf(int turnNumber) {
        return jdbc.queryForList("SELECT neutral_strategy FROM planet_turn_state WHERE turn_id = ? AND owner_empire_id IS NULL",
                String.class, turn(turnNumber).getId());
    }

    private String text() {
        return getCurrentView().getElement().getTextRecursively();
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
