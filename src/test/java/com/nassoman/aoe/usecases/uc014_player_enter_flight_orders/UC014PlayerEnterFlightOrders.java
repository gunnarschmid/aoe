package com.nassoman.aoe.usecases.uc014_player_enter_flight_orders;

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
import com.nassoman.aoe.orders.FlightDestination;
import com.nassoman.aoe.orders.FlightOrbit;
import com.nassoman.aoe.orders.Flights;
import com.nassoman.aoe.model.galaxy.PlanetDistance;
import com.nassoman.aoe.repository.galaxy.PlanetDistanceRepository;
import com.vaadin.flow.component.combobox.ComboBox;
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
 * UC-014: Player Enters Flight Orders
 * (spec/use-cases/use-case-014-player-enter-flight-orders.md).
 * <p>
 * Every player wishes for a different home planet, so Alpha is player 1. Alpha has ships in
 * orbit at Earth (1: 15 FI, 4 TR) and Barnard's Arrow (9: 10 FI, 9 TR).
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC014PlayerEnterFlightOrders extends SpringBrowserlessTest {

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
    @Autowired PlanetDistanceRepository distances;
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
        for (String table : List.of("flight_order", "production_order", "vote_ballot", "order_sheet", "gnp_entry", "news_item", "vote", "fleet",
                "political_relation", "empire_turn_state", "planet_turn_state", "game_turn", "empire", "game",
                "home_planet_preference", "waiting_list_entry", "password_reset", "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_step1_everyOrbitWithShipsIncludingForeignOnes() {
        strayFleet(20, 3, 0);

        assertThat(flights().orbits()).extracting(o -> o.label() + ":" + o.fighters() + ":" + o.transporters())
                .containsExactly("1 Earth:15:4", "9 Barnard's Arrow:10:9", "20 " + planetName(20) + ":3:0");
    }

    @Test
    void mainFlow_step1_shownWithAvailableShips() {
        openFlights();

        assertThat($(Div.class).withClassName("flight-orbit").all()).extracting(d -> d.getElement().getTextRecursively())
                .containsExactly("1 Earth15 FI · 4 TR in orbit15 FI · 4 TR left",
                        "9 Barnard's Arrow10 FI · 9 TR in orbit10 FI · 9 TR left");
    }

    @Test
    void mainFlow_steps2and3_travelTimeAndArrival() {
        openFlights();
        int distance = distance(1, 2);

        test(destinationBox()).selectItem("2 Crab · " + stage(distance));

        assertThat($(Span.class).withClassName("flight-travel").single().getText()).isEqualTo("Travel " + stage(distance)
                + ", " + (distance + 1) + (distance == 0 ? " turn" : " turns") + ". Arrives with turn " + (1 + distance) + ".");
    }

    @Test
    void mainFlow_steps2to7_addFromTheForm() {
        openFlights();

        test(destinationBox()).selectItem("2 Crab · " + stage(distance(1, 2)));
        new NumberFieldTester<>(field("FI")).setValue(5);
        new NumberFieldTester<>(field("TR")).setValue(1);
        test($(Button.class).withText("Add flight").single()).click();

        assertThat(rows()).containsExactly("1:2:5:1");
        assertThat($(Div.class).withClassName("flight-order").single().getElement().getTextRecursively())
                .startsWith("1 Earth → 2 Crab5 FI · 1 TR" + stage(distance(1, 2)) + " · turn " + (1 + distance(1, 2)));
        assertThat(orbitText(0)).as("step 4").endsWith("10 FI · 3 TR left");
        assertThat(field("FI").getHelperText()).isEqualTo("10 left");
        assertThat(summaryText()).contains("1 Earth → 2 Crab5 FI · 1 TR · turn " + (1 + distance(1, 2)));
    }

    @Test
    void mainFlow_step4_availableShipsGoDown() {
        service.addFlight(gameNumber, "Alpha", 1, 2, 5, 0);
        service.addFlight(gameNumber, "Alpha", 1, 3, 4, 4);

        FlightOrbit earth = flights().orbit(1).orElseThrow();
        assertThat(List.of(earth.fightersLeft(), earth.transportersLeft())).containsExactly(6, 0);
    }

    @Test
    void mainFlow_step7_oneRowPerOrderAndRemoval() {
        service.addFlight(gameNumber, "Alpha", 1, 2, 5, 0);
        service.addFlight(gameNumber, "Alpha", 9, 2, 0, 9);
        assertThat(rows()).containsExactlyInAnyOrder("1:2:5:0", "9:2:0:9");

        openFlights();
        test($(Button.class).withText("Remove").first()).click();

        assertThat(rows()).containsExactly("9:2:0:9");
        assertThat(flights().orbit(1).orElseThrow().fightersLeft()).as("free again").isEqualTo(15);
    }

    @Test
    void mainFlow_step7_aSubmittedSheetStaysSubmitted() {
        service.submit(gameNumber, "Alpha");

        assertThat(service.addFlight(gameNumber, "Alpha", 1, 2, 1, 0)).isEqualTo(new OrderResult.Saved(true));
        assertThat(sheet().getStatus()).isEqualTo(OrderSheetStatus.SUBMITTED);
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_inputIsCappedAtWhatIsLeft() {
        openFlights();

        new NumberFieldTester<>(field("FI")).setValue(99);

        assertThat(field("FI").getValue()).isEqualTo(15);
        assertThat(field("FI").isInvalid()).isTrue();
        assertThat(field("FI").getErrorMessage()).isEqualTo("Only 15 left");
    }

    @Test
    void af1_serviceRejectsMoreThanIsLeft() {
        service.addFlight(gameNumber, "Alpha", 1, 2, 10, 0);

        assertThat(service.addFlight(gameNumber, "Alpha", 1, 3, 6, 0))
                .isEqualTo(new OrderResult.Rejected("Only 5 FI and 4 TR are left in orbit at 1 Earth."));
        assertThat(rows()).containsExactly("1:2:10:0");
    }

    @Test
    void af2_destinationMustDifferFromOrigin() {
        assertThat(flights().orbit(1).orElseThrow().destinations()).extracting(FlightDestination::planet)
                .doesNotContain(1);
        assertThat(service.addFlight(gameNumber, "Alpha", 1, 1, 1, 0))
                .isEqualTo(new OrderResult.Rejected("Pick a destination other than the origin."));
        assertThat(sheets.findByEmpireAndTurn(alpha(), turnOne())).isEmpty();
    }

    @Test
    void af4ofUc006_noChangesAfterTheDeadline() {
        service.addFlight(gameNumber, "Alpha", 1, 2, 1, 0);
        changeTurn(t -> t.setDeadline(Instant.now().minusSeconds(1)));

        assertThat(service.addFlight(gameNumber, "Alpha", 1, 2, 1, 0)).isEqualTo(new OrderResult.Locked(1));
        openFlights();
        assertThat($(Button.class).withText("Add flight").exists()).isFalse();
        assertThat($(Button.class).withText("Remove").exists()).isFalse();
        assertThat($(Div.class).withClassName("flight-order").all()).hasSize(1);
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_onlyShipsInOrbit() {
        jdbc.update("UPDATE fleet SET turns_remaining = 2 WHERE destination_planet = 9");

        assertThat(flights().orbits()).extracting(FlightOrbit::planet).containsExactly(1);
        assertThat(service.addFlight(gameNumber, "Alpha", 9, 2, 1, 0))
                .isEqualTo(new OrderResult.Rejected("You have no ships in orbit at planet 9."));
    }

    @Test
    void br01_atLeastOneShip() {
        assertThat(service.addFlight(gameNumber, "Alpha", 1, 2, 0, 0))
                .isEqualTo(new OrderResult.Rejected("Send at least one fighter or transporter."));
        assertThat(service.addFlight(gameNumber, "Alpha", 1, 2, -1, 3))
                .isInstanceOf(OrderResult.Rejected.class);
    }

    @Test
    void br02_everyOtherPlanetIsADestination() {
        assertThat(flights().orbits()).allSatisfy(orbit -> assertThat(orbit.destinations()).hasSize(39));
        assertThat(service.addFlight(gameNumber, "Alpha", 1, 41, 1, 0)).isInstanceOf(OrderResult.Rejected.class);
    }

    @Test
    void br03_travelTimeFromTheDistanceTable() {
        FlightOrbit earth = flights().orbit(1).orElseThrow();

        assertThat(earth.destinations()).allSatisfy(d -> {
            assertThat(d.distance()).isEqualTo(distance(1, d.planet())).isBetween(0, 3);
            assertThat(d.arrivalTurn(1)).isEqualTo(1 + d.distance());
        });
        assertThat(new FlightDestination(2, "Crab", 0).stage()).isEqualTo("D");
        assertThat(new FlightDestination(2, "Crab", 3).stage()).isEqualTo("D+3");
    }

    @Test
    void br06_eachShipMayGetItsOwnOrder() {
        for (int destination = 2; destination <= 5; destination++) {
            assertThat(service.addFlight(gameNumber, "Alpha", 9, destination, 1, 1)).isInstanceOf(OrderResult.Saved.class);
        }
        assertThat(service.addFlight(gameNumber, "Alpha", 9, 2, 1, 1)).as("same route again").isInstanceOf(OrderResult.Saved.class);

        assertThat(rows()).hasSize(5);
        assertThat(flights().orders()).hasSize(5);
        assertThat(flights().orbit(9).orElseThrow().fightersLeft()).isEqualTo(5);
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openFlights() {
        openOrders();
        test($(Button.class).withText(service.state(gameNumber, "Alpha").orElseThrow().editable() ? "Edit" : "View").all()
                .get(1)).click(); // Production, Flights, Votes
        assertThat($(Div.class).withClassName("flight-section").exists()).isTrue();
    }

    private Flights flights() {
        return service.state(gameNumber, "Alpha").orElseThrow().flights();
    }

    @SuppressWarnings("unchecked")
    private ComboBox<FlightDestination> destinationBox() {
        return (ComboBox<FlightDestination>) $(ComboBox.class).withCaption("To").single();
    }

    private IntegerField field(String label) {
        return $(IntegerField.class).withCaption(label).single();
    }

    private String orbitText(int index) {
        return $(Div.class).withClassName("flight-orbit").all().get(index).getElement().getTextRecursively();
    }

    private int distance(int from, int to) {
        return distances.findById(new PlanetDistance.Key(from, to)).orElseThrow().getDistance();
    }

    private static String stage(int distance) {
        return distance == 0 ? "D" : "D+" + distance;
    }

    private String planetName(int planet) {
        return jdbc.queryForObject("SELECT name FROM planet_turn_state WHERE planet_number = ?", String.class, planet);
    }

    /** Alpha's ships in orbit over a foreign planet (§6.36). */
    private void strayFleet(int planet, int fighters, int transporters) {
        jdbc.update("""
                INSERT INTO fleet (game_id, turn_id, owner_empire_id, fighters, transporters, origin_planet,
                                   destination_planet, turns_remaining)
                SELECT t.game_id, t.id, e.id, ?, ?, 1, ?, 0 FROM game_turn t JOIN empire e ON e.game_id = t.game_id
                WHERE t.turn_number = 0 AND e.player_number = 1""", fighters, transporters, planet);
    }

    private List<String> rows() {
        return jdbc.queryForList("SELECT CONCAT_WS(':', origin_planet, destination_planet, fighters, transporters) "
                + "FROM flight_order ORDER BY id", String.class);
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
