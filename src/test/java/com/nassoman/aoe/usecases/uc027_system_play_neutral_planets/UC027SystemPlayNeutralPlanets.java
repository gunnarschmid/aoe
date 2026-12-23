package com.nassoman.aoe.usecases.uc027_system_play_neutral_planets;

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
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.vaadin.flow.component.html.Paragraph;
import com.nassoman.aoe.neutral.KnownPlanet;
import com.nassoman.aoe.neutral.NeutralContext;
import com.nassoman.aoe.neutral.NeutralFlight;
import com.nassoman.aoe.neutral.NeutralPlanet;
import com.nassoman.aoe.neutral.NeutralStrategy;
import com.nassoman.aoe.orders.PlanetStock;
import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.orders.ProductionItem;
import com.nassoman.aoe.orders.ProductionPlan;
import com.nassoman.aoe.turns.TurnManagementService;
import com.nassoman.aoe.turns.TurnManagementView;
import com.nassoman.aoe.turns.TurnOverview;
import com.vaadin.flow.component.html.ListItem;
import java.util.Random;
import java.util.function.Function;
import java.util.Map;

/**
 * UC-027: System Plays the Neutral Planets (spec/use-cases/use-case-027-system-play-neutral-planets.md).
 * <p>
 * The strategies are checked one by one on hand-made planets; the evaluation is checked with
 * the scripted strategy on planet 17 Kalgourlie, while every other neutral planet plays
 * DEFENSIVE and keeps its ships home.
 */
