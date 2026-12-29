package com.nassoman.aoe.usecases.uc017_player_special_orders;

import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.evaluation.TurnEvaluationService.Result;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.PoliticalPointsAction;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.OrderIssue;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetState;
import com.nassoman.aoe.orders.OrderSheetView;
import com.nassoman.aoe.orders.PlanetRename;
import com.nassoman.aoe.orders.SpecialOrders;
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
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberFieldTester;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-017: Player Gives Special Orders (spec/use-cases/use-case-017-player-special-orders.md),
 * with their effect in the evaluation (UC-021 steps 2 and 8).
 * <p>
 * Alpha is player 1 with Earth (1, home planet) and Barnard's Arrow (9); Bravo owns Crab (2).
 * Alpha starts each test with 20 PP.
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC017PlayerSpecialOrders extends SpringBrowserlessTest {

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
        setPoliticalPoints(20);
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("hall_of_fame_entry", "rule_variant", "spy_report", "combat_participant",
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

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_step1_currentHomeNamesAndPp() {
        SpecialOrders special = special();
        assertThat(special.homePlanetLabel()).isEqualTo("1 Earth");
        assertThat(special.ruler()).isEqualTo("Ruler 1");
        assertThat(special.ownPlanets()).extracting(p -> p.number()).containsExactly(1, 9);
        assertThat(special.politicalPoints()).isEqualTo(20);

        openSpecial();
        assertThat($(Span.class).withClassName("special-counter").single().getText())
                .isEqualTo("20 PP available · 0 spent · 20 left");
        assertThat(field("Ruler").getValue()).isEqualTo("Ruler 1");
    }

    @Test
    void mainFlow_step2_newHomePlanet_currentOneRemovesTheOrder() {
        assertThat(service.saveHomePlanet(gameNumber, "Alpha", 9)).isInstanceOf(OrderResult.Saved.class);
        assertThat(special().orderedHome()).isEqualTo(9);
        assertThat(sql1("SELECT planet_number FROM home_planet_order")).isEqualTo(9);

        service.saveHomePlanet(gameNumber, "Alpha", 1);
        assertThat(special().orderedHome()).isNull();
        assertThat(sql1("SELECT COUNT(*) FROM home_planet_order")).isZero();
    }

    @Test
    void mainFlow_step3_renamesFromThePage() {
        openSpecial();

        test(field("Ruler")).setValue("Stormlord");
        test(field("Empire")).setValue("Iron Reach");

        assertThat(renames()).containsExactlyInAnyOrder("RULER::Stormlord", "EMPIRE::Iron Reach");
        assertThat(field("Ruler").getHelperText()).isEqualTo("Now Ruler 1");
        assertThat(summaryText()).contains("RulerRuler 1 → Stormlord");

        test(field("Ruler")).setValue("");
        assertThat(renames()).containsExactly("EMPIRE::Iron Reach");
    }

    @Test
    void mainFlow_steps4to7_spendingAndPpLeft() {
        service.addPoints(gameNumber, "Alpha", PoliticalPointsAction.SPY, 2, 0);
        service.addPoints(gameNumber, "Alpha", PoliticalPointsAction.RESEARCH_PR, 1, 3);

        assertThat(special().spent()).isEqualTo(10);
        assertThat(special().left()).isEqualTo(10);
        assertThat(spending()).containsExactly("SPY:2:7", "RESEARCH_PR:1:3");

        openSpecial();
        assertThat($(Span.class).withClassName("special-counter").single().getText())
                .isEqualTo("20 PP available · 10 spent · 10 left");
        assertThat($(Div.class).withClassName("special-item").all()).extracting(d -> d.getElement().getTextRecursively())
                .containsExactly("Spy on 2 Crab7 PPRemove", "PR research on 1 Earth3 PPRemove");
        test($(Button.class).withText("Remove").first()).click();
        assertThat(spending()).containsExactly("RESEARCH_PR:1:3");
    }

    @Test
    void mainFlow_step5_livePreview() {
        openSpecial();
        @SuppressWarnings("unchecked")
        Select<PoliticalPointsAction> action = $(Select.class).single();
        test(action).selectItem("FM% research");
        new NumberFieldTester<>($(IntegerField.class).withCaption("PP").single()).setValue(5);

        assertThat($(Span.class).withClassName("special-hint").all()).extracting(Span::getText)
                .contains("15 PP left after this.");
        assertThat($(Button.class).withText("Spend").single().isEnabled()).isTrue();
        test($(Button.class).withText("Spend").single()).click();
        assertThat(spending()).containsExactly("RESEARCH_FM::5");
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_notEnoughPp() {
        service.addPoints(gameNumber, "Alpha", PoliticalPointsAction.RESEARCH_TM, null, 10);

        assertThat(service.addPoints(gameNumber, "Alpha", PoliticalPointsAction.RESEARCH_FM, null, 11))
                .isEqualTo(new OrderResult.Rejected("Not enough PP: 10 of 20 left."));
        openSpecial();
        @SuppressWarnings("unchecked")
        Select<PoliticalPointsAction> action = $(Select.class).single();
        test(action).selectItem("FM% research");
        new NumberFieldTester<>($(IntegerField.class).withCaption("PP").single()).setValue(11);
        assertThat($(Button.class).withText("Spend").single().isEnabled()).as("blocked").isFalse();
        assertThat($(Span.class).withClassName("special-hint").all()).extracting(Span::getText)
                .contains("Not enough PP: only 10 left.");
    }

    @Test
    void af1_fewerPpThanSpentBlocksSubmitting() {
        service.addPoints(gameNumber, "Alpha", PoliticalPointsAction.RESEARCH_TM, null, 10);
        setPoliticalPoints(4);

        OrderSheetState state = state();
        assertThat(state.blocked()).isTrue();
        assertThat(state.issues()).extracting(OrderIssue::message).contains("You spend 10 PP but have only 4.");
        assertThat(service.submit(gameNumber, "Alpha")).isInstanceOf(OrderResult.Blocked.class);
    }

    @Test
    void af2_namesHaveAtMost30Characters() {
        assertThat(service.saveName(gameNumber, "Alpha", RenameTarget.RULER, null, "Thirty-one characters, too long"))
                .isEqualTo(new OrderResult.Rejected("Names have at most 30 characters."));
        assertThat(service.saveName(gameNumber, "Alpha", RenameTarget.RULER, null, "Thirty characters, just right!"))
                .isInstanceOf(OrderResult.Saved.class);
        assertThat(renames()).containsExactly("RULER::Thirty characters, just right!");
    }

    @Test
    void af3_preemptiveRenameOfAPlanetNotOwned() {
        assertThat(service.saveName(gameNumber, "Alpha", RenameTarget.PLANET, 2, "Alphaville"))
                .isInstanceOf(OrderResult.Saved.class);

        assertThat(special().renames()).containsExactly(new PlanetRename(2, "Crab", "Alphaville", false));
        openSpecial();
        assertThat($(Div.class).withClassName("special-item").single().getElement().getTextRecursively())
                .contains("2 Crab → Alphaville", "Applies only if you conquer the planet this turn.");
    }

    @Test
    void af4ofUc006_readOnlyAfterTheDeadline() {
        passDeadline();

        assertThat(service.saveHomePlanet(gameNumber, "Alpha", 9)).isEqualTo(new OrderResult.Locked(1));
        openSpecial();
        assertThat(field("Ruler").isReadOnly()).isTrue();
        assertThat($(Button.class).withText("Spend").exists()).isFalse();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_br08_homePlanetAndNamesChangeAtTheStartOfTheEvaluation() {
        service.saveHomePlanet(gameNumber, "Alpha", 9);
        service.saveName(gameNumber, "Alpha", RenameTarget.RULER, null, "Stormlord");
        service.saveName(gameNumber, "Alpha", RenameTarget.EMPIRE, null, "Iron Reach");
        service.saveName(gameNumber, "Alpha", RenameTarget.PLANET, 1, "New Terra");
        service.saveName(gameNumber, "Alpha", RenameTarget.PLANET, 3, "Not Mine");
        service.submit(gameNumber, "Alpha");
        assertThat(service.saveHomePlanet(gameNumber, "Alpha", 2)).as("only own planets")
                .isInstanceOf(OrderResult.Rejected.class);

        assertThat(evaluate()).containsExactly(new Result.Evaluated(1, false));

        assertThat(sqlText("SELECT CONCAT(home_planet_number, '/', ruler_name, '/', empire_name) FROM empire_turn_state "
                + "WHERE turn_id = ? AND empire_id = ?", turn(1).getId(), empireId(1))).isEqualTo("9/Stormlord/Iron Reach");
        assertThat(planetName(1, 1)).isEqualTo("New Terra");
        assertThat(planetName(1, 3)).as("not conquered").isEqualTo(planetName(0, 3));
    }

    @Test
    void br01_losingTheHomePlanetPicksAnotherOne() {
        sql("UPDATE planet_turn_state SET owner_empire_id = ? WHERE planet_number = 1", empireId(2));

        evaluate();

        assertThat(sql1("SELECT home_planet_number FROM empire_turn_state WHERE turn_id = ? AND empire_id = ?",
                turn(1).getId(), empireId(1))).isEqualTo(9);
    }

    @Test
    void br03_preemptiveRenameAppliesWithTheConquest() {
        sql("UPDATE political_relation SET declared_value = 0 WHERE (from_empire_id = ? AND to_empire_id = ?) "
                + "OR (from_empire_id = ? AND to_empire_id = ?)", empireId(1), empireId(2), empireId(2), empireId(1));
        sql("INSERT INTO fleet (game_id, turn_id, owner_empire_id, fighters, transporters, origin_planet, destination_planet, "
                + "turns_remaining) VALUES (?, ?, ?, 300, 60, 1, 2, 0)", game().getId(), turn(0).getId(), empireId(1));
        service.saveName(gameNumber, "Alpha", RenameTarget.PLANET, 2, "Alphaville");
        service.submit(gameNumber, "Alpha");

        evaluate();

        assertThat(planetName(1, 2)).isEqualTo("Alphaville");
        assertThat(sql1("SELECT COUNT(*) FROM news_item WHERE body = 'Alphaville falls to Ruler 1.'"))
                .as("the Galactic Media already uses the new name").isEqualTo(1);
    }

    @Test
    void br04_spyingCosts7AndShowsThePreviousTurn() {
        service.addPoints(gameNumber, "Alpha", PoliticalPointsAction.SPY, 2, 0);
        service.submit(gameNumber, "Alpha");

        evaluate();

        assertThat(pp(1)).isEqualTo(20 - 7);
        assertThat(sql1("SELECT COUNT(*) FROM spy_report s JOIN planet_turn_state p ON p.id = s.snapshot_planet_turn_state_id "
                + "WHERE s.turn_id = ? AND s.planet_number = 2 AND p.turn_id = ?", turn(1).getId(), turn(0).getId()))
                .isEqualTo(1);
        TurnReport report = reports.report(gameNumber, "Alpha", 1).orElseThrow();
        assertThat(report.spyReports()).extracting(TurnReport.Planet::number).containsExactly(2);
    }

    @Test
    void br05_br06_researchRaisesPrAndMorale_capped() {
        sql("UPDATE empire_turn_state SET fighter_morale = 145 WHERE empire_id = ?", empireId(1));
        BigDecimal pr = sqlDecimal("SELECT production_rate FROM planet_turn_state WHERE turn_id = ? AND planet_number = 9",
                turn(0).getId());
        service.addPoints(gameNumber, "Alpha", PoliticalPointsAction.RESEARCH_PR, 9, 8);
        service.addPoints(gameNumber, "Alpha", PoliticalPointsAction.RESEARCH_FM, null, 12);
        service.submit(gameNumber, "Alpha");

        evaluate();

        assertThat(pp(1)).isZero();
        BigDecimal after = sqlDecimal("SELECT production_rate FROM planet_turn_state WHERE turn_id = ? AND planet_number = 9",
                turn(1).getId());
        BigDecimal gained = after.subtract(pr);
        assertThat(gained.remainder(new BigDecimal("0.016"))).as("whole steps of 0.016").isEqualByComparingTo("0");
        assertThat(gained).isBetween(BigDecimal.ZERO, new BigDecimal("0.128"));
        assertThat(sql1("SELECT fighter_morale FROM empire_turn_state WHERE turn_id = ? AND empire_id = ?",
                turn(1).getId(), empireId(1))).isBetween(145, 150);
    }

    @Test
    void br07_spendingNeverMakesPpNegative() {
        setPoliticalPoints(7);
        sql("UPDATE political_relation SET declared_value = 0 WHERE from_empire_id = ? AND to_empire_id = ?",
                empireId(1), empireId(3)); // −1 PP before the spending
        service.addPoints(gameNumber, "Alpha", PoliticalPointsAction.SPY, 2, 0);
        service.submit(gameNumber, "Alpha");

        evaluate();

        assertThat(pp(1)).as("6 PP are too few for spying").isEqualTo(6);
        assertThat(sql1("SELECT COUNT(*) FROM spy_report")).isZero();
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openSpecial() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/orders");
        assertThat(getCurrentView()).isInstanceOf(OrderSheetView.class);
        test($(Button.class).withText(state().editable() ? "Edit" : "View").all().get(4)).click(); // after Diplomacy
        assertThat($(Div.class).withClassName("special-section").exists()).isTrue();
    }

    private OrderSheetState state() {
        return service.state(gameNumber, "Alpha").orElseThrow();
    }

    private SpecialOrders special() {
        return state().special();
    }

    private TextField field(String label) {
        return $(TextField.class).withCaption(label).single();
    }

    private String summaryText() {
        return $(Div.class).withClassName("order-summary").single().getElement().getTextRecursively();
    }

    private List<String> renames() {
        return jdbc.queryForList("SELECT CONCAT(target, ':', COALESCE(CAST(planet_number AS VARCHAR), ''), ':', new_name) "
                + "FROM rename_order ORDER BY id", String.class);
    }

    private List<String> spending() {
        return jdbc.queryForList("SELECT CONCAT(action, ':', COALESCE(CAST(planet_number AS VARCHAR), ''), ':', points) "
                + "FROM political_points_order ORDER BY id", String.class);
    }

    private void setPoliticalPoints(int points) {
        sql("UPDATE empire_turn_state SET political_points = ? WHERE empire_id = ?", points, empireId(1));
    }

    private int pp(int turnNumber) {
        return sql1("SELECT political_points FROM empire_turn_state WHERE turn_id = ? AND empire_id = ?",
                turn(turnNumber).getId(), empireId(1));
    }

    private String planetName(int turnNumber, int planet) {
        return sqlText("SELECT name FROM planet_turn_state WHERE turn_id = ? AND planet_number = ?",
                turn(turnNumber).getId(), planet);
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

    private BigDecimal sqlDecimal(String query, Object... args) {
        return jdbc.queryForObject(query, BigDecimal.class, args);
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
