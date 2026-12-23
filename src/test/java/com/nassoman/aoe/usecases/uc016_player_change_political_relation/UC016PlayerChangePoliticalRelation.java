package com.nassoman.aoe.usecases.uc016_player_change_political_relation;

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
import com.nassoman.aoe.orders.DiplomacyRow;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetView;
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
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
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
 * UC-016: Player Changes a Political Relation (PV)
 * (spec/use-cases/use-case-016-player-change-political-relation.md), with the relation orders
 * applied in the evaluation (UC-021 step 2).
 * <p>
 * Alpha is player 1 (Earth, 1; Barnard's Arrow, 9), Bravo player 2 (Crab, 2). Every relation
 * starts at 1.
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC016PlayerChangePoliticalRelation extends SpringBrowserlessTest {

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
        for (String table : List.of("hall_of_fame_entry", "rule_variant", "combat_participant", "combat_report",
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

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_step1_everyOtherEmpireWithDeclaredAndEffectivePv() {
        assertThat(rows()).extracting(r -> r.label() + ":" + r.declared() + ":" + r.effective())
                .containsExactly("2 Ruler 2:1:1", "3 Ruler 3:1:1", "4 Ruler 4:1:1", "5 Ruler 5:1:1", "6 Ruler 6:1:1",
                        "7 Ruler 7:1:1", "8 Ruler 8:1:1");

        openDiplomacy();
        assertThat($(Div.class).withClassName("diplomacy-row").all()).as("a header and 7 empires").hasSize(8);
        assertThat($(Div.class).withClassName("diplomacy-row").all().get(1).getElement().getTextRecursively())
                .startsWith("2 Ruler 21 neutral");
    }

    @Test
    void mainFlow_steps2to5_declareWarFromThePage() {
        openDiplomacy();

        test(declared(0)).selectItem("0 war");

        assertThat(orders()).containsExactly("2:0");
        assertThat($(Div.class).withClassName("diplomacy-changed").single().getElement().getTextRecursively())
                .endsWith("Takes effect at the evaluation, before any flight: PV 0 war with Ruler 2.");
        assertThat(summaryText()).contains("2 Ruler 2PV 1 → 0 war");
    }

    @Test
    void mainFlow_step3_raisingNeedsTheOtherSide() {
        service.saveRelation(gameNumber, "Alpha", 3, 2);

        assertThat(row(3).effect()).isEqualTo("Takes effect only if Ruler 3 also declares at least 2.");
        assertThat(orders()).containsExactly("3:2");
    }

    @Test
    void mainFlow_step5_oneOrderPerEmpire_backToTheDeclaredValueRemovesIt() {
        service.saveRelation(gameNumber, "Alpha", 2, 0);
        service.saveRelation(gameNumber, "Alpha", 2, 2);
        assertThat(orders()).containsExactly("2:2");

        assertThat(service.saveRelation(gameNumber, "Alpha", 2, 1)).isInstanceOf(OrderResult.Saved.class);
        assertThat(orders()).isEmpty();
        assertThat(row(2).ordered()).isNull();
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_onlyOneStepPerTurn() {
        sql("UPDATE political_relation SET declared_value = 0 WHERE from_empire_id = ? AND to_empire_id = ?",
                empireId(1), empireId(2));

        assertThat(service.saveRelation(gameNumber, "Alpha", 2, 2))
                .isEqualTo(new OrderResult.Rejected("PV can only change by 1 per turn."));
        assertThat(orders()).isEmpty();
        assertThat(row(2).allowed(2)).isFalse();
        assertThat(row(2).allowed(1)).isTrue();
        assertThat(service.saveRelation(gameNumber, "Alpha", 2, 3)).isInstanceOf(OrderResult.Rejected.class);
    }

    @Test
    void af2_neitherSelfNorNeutralIsOffered() {
        assertThat(rows()).extracting(DiplomacyRow::playerNumber).doesNotContain(1).hasSize(7);
        assertThat(service.saveRelation(gameNumber, "Alpha", 1, 0)).isInstanceOf(OrderResult.Rejected.class);
        assertThat(service.saveRelation(gameNumber, "Alpha", 0, 0)).isInstanceOf(OrderResult.Rejected.class);
    }

    @Test
    void af4ofUc006_readOnlyAfterTheDeadline() {
        passDeadlineWithoutEvaluating();

        assertThat(service.saveRelation(gameNumber, "Alpha", 2, 0)).isEqualTo(new OrderResult.Locked(1));
        openDiplomacy();
        assertThat(declared(0).isReadOnly()).isTrue();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br02_effectivePvIsTheLowerOfBoth() {
        sql("UPDATE political_relation SET declared_value = 0 WHERE from_empire_id = ? AND to_empire_id = ?",
                empireId(2), empireId(1));

        assertThat(row(2).declared()).isEqualTo(1);
        assertThat(row(2).effective()).isZero();
    }

    @Test
    void br03_br04_theEvaluationMovesOneStep_noOrderNoChange() {
        sql("UPDATE political_relation SET declared_value = 0 WHERE from_empire_id = ? AND to_empire_id = ?",
                empireId(1), empireId(2));
        service.saveRelation(gameNumber, "Alpha", 3, 0);
        service.submit(gameNumber, "Alpha");
        sql("UPDATE relation_order SET new_value = 2 WHERE target_empire_id = ?", empireId(3)); // past the service: 1 → 2
        sql("INSERT INTO relation_order (order_sheet_id, target_empire_id, new_value) SELECT id, ?, 2 FROM order_sheet",
                empireId(2)); // 0 → 2

        assertThat(evaluate()).containsExactly(new Result.Evaluated(1, false));

        assertThat(declaredAfter(1, 2)).as("one step only").isEqualTo(1);
        assertThat(declaredAfter(1, 3)).isEqualTo(2);
        assertThat(declaredAfter(1, 4)).as("BR-04").isEqualTo(1);
    }

    @Test
    void br05_warIsDeclaredBeforeTheFleetsFight() {
        alphaFleetAt(2, 30, 0);
        service.saveRelation(gameNumber, "Alpha", 2, 0);
        service.submit(gameNumber, "Alpha");

        evaluate();

        assertThat(declaredAfter(1, 2)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM combat_report r JOIN game_turn t ON t.id = r.turn_id "
                + "WHERE t.turn_number = 1 AND r.planet_number = 2 AND r.attack_strength IS NOT NULL", Integer.class))
                .as("Alpha attacks Crab in the same turn").isEqualTo(1);
    }

    @Test
    void br06_br07_allianceNeedsBothSides_givesPpAndAllyReports() {
        service.saveRelation(gameNumber, "Alpha", 2, 2);
        service.saveRelation(gameNumber, "Bravo", 1, 2);
        service.saveRelation(gameNumber, "Alpha", 3, 2); // Charlie does not answer
        service.submit(gameNumber, "Alpha");
        service.submit(gameNumber, "Bravo");

        evaluate();

        assertThat(pp(1, 1) - pp(1, 0)).as("+1 for Bravo only").isEqualTo(1);
        assertThat(pp(2, 1) - pp(2, 0)).isEqualTo(1);
        TurnReport report = reports.report(gameNumber, "Alpha", 1).orElseThrow();
        assertThat(report.allies()).extracting(TurnReport.Ally::playerNumber).containsExactly(2);
        assertThat(report.relations()).filteredOn(r -> r.playerNumber() == 3).singleElement()
                .satisfies(r -> assertThat(r.pv()).as("raising alone does not count").isEqualTo(1));
    }

    @Test
    void br06_warCostsPp() {
        service.saveRelation(gameNumber, "Alpha", 4, 0);
        service.submit(gameNumber, "Alpha");

        evaluate();

        assertThat(pp(1, 1) - pp(1, 0)).isEqualTo(-1);
        assertThat(pp(4, 1) - pp(4, 0)).as("lowering takes effect for both").isEqualTo(-1);
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openDiplomacy() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/orders");
        assertThat(getCurrentView()).isInstanceOf(OrderSheetView.class);
        boolean editable = service.state(gameNumber, "Alpha").orElseThrow().editable();
        test($(Button.class).withText(editable ? "Edit" : "View").all().get(3)).click(); // Production, Flights, Cargo, Diplomacy
        assertThat($(Div.class).withClassName("diplomacy-section").exists()).isTrue();
    }

    @SuppressWarnings("unchecked")
    private RadioButtonGroup<Integer> declared(int index) {
        return (RadioButtonGroup<Integer>) $(RadioButtonGroup.class).withClassName("diplomacy-declared").all().get(index);
    }

    private List<DiplomacyRow> rows() {
        return service.state(gameNumber, "Alpha").orElseThrow().diplomacy();
    }

    private DiplomacyRow row(int player) {
        return rows().stream().filter(r -> r.playerNumber() == player).findFirst().orElseThrow();
    }

    private List<String> orders() {
        return jdbc.queryForList("SELECT CONCAT(e.player_number, ':', o.new_value) FROM relation_order o "
                + "JOIN empire e ON e.id = o.target_empire_id ORDER BY e.player_number", String.class);
    }

    private String summaryText() {
        return $(Div.class).withClassName("order-summary").single().getElement().getTextRecursively();
    }

    private int declaredAfter(int from, int to) {
        return jdbc.queryForObject("SELECT declared_value FROM political_relation WHERE turn_id = ? AND from_empire_id = ? "
                + "AND to_empire_id = ?", Integer.class, turn(1).getId(), empireId(from), empireId(to));
    }

    private int pp(int player, int turnNumber) {
        return jdbc.queryForObject("SELECT political_points FROM empire_turn_state WHERE turn_id = ? AND empire_id = ?",
                Integer.class, turn(turnNumber).getId(), empireId(player));
    }

    /** Alpha's ships already in orbit over another planet. */
    private void alphaFleetAt(int planet, int fighters, int transporters) {
        sql("INSERT INTO fleet (game_id, turn_id, owner_empire_id, fighters, transporters, origin_planet, destination_planet, "
                + "turns_remaining) VALUES (?, ?, ?, ?, ?, 1, ?, 0)", game().getId(), turn(0).getId(), empireId(1),
                fighters, transporters, planet);
    }

    private long empireId(int player) {
        return jdbc.queryForObject("SELECT id FROM empire WHERE game_id = ? AND player_number = ?", Long.class,
                game().getId(), player);
    }

    private void passDeadlineWithoutEvaluating() {
        sql("UPDATE game_turn SET deadline = ? WHERE id = ?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1),
                turn(1).getId());
    }

    private List<Result> evaluate() {
        passDeadlineWithoutEvaluating();
        return evaluation.startDue();
    }

    private void sql(String statement, Object... args) {
        jdbc.update(statement, args);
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
