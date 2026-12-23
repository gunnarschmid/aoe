package com.nassoman.aoe.usecases.uc015_player_enter_cargo_orders;

import com.nassoman.aoe.evaluation.Economy;
import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.evaluation.TurnEvaluationService.Result;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.galaxy.CargoGood;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.CargoItem;
import com.nassoman.aoe.orders.CargoKind;
import com.nassoman.aoe.orders.CargoOrigin;
import com.nassoman.aoe.orders.CargoPlan;
import com.nassoman.aoe.orders.FlightDestination;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetState;
import com.nassoman.aoe.orders.OrderSheetView;
import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.orders.ProductionPlanet;
import com.nassoman.aoe.report.TurnReport;
import com.nassoman.aoe.report.TurnReportService;
import com.nassoman.aoe.repository.galaxy.PlanetDistanceRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-015: Player Enters Cargo Flights (spec/use-cases/use-case-015-player-enter-cargo-orders.md),
 * with loading and unloading in the evaluation (UC-021 steps 3 and 10).
 * <p>
 * Alpha is player 1 with Earth (1: 15 FI, 4 TR in orbit) and Barnard's Arrow (9: 10 FI, 9 TR).
 * Tests set the goods of the turn 0 snapshot with SQL. {@link #far} is a planet at least one
 * stage away from Earth, so cargo sent there is still in flight after one evaluation.
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC015PlayerEnterCargoOrders extends SpringBrowserlessTest {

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
    @Autowired PlanetDistanceRepository distances;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    int gameNumber;
    int far;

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
        far = distances.findByKeyFromPlanetOrderByKeyToPlanet(1).stream()
                .filter(d -> d.getToPlanet() != 1 && d.getToPlanet() != 9 && d.getDistance() > 0)
                .filter(d -> jdbc.queryForObject("SELECT COUNT(*) FROM planet_turn_state WHERE planet_number = ? "
                        + "AND owner_empire_id IS NULL", Integer.class, d.getToPlanet()) == 0)
                .findFirst().orElseThrow().getToPlanet();
        // Earth: plenty of goods, storage for 200 of each
        sql("UPDATE planet_turn_state SET fuel = 170, ore = 150, rare = 150, fuel_plants = 20, ore_plants = 20, "
                + "rare_plants = 20, fighter_yards = 2 WHERE planet_number = 1");
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("hall_of_fame_entry", "rule_variant", "combat_participant", "combat_report",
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
    void mainFlow_step1_ownPlanetsWithOwnFightersAndTransporters() {
        assertThat(cargo().origins()).extracting(o -> o.label() + ":" + o.fighters() + ":" + o.transporters())
                .containsExactly("1 Earth:15:4", "9 Barnard's Arrow:10:9");

        openCargo();
        assertThat($(Div.class).withClassName("cargo-origin").all()).extracting(d -> d.getElement().getTextRecursively())
                .containsExactly("1 Earth15 FI · 4 TR in orbit4 TR left", "9 Barnard's Arrow10 FI · 9 TR in orbit9 TR left");
    }

    @Test
    void mainFlow_steps2to4_previewBeforeSaving() {
        openCargo();

        test(kindBox()).selectItem("C5 · 40 FUEL per ship");
        assertThat(field().getHelperText()).as("4 TR, 170 FUEL = 4 ships").isEqualTo("Up to 4");
        new NumberFieldTester<>(field()).setValue(3);
        test(destinationBox()).selectItem(label(far) + " · " + stage(distance(1, far)));

        assertThat(previewText()).isEqualTo("Load 3 × C5 = 120 FUEL"
                + "Travel " + stage(distance(1, far)) + ", arrives with turn " + (1 + distance(1, far))
                + "Left at 1 Earth: 50 FUEL"
                + label(far) + " is not yours: the cargo and its ships go to whoever owns it on unloading.");
        assertThat(cargoRows()).as("nothing saved yet").isEmpty();
    }

    @Test
    void mainFlow_steps5and6_savedInTheNotation() {
        openCargo();
        test(kindBox()).selectItem("C2 · 4 FP per ship");
        new NumberFieldTester<>(field()).setValue(2);
        test(destinationBox()).selectItem("9 Barnard's Arrow · " + stage(distance(1, 9)));
        test($(Button.class).withText("Add cargo").single()).click();

        assertThat(cargoRows()).containsExactly("1:C2:2:9");
        CargoItem item = cargo().orders().getFirst();
        assertThat(item.notation()).isEqualTo("1/C2/2/9");
        assertThat(item.load()).isEqualTo("2 × C2 = 8 FP");
        assertThat($(Div.class).withClassName("cargo-order").single().getElement().getTextRecursively())
                .startsWith("1 Earth → 9 Barnard's Arrow1/C2/2/92 × C2 = 8 FP" + stage(distance(1, 9)));
        assertThat($(Div.class).withClassName("cargo-origin").first().getElement().getTextRecursively())
                .endsWith("2 TR left");
        assertThat(summaryText()).contains("1 Earth → 9 Barnard's Arrow2 × C2 = 8 FP · turn " + (1 + distance(1, 9)));
    }

    @Test
    void mainFlow_step4_warnings() {
        sql("UPDATE planet_turn_state SET fuel = 45, fuel_plants = 5 WHERE planet_number = 9"); // room for 5 more
        sql("UPDATE fleet SET fighters = 0 WHERE destination_planet = 9");

        service.addCargo(gameNumber, "Alpha", 1, "C1", 1, far);  // PDU 6 → 5 < HD 6
        service.addCargo(gameNumber, "Alpha", 1, "C5", 1, 9);    // 40 FUEL, room for 5; no FI at 9 any more

        assertThat(cargo().orders().get(0).warnings()).containsExactly(
                "PDU at 1 Earth drop to 5, below HD 6, so the planet may revolt.",
                label(far) + " is not yours: the cargo and its ships go to whoever owns it on unloading.");
        assertThat(cargo().orders().get(1).warnings()).containsExactly(
                "You have no FI in orbit at 9 Barnard's Arrow now; the cargo waits there until you have.",
                "9 Barnard's Arrow has room for only 5 more FUEL now; what does not fit on unloading is lost.");
        assertThat(state().issues()).extracting(i -> i.message()).contains(
                "1/C1/1/" + far + ": PDU at 1 Earth drop to 5, below HD 6, so the planet may revolt.");
        assertThat(state().blocked()).as("warnings only").isFalse();
    }

    @Test
    void mainFlow_removeAndKeepSubmitted() {
        service.submit(gameNumber, "Alpha");
        assertThat(service.addCargo(gameNumber, "Alpha", 1, "C5", 1, 9)).isEqualTo(new OrderResult.Saved(true));
        assertThat(jdbc.queryForObject("SELECT status FROM order_sheet", String.class))
                .isEqualTo(OrderSheetStatus.SUBMITTED.name());

        openCargo();
        test($(Button.class).withText("Remove").single()).click();
        assertThat(cargoRows()).isEmpty();
        assertThat(cargo().transportersLeft(1)).isEqualTo(4);
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_notEnoughGoodsOrTransporters_keptWithWarning() {
        sql("UPDATE planet_turn_state SET rare = 50 WHERE planet_number = 1");

        assertThat(service.addCargo(gameNumber, "Alpha", 1, "C7", 3, 9)).isInstanceOf(OrderResult.Saved.class);
        assertThat(service.addCargo(gameNumber, "Alpha", 1, "C5", 6, 9)).isInstanceOf(OrderResult.Saved.class);
        assertThat(service.addCargo(gameNumber, "Alpha", 1, "C6", 1, 9)).isInstanceOf(OrderResult.Saved.class);

        List<CargoItem> items = cargo().orders();
        assertThat(items).extracting(CargoItem::loaded).containsExactly(2, 2, 0);
        assertThat(items).extracting(CargoItem::load).containsExactly("2 of 3 × C7 = 40 RARE", "2 of 6 × C5 = 80 FUEL",
                "0 of 1 × C6 = 0 ORE");
        assertThat(items.get(0).warnings()).first().isEqualTo(
                "Only 2 of 3 ships can be loaded: only 50 RARE are left. Ships are never partly loaded.");
        assertThat(items.get(1).warnings()).first().isEqualTo(
                "Only 2 of 6 ships can be loaded: only 2 TR are left. Ships are never partly loaded.");
        assertThat(items.get(2).warnings()).first().isEqualTo("No ship can be loaded: no TR are left.");
        assertThat(cargoRows()).hasSize(3);
    }

    @Test
    void af1_previewShowsWhatWouldBeLoaded() {
        openCargo();
        test(kindBox()).selectItem("C5 · 40 FUEL per ship");
        new NumberFieldTester<>(field()).setValue(9);
        test(destinationBox()).selectItem("9 Barnard's Arrow · " + stage(distance(1, 9)));

        assertThat(previewText()).startsWith("Load 4 of 9 × C5 = 160 FUEL")
                .contains("Only 4 of 9 ships can be loaded: only 4 TR are left.");
    }

    @Test
    void af2_noOwnFightersNoOrigin() {
        sql("UPDATE fleet SET fighters = 0 WHERE destination_planet = 9");
        sql("UPDATE fleet SET transporters = 0 WHERE destination_planet = 1");

        assertThat(cargo().origins()).as("Earth has no TR, Barnard's Arrow no FI").isEmpty();
        assertThat(service.addCargo(gameNumber, "Alpha", 9, "C5", 1, 1)).isEqualTo(new OrderResult.Rejected(
                "You cannot load cargo at planet 9: you need own FI and TR in orbit there."));
        openCargo();
        assertThat($(Div.class).withClassName("cargo-form").exists()).as("no visible form").isFalse();
    }

    @Test
    void af2_foreignAndUnknownPlanetsAreNoOrigin() {
        assertThat(service.addCargo(gameNumber, "Alpha", 2, "C5", 1, 1)).isInstanceOf(OrderResult.Rejected.class);
        assertThat(service.addCargo(gameNumber, "Alpha", 1, "C5", 1, 1))
                .isEqualTo(new OrderResult.Rejected("Pick a destination other than the origin."));
        assertThat(service.addCargo(gameNumber, "Alpha", 1, "C5", 0, 9))
                .isEqualTo(new OrderResult.Rejected("Load at least one cargo ship."));
        assertThat(service.addCargo(gameNumber, "Alpha", 1, "X9", 1, 9)).isInstanceOf(OrderResult.Rejected.class);
        assertThat(service.addCargo(gameNumber, "Alpha", 1, "C5", 1, 41)).isInstanceOf(OrderResult.Rejected.class);
        assertThat(cargoRows()).isEmpty();
    }

    @Test
    void af4ofUc006_noChangesAfterTheDeadline() {
        service.addCargo(gameNumber, "Alpha", 1, "C5", 1, 9);
        sql("UPDATE game_turn SET deadline = ? WHERE id = ?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1),
                turn(1).getId());

        assertThat(service.addCargo(gameNumber, "Alpha", 1, "C5", 1, 9)).isEqualTo(new OrderResult.Locked(1));
        openCargo();
        assertThat($(Button.class).withText("Add cargo").exists()).isFalse();
        assertThat($(Button.class).withText("Remove").exists()).isFalse();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_loadsPerShip() {
        assertThat(cargo().kinds()).extracting(k -> k.code() + " " + k.perShip() + " " + k.unit()).containsExactly(
                "C0 8 A", "C1 1 PDU", "C2 4 FP", "C3 5 OP", "C4 2 RP", "C5 40 FUEL", "C6 50 ORE", "C7 20 RARE",
                "C8 1 FY", "C9 1 TY");
    }

    @Test
    void br02_oneTransporterPerShip_wholeShipsOnly_inTheEvaluation() {
        service.addCargo(gameNumber, "Alpha", 1, "C5", 6, far);
        service.addCargo(gameNumber, "Alpha", 9, "C0", 2, far);
        int workforce = value("workforce", 0, 9);
        service.submit(gameNumber, "Alpha");

        assertThat(passDeadline()).containsExactly(new Result.Evaluated(1, false));

        assertThat(shipments(1)).containsExactlyInAnyOrder("1:C5:4:" + far + ":" + distance(1, far),
                "9:C0:2:" + far + ":" + distance(9, far));
        assertThat(orbitTransporters(1, 1)).isZero();
        assertThat(orbitTransporters(1, 9)).isEqualTo(9 - 2);
        assertThat(value("fuel", 1, 1)).as("170 − 160, then output")
                .isEqualTo(Economy.stockAfterOutput(10, 20, productionRate(1)));
        assertThat(value("workforce", 1, 9)).isLessThanOrEqualTo(workforce - 16 + 1); // + growth of at most 1
    }

    @Test
    void br02_cargoComesBeforeFlights() {
        service.addFlight(gameNumber, "Alpha", 1, 9, 0, 2);
        service.addCargo(gameNumber, "Alpha", 1, "C5", 3, far);

        assertThat(state().flights().orbit(1).orElseThrow().transportersLeft()).isZero();
        assertThat(state().issues()).extracting(i -> i.message()).contains(
                "At 1 Earth cargo takes 3 TR first, so your flights from there get only 1 of the 2 TR ordered.");
    }

    @Test
    void br03_unloadingNeedsTheOwnersFighters_otherwiseWaits() {
        sql("UPDATE fleet SET fighters = 0 WHERE destination_planet = 9");
        shipment("C5", 2, 1, 9, 1);

        passDeadline();

        assertThat(shipments(1)).as("waits in D+0").containsExactly("1:C5:2:9:0");
        TurnReport report = reports.report(gameNumber, "Alpha", 1).orElseThrow();
        assertThat(report.cargo()).extracting(TurnReport.Cargo::stage).containsExactly("D+0");
    }

    @Test
    void br04_loadedGoodsAreNotAvailableForProduction() {
        service.saveProduction(gameNumber, "Alpha", 1, Production.of(0, 0, 0, 0, 0, 0, 1, 0));
        assertThat(earthProduction().plan().overBudget()).isFalse();

        service.addCargo(gameNumber, "Alpha", 1, "C8", 2, far);

        assertThat(earthProduction().stock().fighterYards()).isZero();
        assertThat(earthProduction().plan().overBudget()).as("UC-013 BR-06").isTrue();
        service.submit(gameNumber, "Alpha");
        passDeadline();
        assertThat(value("fighter_yards", 1, 1)).isZero();
        assertThat(orbitFighters(1, 1)).as("no FI built without yards").isEqualTo(15);
    }

    @Test
    void br05_cargoInFlightBelongsToNobody() {
        service.addCargo(gameNumber, "Alpha", 1, "C5", 4, far);
        service.addCargo(gameNumber, "Alpha", 9, "C0", 3, far);
        service.submit(gameNumber, "Alpha");

        passDeadline();

        assertThat(jdbc.queryForObject("SELECT transporters FROM gnp_entry g JOIN game_turn t ON t.id = g.turn_id "
                + "JOIN empire e ON e.id = g.empire_id WHERE t.turn_number = 1 AND e.player_number = 1", Integer.class))
                .as("13 TR, 7 of them cargo ships").isEqualTo(6);
    }

    @Test
    void br06_br07_unloadedForTheOwnerOfTheDestination() {
        sql("UPDATE planet_turn_state SET fuel = 0, fuel_plants = 20 WHERE planet_number IN (2, 9)");
        shipment("C5", 2, 1, 9, 1);   // to Alpha's Barnard's Arrow
        shipment("C5", 3, 1, 2, 1);   // to Bravo's Crab
        int crabTransporters = transporters(0, 2, 2);

        passDeadline();

        assertThat(shipments(1)).isEmpty();
        assertThat(value("fuel", 1, 9)).isEqualTo(Economy.stockAfterOutput(0, 20, productionRate(9)) + 80);
        assertThat(orbitTransporters(1, 9)).isEqualTo(9 + 2);
        assertThat(value("fuel", 1, 2)).as("Bravo gets the goods").isEqualTo(Economy.stockAfterOutput(0, 20, productionRate(2)) + 120);
        assertThat(transporters(1, 2, 2)).as("and the ships").isEqualTo(crabTransporters + 3);
    }

    @Test
    void br08_surplusOverStorageIsLost() {
        sql("UPDATE planet_turn_state SET fuel = 50, fuel_plants = 5 WHERE planet_number = 9");
        shipment("C5", 2, 1, 9, 1);

        passDeadline();

        assertThat(value("fuel", 1, 9)).as("storage 5 × 10").isEqualTo(50);
        assertThat(orbitTransporters(1, 9)).isEqualTo(11);
    }

    @Test
    void br09_cargoInTransitIsInEveryReport() {
        shipment("C6", 2, 1, far, 3);

        TurnReport bravo = reports.report(gameNumber, "Bravo", 0).orElseThrow();
        assertThat(bravo.cargo()).extracting(c -> c.type() + " " + c.ships() + " " + c.stage()).containsExactly("C6 2 D+2");
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openCargo() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/orders");
        assertThat(getCurrentView()).isInstanceOf(OrderSheetView.class);
        test($(Button.class).withText(state().editable() ? "Edit" : "View").all().get(2)).click(); // Production, Flights, Cargo
        assertThat($(Div.class).withClassName("cargo-section").exists()).isTrue();
    }

    private OrderSheetState state() {
        return service.state(gameNumber, "Alpha").orElseThrow();
    }

    private CargoPlan cargo() {
        return state().cargo();
    }

    private ProductionPlanet earthProduction() {
        return state().production().stream().filter(p -> p.number() == 1).findFirst().orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private ComboBox<CargoKind> kindBox() {
        return (ComboBox<CargoKind>) $(ComboBox.class).withCaption("Cargo").single();
    }

    @SuppressWarnings("unchecked")
    private ComboBox<FlightDestination> destinationBox() {
        return (ComboBox<FlightDestination>) $(ComboBox.class).withCaption("To").single();
    }

    private IntegerField field() {
        return $(IntegerField.class).withCaption("Ships").single();
    }

    private String previewText() {
        return $(Div.class).withClassName("cargo-preview").single().getElement().getTextRecursively();
    }

    private String summaryText() {
        return $(Div.class).withClassName("order-summary").single().getElement().getTextRecursively();
    }

    private List<String> cargoRows() {
        return jdbc.queryForList("SELECT CONCAT_WS(':', origin_planet, cargo_type, ship_count, destination_planet) "
                + "FROM cargo_order ORDER BY id", String.class);
    }

    private List<String> shipments(int turnNumber) {
        return jdbc.queryForList("SELECT CONCAT_WS(':', origin_planet, cargo_type, ship_count, destination_planet, "
                + "turns_remaining) FROM cargo_shipment WHERE turn_id = ?", String.class, turn(turnNumber).getId());
    }

    /** A shipment in the turn 0 snapshot, as if loaded earlier. */
    private void shipment(String type, int ships, int origin, int destination, int turnsRemaining) {
        sql("INSERT INTO cargo_shipment (game_id, turn_id, cargo_type, ship_count, origin_planet, destination_planet, "
                        + "turns_remaining) VALUES (?, ?, ?, ?, ?, ?, ?)", game().getId(), turn(0).getId(), type, ships, origin,
                destination, turnsRemaining);
    }

    private int value(String column, int turnNumber, int planet) {
        return jdbc.queryForObject("SELECT " + column + " FROM planet_turn_state WHERE turn_id = ? AND planet_number = ?",
                Integer.class, turn(turnNumber).getId(), planet);
    }

    private BigDecimal productionRate(int planet) {
        return jdbc.queryForObject("SELECT production_rate FROM planet_turn_state WHERE turn_id = ? AND planet_number = ?",
                BigDecimal.class, turn(0).getId(), planet);
    }

    private int orbitTransporters(int turnNumber, int planet) {
        return transporters(turnNumber, planet, 1);
    }

    private int transporters(int turnNumber, int planet, int player) {
        return orbitSum("transporters", turnNumber, planet, player);
    }

    private int orbitFighters(int turnNumber, int planet) {
        return orbitSum("fighters", turnNumber, planet, 1);
    }

    private int orbitSum(String column, int turnNumber, int planet, int player) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(f." + column + "), 0) FROM fleet f JOIN empire e ON e.id = f.owner_empire_id "
                + "WHERE f.turn_id = ? AND f.destination_planet = ? AND f.turns_remaining = 0 AND e.player_number = ?",
                Integer.class, turn(turnNumber).getId(), planet, player);
    }

    private List<Result> passDeadline() {
        sql("UPDATE game_turn SET deadline = ? WHERE id = ?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1),
                turn(1).getId());
        return evaluation.startDue();
    }

    private int distance(int from, int to) {
        return distances.findByKeyFromPlanetOrderByKeyToPlanet(from).stream().filter(d -> d.getToPlanet() == to)
                .findFirst().orElseThrow().getDistance();
    }

    private static String stage(int distance) {
        return distance == 0 ? "D" : "D+" + distance;
    }

    private String label(int planet) {
        return planet + " " + jdbc.queryForObject("SELECT name FROM planet_turn_state WHERE turn_id = ? AND planet_number = ?",
                String.class, turn(0).getId(), planet);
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
