package com.nassoman.aoe.usecases.uc013_player_enter_production_orders;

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
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.OrderIssue;
import com.nassoman.aoe.orders.PlanetStock;
import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.orders.ProductionItem;
import com.nassoman.aoe.orders.ProductionPlan;
import com.nassoman.aoe.orders.ProductionPlanet;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSection;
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
import com.vaadin.flow.component.html.Span;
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
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;

/**
 * UC-013: Player Enters Production Orders
 * (spec/use-cases/use-case-013-player-enter-production-orders.md).
 * <p>
 * Every player wishes for a different home planet, so Alpha is player 1. Earth (1) and
 * Barnard's Arrow (9) are Alpha's planets.
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC013PlayerEnterProductionOrders extends SpringBrowserlessTest {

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
        for (String table : List.of("production_order", "vote_ballot", "order_sheet", "gnp_entry", "news_item", "vote", "fleet",
                "political_relation", "empire_turn_state", "planet_turn_state", "game_turn", "empire", "game",
                "home_planet_preference", "waiting_list_entry", "password_reset", "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_step1_ownedPlanetsWithTheirStock() {
        List<ProductionPlanet> planets = service.state(gameNumber, "Alpha").orElseThrow().production();

        assertThat(planets).extracting(ProductionPlanet::label).containsExactly("1 Earth", "9 Barnard's Arrow");
        assertThat(planets.getFirst().stock()).isEqualTo(new PlanetStock(240, 30, 30, 30, 6, 3, 6, 6));
    }

    @Test
    void mainFlow_step1_shownPerPlanet() {
        openProduction();

        assertThat($(Span.class).withClassName("production-planet-title").all()).extracting(Span::getText)
                .containsExactly("1 Earth", "9 Barnard's Arrow");
        assertThat(cardText(0)).contains("A 240 · FUEL 30 · ORE 30 · RARE 30 · FY 6 · TY 3 · PDU 6 · HD 6");
        assertThat(fields(0)).extracting(IntegerField::getLabel)
                .containsExactly("PDU", "FP", "OP", "RP", "FY", "TY", "FI", "TR");
    }

    @Test
    void mainFlow_steps2and3_whatIsLeft() {
        ProductionPlan plan = ProductionPlan.of(EARTH, Production.of(2, 0, 0, 0, 0, 0, 3, 1));

        assertThat(plan.overBudget()).isFalse();
        assertThat(plan.workforceLeft()).isEqualTo(240 - 2 * 15 - 3 * 10 - 20);
        assertThat(List.of(plan.fuelLeft(), plan.oreLeft(), plan.rareLeft())).containsExactly(30 - 3 - 2, 30 - 3 - 3, 30 - 9 - 1);
        assertThat(plan.fighterYardsLeft()).isEqualTo(3);
        assertThat(plan.transporterYardsLeft()).isEqualTo(2);
    }

    @Test
    void mainFlow_steps2and3_countersFollowTheInput() {
        openProduction();

        new NumberFieldTester<>(fields(0).get(6)).setValue(3); // FI

        assertThat(cardText(0)).contains("Left after production: A 210 · FUEL 27 · ORE 27 · RARE 21 · FI yards 3 · TR yards 3");
    }

    @Test
    void mainFlow_step4_warnsWhenPduStaysBelowHd() {
        jdbc.update("UPDATE planet_turn_state SET pdu = 4 WHERE planet_number = 1");

        assertThat(issues()).contains("1 Earth: PDU 4 stays below HD 6, so the planet may revolt.");

        service.saveProduction(gameNumber, "Alpha", 1, Production.of(2, 0, 0, 0, 0, 0, 0, 0));
        assertThat(issues()).noneMatch(issue -> issue.startsWith("1 Earth: PDU"));
    }

    @Test
    void mainFlow_steps6and7_oneRowPerPlanetWithOrders() {
        openProduction();

        new NumberFieldTester<>(fields(0).get(0)).setValue(2);  // Earth PDU
        new NumberFieldTester<>(fields(1).get(4)).setValue(1);  // Barnard's Arrow FY
        assertThat(rows()).containsExactly("1:2:0:0:0:0:0:0:0", "9:0:0:0:0:1:0:0:0");
        assertThat(summaryText()).contains("1 Earth2 PDU", "9 Barnard's Arrow1 FY");

        new NumberFieldTester<>(fields(0).get(0)).clear();
        assertThat(rows()).as("no row without orders").containsExactly("9:0:0:0:0:1:0:0:0");
    }

    @Test
    void mainFlow_step7_aSubmittedSheetStaysSubmitted() {
        service.submit(gameNumber, "Alpha");

        assertThat(service.saveProduction(gameNumber, "Alpha", 1, Production.of(1))).isEqualTo(new OrderResult.Saved(true));
        assertThat(sheet().getStatus()).isEqualTo(OrderSheetStatus.SUBMITTED);
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_overBudgetIsHighlightedAndCanBeSaved() {
        openProduction();

        new NumberFieldTester<>(fields(0).get(6)).setValue(20); // 20 FI, but only 6 fighter yards

        IntegerField fighters = fields(0).get(6);
        assertThat(fighters.isInvalid()).isTrue();
        assertThat(fighters.getErrorMessage()).isEqualTo("Only 6 built");
        assertThat(cardText(0)).contains("Over budget. Not built: 14 FI.");
        assertThat(rows()).as("saved anyway").containsExactly("1:0:0:0:0:0:0:20:0");
        assertThat(issues()).contains("1 Earth: over budget. Not built: 14 FI.");
        assertThat(service.submit(gameNumber, "Alpha")).as("only a warning").isInstanceOf(OrderResult.Submitted.class);
    }

    @Test
    void af2_onlyOwnedPlanetsTakeOrders() {
        assertThat(service.saveProduction(gameNumber, "Alpha", 2, Production.of(1)))
                .isEqualTo(new OrderResult.Rejected("You do not own planet 2."));
        assertThat(sheets.findByEmpireAndTurn(alpha(), turnOne())).isEmpty();
    }

    @Test
    void af2_ownershipIsThatOfThePreviousTurn() {
        // the snapshot of turn 0 decides; changes of owner happen only during evaluation
        jdbc.update("UPDATE planet_turn_state SET owner_empire_id = NULL WHERE planet_number = 9");

        assertThat(service.state(gameNumber, "Alpha").orElseThrow().production())
                .extracting(ProductionPlanet::number).containsExactly(1);
    }

    @Test
    void af4ofUc006_noChangesAfterTheDeadline() {
        changeTurn(t -> t.setDeadline(Instant.now().minusSeconds(1)));

        assertThat(service.saveProduction(gameNumber, "Alpha", 1, Production.of(1))).isEqualTo(new OrderResult.Locked(1));
        openProduction();
        assertThat(fields(0).getFirst().isReadOnly()).isTrue();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_workforceCostPerUnit() {
        assertThat(ProductionItem.values()).extracting(ProductionItem::workforce)
                .containsExactly(15, 5, 4, 10, 15, 20, 10, 20);
        ProductionPlan plan = ProductionPlan.of(EARTH, Production.of(1, 1, 1, 1, 1, 1, 0, 0));
        assertThat(plan.workforceLeft()).isEqualTo(240 - 15 - 5 - 4 - 10 - 15 - 20);
    }

    @Test
    void br02_shipsNeedGoods() {
        ProductionPlan fighters = ProductionPlan.of(new PlanetStock(500, 100, 100, 9, 10, 10, 0, 1), Production.of(0, 0, 0, 0, 0, 0, 5, 0));
        assertThat(fighters.built().get(ProductionItem.FI)).as("3 RARE each").isEqualTo(3);

        ProductionPlan transporters = ProductionPlan.of(new PlanetStock(500, 100, 7, 100, 10, 10, 0, 1), Production.of(0, 0, 0, 0, 0, 0, 0, 5));
        assertThat(transporters.built().get(ProductionItem.TR)).as("3 ORE each").isEqualTo(2);
    }

    @Test
    void br03_yardsBuiltThisTurnCount() {
        ProductionPlan plan = ProductionPlan.of(EARTH, Production.of(0, 0, 0, 0, 2, 1, 8, 4));

        assertThat(plan.overBudget()).isFalse();
        assertThat(plan.built().get(ProductionItem.FI)).isEqualTo(8);
        assertThat(plan.built().get(ProductionItem.TR)).isEqualTo(4);
        assertThat(ProductionPlan.of(EARTH, Production.of(0, 0, 0, 0, 0, 0, 8, 0)).built().get(ProductionItem.FI))
                .as("one FI per yard").isEqualTo(6);
    }

    @Test
    void br04_unusedWorkforceIsNotKept() {
        service.saveProduction(gameNumber, "Alpha", 1, Production.of(1));

        assertThat(service.state(gameNumber, "Alpha").orElseThrow().production().getFirst().stock().workforce())
                .as("the next turn starts from the snapshot, nothing is carried over").isEqualTo(240);
    }

    @Test
    void br05_cutInBuildOrder() {
        // 240 A: 10 PDU (150) and 10 FP (50) fit, then only 4 of 10 RP (40)
        ProductionPlan plan = ProductionPlan.of(EARTH, Production.of(10, 10, 0, 10, 0, 0, 0, 0));

        assertThat(plan.built()).isEqualTo(Production.of(10, 10, 0, 4, 0, 0, 0, 0));
        assertThat(plan.cut()).containsExactly(ProductionItem.RP);
        assertThat(plan.describeCut()).isEqualTo("6 RP");
        assertThat(plan.workforceLeft()).isZero();
    }

    @Test
    void br08_quantitiesAreNotNegative() {
        assertThat(service.saveProduction(gameNumber, "Alpha", 1, Production.of(-1)))
                .isEqualTo(new OrderResult.Rejected("Quantities must be 0 or more."));

        openProduction();
        IntegerField pdu = fields(0).getFirst();
        new NumberFieldTester<>(pdu).setValue(-2);
        assertThat(pdu.isInvalid()).isTrue();
        assertThat(rows()).isEmpty();
    }

    // --- Helpers ----------------------------------------------------------------------------

    static final PlanetStock EARTH = new PlanetStock(240, 30, 30, 30, 6, 3, 6, 6);

    private void openProduction() {
        openOrders();
        test($(Button.class).withText(service.state(gameNumber, "Alpha").orElseThrow().editable() ? "Edit" : "View").first())
                .click();
        assertThat($(Span.class).withClassName("production-planet-title").exists()).isTrue();
    }

    private List<IntegerField> fields(int card) {
        return $(Div.class).withClassName("production-planet").all().get(card).getChildren()
                .filter(c -> c.hasClassName("production-fields")).findFirst().orElseThrow()
                .getChildren().map(IntegerField.class::cast).toList();
    }

    private String cardText(int card) {
        return $(Div.class).withClassName("production-planet").all().get(card).getElement().getTextRecursively();
    }

    private List<String> issues() {
        return service.state(gameNumber, "Alpha").orElseThrow().issues().stream()
                .filter(i -> i.section() == OrderSection.PRODUCTION).map(OrderIssue::message).toList();
    }

    private List<String> rows() {
        return jdbc.queryForList("SELECT CONCAT_WS(':', planet_number, pdu, fuel_plants, ore_plants, rare_plants, "
                + "fighter_yards, transporter_yards, fighters, transporters) FROM production_order ORDER BY planet_number",
                String.class);
    }

    private void openOrders() {
        navigate(StartView.class); // leave any view built before the test data
        UI.getCurrent().navigate("games/" + gameNumber + "/orders");
        assertThat(getCurrentView()).isInstanceOf(OrderSheetView.class);
    }

    private String summaryText() {
        return $(Div.class).withClassName("order-summary").single().getElement().getTextRecursively();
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