@SpringBootTest
@WithMockUser(username = "Hydra", roles = "USER")
class UC027SystemPlayNeutralPlanets extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }

        /** BR-07: a new strategy is just one more component; the tests set its plans. */
        @Bean
        NeutralStrategy scriptedStrategy() {
            return SCRIPT;
        }
    }

    static final Scripted SCRIPT = new Scripted();

    static final class Scripted implements NeutralStrategy {
        Function<NeutralContext, Production> production = c -> Production.NONE;
        Function<NeutralContext, List<NeutralFlight>> flights = c -> List.of();

        @Override public String key() { return "SCRIPTED"; }
        @Override public String label() { return "Scripted"; }
        @Override public String description() { return "Plans set by the test."; }
        @Override public Production production(NeutralContext context) { return production.apply(context); }
        @Override public List<NeutralFlight> flights(NeutralContext context) { return flights.apply(context); }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired OrderSheetService service;
    @Autowired TurnManagementService turnManagement;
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
        SCRIPT.production = c -> Production.NONE;
        SCRIPT.flights = c -> List.of();
        // every neutral planet keeps still, except the one a test hands to the script
        sql("UPDATE planet_turn_state SET neutral_strategy = 'DEFENSIVE' WHERE neutral_strategy IS NOT NULL");
        sql("UPDATE planet_turn_state SET neutral_strategy = 'SCRIPTED' WHERE turn_id = ? AND planet_number = ?",
                turn(0).getId(), NEUTRAL);
        sql("DELETE FROM fleet WHERE turn_id = ? AND owner_empire_id IS NULL", turn(0).getId());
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

    /** A neutral planet; planet 1 Earth is Alpha's home. */
    static final int NEUTRAL = 17;

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_steps1to2_theFlightPlanBecomesANeutralFleet() {
        neutralOrbit(NEUTRAL, 20, 5);
        SCRIPT.flights = c -> List.of(new NeutralFlight(1, 12, 3));

        evaluate();

        int d = distance(NEUTRAL, 1);
        assertThat(sqlText("SELECT CONCAT(fighters, '/', transporters, '/', origin_planet, '/', turns_remaining) FROM fleet "
                + "WHERE turn_id = ? AND owner_empire_id IS NULL AND destination_planet = 1", turn(1).getId()))
                .as("like a player's flight (UC-014): distance + 1 turns, one stage flown").isEqualTo("12/3/17/" + d);
        assertThat(sqlText("SELECT CONCAT(fighters, '/', transporters) FROM fleet WHERE turn_id = ? AND owner_empire_id IS NULL "
                + "AND destination_planet = ? AND turns_remaining = 0", turn(1).getId(), NEUTRAL)).isEqualTo("8/2");
        assertThat(lastEvaluation().neutral()).containsExactly("17 Kalgourlie (Scripted) sends 12 FI, 3 TR to 1 Earth.");
    }

    @Test
    void mainFlow_steps3to4_theProductionPlanIsBuiltAtPlayersCosts() {
        sql("UPDATE planet_turn_state SET fighter_yards = 2, workforce = 100 WHERE turn_id = ? AND planet_number = ?",
                turn(0).getId(), NEUTRAL);
        Map<String, Object> before = planetRow(0);
        SCRIPT.production = c -> Production.of(0, 2, 0, 0, 1, 0, 2, 0); // 2 FP, 1 FY, 2 FI

        evaluate();

        Map<String, Object> after = planetRow(1);
        assertThat(after.get("fuel_plants")).isEqualTo((int) before.get("fuel_plants") + 2);
        assertThat(after.get("fighter_yards")).isEqualTo(3);
        assertThat(sql1("SELECT fighters FROM fleet WHERE turn_id = ? AND owner_empire_id IS NULL AND destination_planet = ? "
                + "AND turns_remaining = 0", turn(1).getId(), NEUTRAL)).as("UC-022 BR-02: in orbit at once").isEqualTo(2);
        assertThat(lastEvaluation().neutral()).isEmpty();
    }

    @Test
    void mainFlow_step5_neutralPlanetsGetPduUpToHdForFree() {
        sql("UPDATE planet_turn_state SET pdu = 0 WHERE turn_id = ? AND planet_number = ?", turn(0).getId(), NEUTRAL);
        evaluate();
        Map<String, Object> after = planetRow(1);
        assertThat((int) after.get("pdu")).isEqualTo((int) after.get("home_defense")).isPositive();
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_invalidPlansAreCutAndTheGmIsWarned() {
        neutralOrbit(NEUTRAL, 10, 0);
        SCRIPT.flights = c -> List.of(new NeutralFlight(99, 1, 0), new NeutralFlight(1, 50, -2));
        SCRIPT.production = c -> Production.of(-1, 0, 0, 0, 0, 0, 999, 0);

        evaluate();

        int yards = sql1("SELECT fighter_yards FROM planet_turn_state WHERE turn_id = ? AND planet_number = ?",
                turn(0).getId(), NEUTRAL);
        assertThat(lastEvaluation().neutral()).containsExactly(
                "Warning: 17 Kalgourlie (Scripted) cannot fly to planet 99.",
                "Warning: 17 Kalgourlie (Scripted) planned 50 FI, -2 TR to 1 Earth; cut to 10 FI, 0 TR.",
                "17 Kalgourlie (Scripted) sends 10 FI, 0 TR to 1 Earth.",
                "Warning: 17 Kalgourlie (Scripted) planned negative amounts; they count as 0.",
                "Warning: 17 Kalgourlie (Scripted) could not afford " + (999 - yards) + " FI.");

        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/turn");
        assertThat(getCurrentView()).isInstanceOf(TurnManagementView.class);
        assertThat($(ListItem.class).withClassName("turn-last-warning").all()).hasSize(4);
        assertThat(text()).contains("Neutral planets", "17 Kalgourlie (Scripted) sends 10 FI, 0 TR to 1 Earth.");
    }

    @Test
    void af1_anUnknownStrategyPlaysTheDefault() {
        sql("UPDATE planet_turn_state SET neutral_strategy = 'GONE' WHERE turn_id = ? AND planet_number = ?",
                turn(0).getId(), NEUTRAL);
        neutralOrbit(NEUTRAL, 3, 0);
        evaluate();
        assertThat(lastEvaluation().neutral()).as("once, though it moves and builds")
                .containsOnlyOnce("Warning: 17 Kalgourlie has the unknown strategy \"GONE\"; it plays CLASSIC.");
    }

    // --- Common business rules --------------------------------------------------------------

    @Test
    void br01_neutralFleetsReinforceNeutralPlanetsAndAttackEmpires() {
        sql("DELETE FROM fleet WHERE turn_id = ? AND destination_planet = 9", turn(0).getId());
        arriving(9, 300, 40);       // Alpha's Barnard's Arrow
        arriving(NEUTRAL, 7, 1);    // a neutral planet

        evaluate();

        assertThat(sql1("SELECT COUNT(*) FROM combat_report WHERE turn_id = ? AND planet_number = ?", turn(1).getId(), NEUTRAL))
                .as("no fight at a neutral planet").isZero();
        assertThat(sqlText("SELECT CONCAT(fighters, '/', transporters) FROM fleet WHERE turn_id = ? AND owner_empire_id IS NULL "
                + "AND destination_planet = ? AND turns_remaining = 0", turn(1).getId(), NEUTRAL)).isEqualTo("7/1");
        assertThat(sql1("SELECT COUNT(*) FROM combat_report WHERE turn_id = ? AND planet_number = 9", turn(1).getId()))
                .as("an empire's planet is attacked").isEqualTo(1);
    }

    @Test
    void br02_aPlanetConqueredByNeutralTransportersBecomesNeutral() {
        sql("UPDATE planet_turn_state SET pdu = 0 WHERE turn_id = ? AND planet_number = 9", turn(0).getId());
        sql("DELETE FROM fleet WHERE turn_id = ? AND destination_planet = 9", turn(0).getId());
        arriving(9, 300, 40);

        evaluate();

        assertThat(sqlText("SELECT CONCAT(COALESCE(CAST(owner_empire_id AS VARCHAR), 'neutral'), '/', neutral_strategy) "
                + "FROM planet_turn_state WHERE turn_id = ? AND planet_number = 9", turn(1).getId()))
                .isEqualTo("neutral/CLASSIC"); // the game's strategy (UC-026 BR-04)
    }

    @Test
    void br04_pduBeyondHdCost15AEach() {
        NeutralPlanet planet = planet(17, 100, 50, 50, 50, 0, 0, 5, 5, 0, 0);
        Production plan = strategy("DEFENSIVE").production(context(planet, List.of(), 1));
        assertThat(plan.get(ProductionItem.PDU)).as("100 A buy 6 of the 10 wanted").isEqualTo(6);
        assertThat(ProductionPlan.of(stock(planet), plan).workforceLeft()).isEqualTo(10);
    }

    @Test
    void br06_otherPlanetsShowOnlyTheirOwnerAndStartingValues_notTheirRealStrength() {
        sql("UPDATE fleet SET fighters = 500 WHERE turn_id = ? AND owner_empire_id = ? AND destination_planet = 1",
                turn(0).getId(), empireId(1));
        sql("UPDATE planet_turn_state SET pdu = 90 WHERE turn_id = ? AND planet_number = 1", turn(0).getId());
        NeutralContext[] seen = new NeutralContext[1];
        SCRIPT.production = c -> {
            seen[0] = c;
            return Production.NONE;
        };

        evaluate();

        KnownPlanet earth = known(seen[0], 1);
        Map<String, Object> start = jdbc.queryForMap(
                "SELECT initial_fighters, initial_pdu FROM planet_template WHERE planet_number = 1");
        assertThat(earth).as("the planet table's start, not the 500 FI and 90 PDU there now")
                .isEqualTo(new KnownPlanet(1, "Earth", 1, (int) start.get("initial_fighters"), (int) start.get("initial_pdu"), null));
        assertThat(known(seen[0], 2).owner()).isEqualTo(2);
        assertThat(known(seen[0], 18).neutral()).isTrue();
        assertThat(seen[0].planet().number()).as("its own planet in full").isEqualTo(NEUTRAL);
    }

    @Test
    void br06_theNeutralsRememberTheirLatestCombatThere() {
        // turn 0: neutrals attacked Alpha's Barnard's Arrow (9); 18 of Alpha's 30 FI were left, at 4 PDU
        combat(9, empireId(1), 4, new Object[] {null, "ATTACKS", 10, 10}, new Object[] {empireId(1), "DEFENDS", 30, 12});
        // a fight between empires only, at Bravo's home: the neutrals did not see it
        combat(2, empireId(2), 13, new Object[] {empireId(3), "ATTACKS", 5, 5}, new Object[] {empireId(2), "DEFENDS", 25, 1});
        // the neutrals fought at Charlie's home while Bravo held it: no longer telling
        combat(3, empireId(2), 2, new Object[] {null, "ATTACKS", 5, 5}, new Object[] {empireId(2), "DEFENDS", 9, 0});
        NeutralContext[] seen = new NeutralContext[1];
        SCRIPT.production = c -> {
            seen[0] = c;
            return Production.NONE;
        };

        evaluate();

        assertThat(known(seen[0], 9)).isEqualTo(new KnownPlanet(9, "Barnard's Arrow", 1, 18, 4, 0));
        assertThat(known(seen[0], 2).seenInTurn()).isNull();
        assertThat(known(seen[0], 3)).satisfies(k -> assertThat(k.seenInTurn()).isNull());
    }

    @Test
    void br06_theSameSeedGivesTheSameDecisions() {
        NeutralPlanet planet = planet(17, 500, 80, 80, 80, 4, 2, 6, 6, 30, 10);
        List<KnownPlanet> others = List.of(neutral(1), neutral(2));
        for (String key : List.of("CLASSIC", "CHAOTIC")) {
            NeutralStrategy s = strategy(key);
            assertThat(describe(s.production(context(planet, others, 42))))
                    .isEqualTo(describe(s.production(context(planet, others, 42))));
            assertThat(s.flights(context(planet, others, 42))).isEqualTo(s.flights(context(planet, others, 42)));
        }
    }

    // --- CLASSIC ----------------------------------------------------------------------------

    @Test
    void classic_br10_fightersThenTransportersThenYardsAndFactoriesInTurn() {
        NeutralPlanet planet = planet(17, 200, 100, 100, 100, 5, 2, 5, 5, 0, 0);
        Production plan = strategy("CLASSIC").production(context(planet, List.of(), 1));
        assertThat(describe(plan)).isEqualTo("FP 4, OP 3, RP 3, FY 3, FI 5, TR 2");
        assertThat(ProductionPlan.of(stock(planet), plan).overBudget()).as("built in full").isFalse();
    }

    @Test
    void classic_br11_aRandomShareFliesToOneRandomPlanet() {
        NeutralPlanet planet = planet(17, 0, 0, 0, 0, 0, 0, 5, 5, 40, 10);
        Random dice = new Random(5);
        int share = dice.nextInt(101);
        int target = List.of(1, 2).get(dice.nextInt(2));

        assertThat(strategy("CLASSIC").flights(context(planet, List.of(neutral(1), neutral(2)), 5)))
                .containsExactly(new NeutralFlight(target, 40 * share / 100, 10 * share / 100));
    }

    // --- DEFENSIVE --------------------------------------------------------------------------

    @Test
    void defensive_br20_pduToThreeTimesHdThenFightersFactoriesAndYards_br21_noFlights() {
        NeutralPlanet planet = planet(17, 300, 50, 50, 50, 3, 5, 2, 4, 30, 10);
        NeutralStrategy defensive = strategy("DEFENSIVE");
        Production plan = defensive.production(context(planet, List.of(), 1));
        assertThat(describe(plan)).as("PDU up to 12, the first 4 free").isEqualTo("PDU 8, FP 3, OP 3, RP 9, FY 2, FI 3");
        assertThat(defensive.flights(context(planet, List.of(neutral(1)), 1))).isEmpty();
    }

    // --- AGGRESSIVE -------------------------------------------------------------------------

    @Test
    void aggressive_br30_shipsThreeToOneThenTransporterYardsFactoriesAndYards() {
        NeutralPlanet planet = planet(17, 400, 100, 100, 100, 4, 1, 5, 5, 0, 0);
        Production plan = strategy("AGGRESSIVE").production(context(planet, List.of(), 1));
        assertThat(describe(plan)).isEqualTo("FP 10, OP 12, RP 20, FY 1, TY 1, FI 4, TR 1");
    }

    @Test
    void aggressive_br31_br32_attacksTheBestKnownChanceNearby_withAGarrison() {
        NeutralPlanet home = planet(1, 0, 0, 0, 0, 0, 0, 5, 5, 40, 10);
        List<KnownPlanet> others = List.of(
                known(2, 5, 10),   // distance D = 2: chance 3
                known(3, 5, 5),    // D + 1: chance 6, the best
                known(4, 0, 0));   // too far
        Map<Integer, Integer> distances = Map.of(2, 2, 3, 3, 4, 5);

        assertThat(strategy("AGGRESSIVE").flights(context(home, others, distances)))
                .as("10 FI (25 %) stay behind").containsExactly(new NeutralFlight(3, 30, 10));
    }

    @Test
    void aggressive_br32_br33_waitsWithoutAWinnableTarget() {
        NeutralPlanet home = planet(1, 0, 0, 0, 0, 0, 0, 5, 5, 40, 10);
        NeutralStrategy aggressive = strategy("AGGRESSIVE");
        assertThat(aggressive.flights(context(home, List.of(known(2, 0, 21)), Map.of(2, 1))))
                .as("3000 < 1.5 × 21 FI × 100").isEmpty();
        assertThat(aggressive.flights(context(home, List.of(known(2, 15, 0)), Map.of(2, 1))))
                .as("10 TR × 150 is not more than 15 PDU × 100").isEmpty();
        assertThat(aggressive.flights(context(home, List.of(known(2, 14, 0)), Map.of(2, 1))))
                .containsExactly(new NeutralFlight(2, 30, 10));
    }

    // --- CHAOTIC ----------------------------------------------------------------------------

    @Test
    void chaotic_br40_buildsRandomItemsUntilNothingIsAffordable() {
        NeutralPlanet planet = planet(17, 500, 60, 60, 60, 3, 3, 5, 5, 0, 0);
        Random seeds = new Random(2026);
        for (int i = 0; i < 20; i++) {
            long seed = seeds.nextLong();
            Production plan = strategy("CHAOTIC").production(context(planet, List.of(), seed));
            ProductionPlan built = ProductionPlan.of(stock(planet), plan);
            assertThat(built.overBudget()).isFalse();
            assertThat(built.workforceLeft()).as("not even an ore plant (4 A) is left").isLessThan(4);
        }
    }

    @Test
    void chaotic_br41_halfTheTimeNothing() {
        NeutralPlanet planet = planet(17, 0, 0, 0, 0, 0, 0, 5, 5, 40, 10);
        Random seeds = new Random(2026); // turn seeds are random longs (UC-021 BR-04)
        long still = java.util.stream.LongStream.generate(seeds::nextLong).limit(200)
                .filter(seed -> strategy("CHAOTIC").flights(context(planet, List.of(neutral(1)), seed)).isEmpty()).count();
        assertThat(still).isBetween(80L, 130L);
    }

    // --- Helpers ----------------------------------------------------------------------------

    private NeutralStrategy strategy(String key) {
        return strategies.find(key).orElseThrow();
    }

    private static NeutralPlanet planet(int number, int workforce, int fuel, int ore, int rare, int fighterYards,
                                        int transporterYards, int pdu, int homeDefense, int fighters, int transporters) {
        return new NeutralPlanet(number, "P" + number, workforce, fuel, ore, rare, fighterYards, transporterYards,
                pdu, homeDefense, 100, fighters, transporters);
    }

    private static KnownPlanet neutral(int number) {
        return new KnownPlanet(number, "P" + number, null, 0, 0, null);
    }

    /** An empire's planet as the neutrals saw it in a combat in turn 1. */
    private static KnownPlanet known(int number, int pdu, int fighters) {
        return new KnownPlanet(number, "P" + number, 1, fighters, pdu, 1);
    }

    private static KnownPlanet known(NeutralContext context, int number) {
        return context.planets().stream().filter(k -> k.number() == number).findFirst().orElseThrow();
    }

    /** Every planet 1 away from every other; the planet itself is listed too, as in the evaluation. */
    private static NeutralContext context(NeutralPlanet planet, List<KnownPlanet> others, long seed) {
        return new NeutralContext(planet, withSelf(planet, others), (a, b) -> 1, new Random(seed));
    }

    private static NeutralContext context(NeutralPlanet planet, List<KnownPlanet> others, Map<Integer, Integer> distances) {
        return new NeutralContext(planet, withSelf(planet, others), (a, b) -> distances.getOrDefault(b, 1), new Random(1));
    }

    private static List<KnownPlanet> withSelf(NeutralPlanet planet, List<KnownPlanet> others) {
        List<KnownPlanet> all = new java.util.ArrayList<>(others);
        all.add(neutral(planet.number()));
        return all;
    }

    /** A combat report of turn 0; each participant is {empire id or null, stance, fighters, fighters lost}. */
    private void combat(int planet, Long owner, int pdu, Object[]... participants) {
        sql("INSERT INTO combat_report (game_id, turn_id, planet_number, owner_empire_id, pdu) VALUES (?, ?, ?, ?, ?)",
                game().getId(), turn(0).getId(), planet, owner, pdu);
        long report = jdbc.queryForObject("SELECT id FROM combat_report WHERE turn_id = ? AND planet_number = ?", Long.class,
                turn(0).getId(), planet);
        for (Object[] p : participants) {
            sql("INSERT INTO combat_participant (combat_report_id, empire_id, stance, fighters, transporters, fighters_lost) "
                    + "VALUES (?, ?, ?, ?, 0, ?)", report, p[0], p[1], p[2], p[3]);
        }
    }

    private static PlanetStock stock(NeutralPlanet p) {
        return new PlanetStock(p.workforce(), p.fuel(), p.ore(), p.rare(), p.fighterYards(), p.transporterYards(), p.pdu(),
                p.homeDefense());
    }

    private static String describe(Production plan) {
        return String.join(", ", java.util.Arrays.stream(ProductionItem.values()).filter(i -> plan.get(i) > 0)
                .map(i -> i.label() + " " + plan.get(i)).toList());
    }

    private void neutralOrbit(int planet, int fighters, int transporters) {
        fleet(planet, planet, 0, fighters, transporters);
    }

    /** A neutral fleet one stage away. */
    private void arriving(int planet, int fighters, int transporters) {
        fleet(NEUTRAL, planet, 1, fighters, transporters);
    }

    private void fleet(int origin, int destination, int turnsRemaining, int fighters, int transporters) {
        sql("INSERT INTO fleet (game_id, turn_id, owner_empire_id, fighters, transporters, origin_planet, destination_planet, "
                + "turns_remaining, is_retreat) VALUES (?, ?, NULL, ?, ?, ?, ?, ?, FALSE)", game().getId(), turn(0).getId(),
                fighters, transporters, origin, destination, turnsRemaining);
    }

    private int distance(int from, int to) {
        return sql1("SELECT distance FROM planet_distance WHERE from_planet = ? AND to_planet = ?", from, to);
    }

    private Map<String, Object> planetRow(int turnNumber) {
        return jdbc.queryForMap("SELECT * FROM planet_turn_state WHERE turn_id = ? AND planet_number = ?",
                turn(turnNumber).getId(), NEUTRAL);
    }

    private TurnOverview.LastEvaluation lastEvaluation() {
        return turnManagement.overview(gameNumber, "Hydra", false).orElseThrow().lastEvaluation();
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
