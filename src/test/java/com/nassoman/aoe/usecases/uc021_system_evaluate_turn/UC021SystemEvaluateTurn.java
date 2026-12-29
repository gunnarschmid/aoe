package com.nassoman.aoe.usecases.uc021_system_evaluate_turn;

import com.nassoman.aoe.evaluation.Economy;
import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.evaluation.TurnEvaluationService.Result;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.EndReason;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.vote.VoteStatus;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.report.GnpTable;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.galaxy.PlanetDistanceRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.game.RuleVariantRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import com.nassoman.aoe.repository.report.GnpEntryRepository;
import com.nassoman.aoe.repository.report.HallOfFameEntryRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.vote.VoteRepository;
import com.nassoman.aoe.turns.TurnManagementView;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.ListItem;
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
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

/**
 * UC-021: System Evaluates a Turn (spec/use-cases/use-case-021-system-evaluate-turn.md).
 * <p>
 * Hydra runs game "Dawn" with Alpha … Hotel; Alpha is player 1 with Earth (1) and Barnard's
 * Arrow (9). Turn 1 is open. Tests change the Turn 0 snapshot with SQL to set up a situation,
 * then let the deadline pass and start the evaluation as the scheduler does.
 */
@SpringBootTest
@WithMockUser(username = "Hydra", roles = "USER")
class UC021SystemEvaluateTurn extends SpringBrowserlessTest {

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

    @Autowired TurnEvaluationService evaluation;
    @Autowired OrderSheetService orders;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired GameRepository games;
    @Autowired GameTurnRepository turns;
    @Autowired EmpireRepository empires;
    @Autowired EmpireTurnStateRepository empireStates;
    @Autowired PlanetTurnStateRepository planetStates;
    @Autowired FleetRepository fleets;
    @Autowired OrderSheetRepository sheets;
    @Autowired NewsItemRepository news;
    @Autowired VoteRepository votes;
    @Autowired RuleVariantRepository ruleVariants;
    @Autowired GnpEntryRepository gnp;
    @Autowired HallOfFameEntryRepository hallOfFame;
    @Autowired PlanetDistanceRepository distances;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired RecordingMailer mailer;
    @Autowired TransactionTemplate transaction;
    @MockitoSpyBean GnpTable gnpTable;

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
        setup.start(gameNumber, "Hydra", seats, Instant.now().plus(7, ChronoUnit.DAYS), NeutralStrategies.DEFAULT,
                List.of(RULE_QUESTION));
        mailer.reset();
    }

    @AfterEach
    void cleanUp() {
        reset(gnpTable);
        for (String table : List.of("hall_of_fame_entry", "rule_variant", "combat_participant", "combat_report",
                "flight_order", "production_order", "vote_ballot", "order_sheet", "gnp_entry", "news_item", "vote",
                "cargo_shipment", "fleet", "political_relation", "empire_turn_state", "planet_turn_state")) {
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
    void mainFlow_step1_locksTheSheetsAndRecordsNmr() {
        PLAYERS.subList(0, 7).forEach(name -> orders.submit(gameNumber, name));

        assertThat(passDeadline()).containsExactly(new Result.Evaluated(1, false));

        assertThat(turn(1).getStatus()).isEqualTo(TurnStatus.EVALUATED);
        assertThat(sheets.findByTurn(turn(1))).extracting(s -> s.getStatus()).containsOnly(OrderSheetStatus.PROCESSED);
        assertThat(empire(8).getConsecutiveNmr()).isEqualTo(1);
        assertThat(empire(1).getConsecutiveNmr()).isZero();
        assertThat(news(1, NewsCategory.NMR)).containsExactly("No moves received from Ruler 8.");
        assertThat(orders.state(gameNumber, "Alpha").orElseThrow())
                .satisfies(state -> assertThat(state.turnNumber()).isEqualTo(2))
                .satisfies(state -> assertThat(state.editable()).isTrue());
    }

    @Test
    void mainFlow_step4_flightsLeaveAndArriveByDistance() {
        int distance = distance(1, 9);
        orders.addFlight(gameNumber, "Alpha", 1, 9, 5, 2);
        orders.submit(gameNumber, "Alpha");

        passDeadline();

        assertThat(orbit(1, 1)).isEqualTo(new int[] {15 - 5, 4 - 2});
        if (distance == 0) {
            assertThat(orbit(1, 9)).as("D arrives in this evaluation").isEqualTo(new int[] {10 + 5, 9 + 2});
        } else {
            Fleet moving = fleets.findByTurnAndOwner(turn(1), empire(1)).stream()
                    .filter(f -> f.getTurnsRemaining() > 0).findFirst().orElseThrow();
            assertThat(moving.getDestinationPlanet()).isEqualTo(9);
            assertThat(moving.getTurnsRemaining()).as("one stage closer").isEqualTo(distance);
        }
    }

    @Test
    void mainFlow_step5_productionIsBuiltAndShortagesArePublished() {
        orders.saveProduction(gameNumber, "Alpha", 1, Production.of(1, 0, 0, 0, 0, 0, 2, 0));
        orders.saveProduction(gameNumber, "Alpha", 9, Production.of(0, 100, 0, 0, 0, 0, 0, 0)); // 500 A > 240
        orders.submit(gameNumber, "Alpha");

        passDeadline();

        PlanetTurnState earth = planet(1, 1);
        assertThat(earth.getPdu()).isEqualTo(7);
        assertThat(orbit(1, 1)).as("UC-022 BR-02: new ships are in orbit").isEqualTo(new int[] {17, 4});
        BigDecimal pr = new BigDecimal("0.683");
        assertThat(earth.getRare()).isEqualTo(Economy.stockAfterOutput(30 - 6, 3, pr));
        assertThat(earth.getFuel()).isEqualTo(Economy.stockAfterOutput(30 - 2, 3, pr));
        assertThat(planet(1, 9).getFuelPlants()).as("cut to 240 A").isEqualTo(3 + 48);
        assertThat(news(1, NewsCategory.SHORTAGE)).containsExactly("Ruler 1 runs short on Barnard's Arrow.");
    }

    @Test
    void mainFlow_step6_aPlanetWithoutPduRevolts() {
        sql("UPDATE planet_turn_state SET pdu = 0 WHERE turn_id = ? AND planet_number = 9", turn(0).getId());
        noFleetsAt(9); // Alpha's ships there would win the planet back at once (step 9)

        passDeadline();

        PlanetTurnState barnard = planet(1, 9);
        assertThat(barnard.getOwner()).as("revolution: the planet becomes neutral").isNull();
        assertThat(barnard.getNeutralStrategy()).isEqualTo(NeutralStrategies.DEFAULT);
        assertThat(barnard.getMorale()).as("PM% 50, then +10 growth").isEqualTo(60);
        assertThat(barnard.getPdu()).as("UC-027 step 5: a neutral planet gets PDU up to HD").isEqualTo(6);
        assertThat(news(1, NewsCategory.REVOLUTION))
                .containsExactly("Revolution on Barnard's Arrow! The planet breaks away from Ruler 1.");
    }

    @Test
    void mainFlow_step6_anEmpireInDebtRevoltsEverywhere() {
        sql("UPDATE empire_turn_state SET political_points = -1 WHERE turn_id = ? AND empire_id = ?",
                turn(0).getId(), empire(2).getId());
        sql("UPDATE planet_turn_state SET pdu = 20 WHERE turn_id = ? AND planet_number IN (2, 10)", turn(0).getId());

        passDeadline();

        assertThat(news(1, NewsCategory.REVOLT)).hasSize(2).allMatch(text -> text.startsWith("Revolt on "));
        assertThat(news(1, NewsCategory.REVOLT)).anyMatch(text -> text.startsWith("Revolt on Crab: "))
                .anyMatch(text -> text.startsWith("Revolt on Outpost: "));
    }

    @Test
    void mainFlow_step7_outputGrowthAndMorale() {
        sql("UPDATE planet_turn_state SET fuel = 0, fuel_plants = 30, production_rate = 0.816 WHERE turn_id = ? "
                + "AND planet_number = 7", turn(0).getId());

        passDeadline();

        PlanetTurnState sombrero = planet(1, 7);
        assertThat(sombrero.getFuel()).as("30 FP × PR 0.816 = 24 FUEL").isEqualTo(24);
        assertThat(sombrero.getMorale()).isEqualTo(160);
        int gip = Economy.gip(36, 240, new BigDecimal("0.816"), 24 + 30 + 30);
        assertThat(sombrero.getGip()).isEqualTo(gip);
        assertThat(sombrero.getGipHighWater()).isEqualTo(gip);
        assertThat(sombrero.getWorkforce()).as("GIP %d passed 40", gip).isEqualTo(240 + Economy.level(gip, 40));
        assertThat(sombrero.getHomeDefense()).isEqualTo(Economy.homeDefense(sombrero.getWorkforce()));
        assertThat(planet(1, 1).getMorale()).as("max 250 is far").isEqualTo(160);
        assertThat(planet(1, 17).getMorale()).isEqualTo(110);
    }

    @Test
    void mainFlow_step8_politicalPointsFromTheRelations() {
        declare(1, 2, 2);
        declare(2, 1, 2);
        declare(3, 4, 0);

        passDeadline();

        assertThat(pp(1)).isEqualTo(1);
        assertThat(pp(2)).isEqualTo(1);
        assertThat(pp(3)).isEqualTo(-1);
        assertThat(pp(4)).as("effective PV = min of both sides").isEqualTo(-1);
        assertThat(pp(5)).isZero();
    }

    @Test
    void mainFlow_step11_gnpTableAndElimination() {
        // Hotel loses its planets to Golf and keeps only FI.
        sql("UPDATE planet_turn_state SET owner_empire_id = ? WHERE turn_id = ? AND owner_empire_id = ?",
                empire(7).getId(), turn(0).getId(), empire(8).getId());
        sql("UPDATE fleet SET owner_empire_id = ? WHERE turn_id = ? AND owner_empire_id = ?",
                empire(7).getId(), turn(0).getId(), empire(8).getId());
        sql("INSERT INTO fleet (game_id, turn_id, owner_empire_id, fighters, transporters, origin_planet, "
                + "destination_planet, turns_remaining) VALUES (?, ?, ?, 4, 0, 30, 30, 3)",
                game().getId(), turn(0).getId(), empire(8).getId());

        passDeadline();

        assertThat(gnp.findByTurnOrderByGnpPosition(turn(1))).hasSize(8);
        assertThat(empire(8).getStatus()).isEqualTo(EmpireStatus.ELIMINATED);
        assertThat(fleets.findByTurnAndOwner(turn(1), empire(8))).as("their FI are disbanded").isEmpty();
        assertThat(news(1, NewsCategory.ELIMINATION)).containsExactly("Ruler 8 has been eliminated.");

        passDeadline(2);
        assertThat(empireStates.findByEmpireAndTurn(empire(8), turn(2))).isEmpty();
        assertThat(gnp.findByTurnOrderByGnpPosition(turn(2))).hasSize(7);
    }

    @Test
    void mainFlow_steps12and13_nextTurnAndEmails() {
        Instant before = Instant.now();

        passDeadline();

        GameTurn evaluated = turn(1);
        assertThat(evaluated.getEvaluatedAt()).isAfterOrEqualTo(before.truncatedTo(ChronoUnit.MILLIS));
        assertThat(planetStates.findByTurnOrderByPlanetNumber(evaluated)).hasSize(40);
        assertThat(empireStates.findByTurn(evaluated)).hasSize(8);
        GameTurn next = turn(2);
        assertThat(next.getStatus()).isEqualTo(TurnStatus.OPEN);
        assertThat(next.getDeadline()).as("UC-020 BR-02").isEqualTo(
                evaluated.getEvaluatedAt().truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofDays(7)));
        assertThat(game().getCurrentTurnNumber()).isEqualTo(1);

        assertThat(news(1, NewsCategory.VOTE)).contains(
                "Rule question \"" + RULE_QUESTION + "\": no votes were cast, so the official rule stays.");
        assertThat(game().getPlannedTurnCount()).as("without ballots the middle of 10–30").isEqualTo(20);
        assertThat(mailer.sent()).hasSize(8).allMatch(m -> m.subject().equals(
                "Ashes of Empire: turn 1 of game " + gameNumber + " is evaluated"));
        assertThat(mailer.sent().getFirst().body())
                .contains("/games/" + gameNumber + "/report", "Orders for turn 2 are due by ");
    }

    @Test
    void mainFlow_votesAreClosed() {
        orders.saveBallot(gameNumber, "Alpha", vote("GAME_LENGTH"), 10);
        orders.saveBallot(gameNumber, "Bravo", vote("GAME_LENGTH"), 15);
        orders.saveBallot(gameNumber, "Charlie", vote("GAME_LENGTH"), 30); // a draft: not counted
        orders.saveBallot(gameNumber, "Alpha", vote("RULE_QUESTION"), 1);
        orders.saveBallot(gameNumber, "Bravo", vote("RULE_QUESTION"), 1);
        orders.submit(gameNumber, "Alpha");
        orders.submit(gameNumber, "Bravo");

        passDeadline();

        assertThat(game().getPlannedTurnCount()).as("UC-019 BR-01: integer average").isEqualTo(12);
        assertThat(votes.findByGameAndStatus(game(), VoteStatus.OPEN)).isEmpty();
        assertThat(ruleVariants.findByGame(game())).singleElement()
                .satisfies(v -> assertThat(v.getVariantValue()).isEqualTo("YES"));
        assertThat(news(1, NewsCategory.VOTE)).containsExactly(
                "The length of the game has been decided. It stays secret until the game ends.",
                "Rule question \"" + RULE_QUESTION + "\": accepted, 2 to 0.");
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_anErrorRollsEverythingBack() {
        orders.submit(gameNumber, "Alpha");
        doThrow(new IllegalStateException("Disk full")).when(gnpTable).compute(any(), any());

        assertThat(passDeadline()).containsExactly(new Result.Failed("Disk full"));

        GameTurn turn = turn(1);
        assertThat(turn.getStatus()).isEqualTo(TurnStatus.OPEN);
        assertThat(turn.getEvaluationError()).isEqualTo("Disk full");
        assertThat(planetStates.findByTurnOrderByPlanetNumber(turn)).as("BR-02").isEmpty();
        assertThat(news.findAll()).noneMatch(n -> n.getTurn().getId().equals(turn.getId()));
        assertThat(turns.findByGameAndTurnNumber(game(), 2)).isEmpty();
        assertThat(sheets.findByTurn(turn)).extracting(s -> s.getStatus()).containsOnly(OrderSheetStatus.SUBMITTED);
        assertThat(mailer.sent()).singleElement().satisfies(m -> {
            assertThat(m.to()).isEqualTo("hydra@example.org");
            assertThat(m.body()).contains("Disk full", "/games/" + gameNumber + "/turn");
        });
        assertThat(orders.withdraw(gameNumber, "Alpha")).as("the sheets stay locked")
                .isInstanceOf(OrderResult.Locked.class);
        assertThat(evaluation.startDue()).as("not started again by itself").isEmpty();

        reset(gnpTable);
        assertThat(evaluation.evaluate(turn.getId(), true)).isEqualTo(new Result.Evaluated(1, false));
        assertThat(turn(1).getEvaluationError()).isNull();
    }

    @Test
    void af1_theGameMasterRetriesFromThePage() {
        doThrow(new IllegalStateException("Disk full")).when(gnpTable).compute(any(), any());
        passDeadline();
        reset(gnpTable);

        openTurnPage();
        assertThat($(Div.class).withClassName("turn-evaluation-failed").single().getElement().getTextRecursively())
                .contains("The evaluation failed and was rolled back: Disk full.");
        test($(Button.class).withText("Evaluate turn").single()).click();
        assertThat($(ListItem.class).all()).as("NMR empires listed").hasSize(8);
        test($(Button.class).withClassName("turn-evaluate-confirm").single()).click();

        assertThat(turn(1).getStatus()).isEqualTo(TurnStatus.EVALUATED);
        assertThat($(H1.class).single().getText()).isEqualTo("Turn 2");
        assertThat($(Div.class).withClassName("turn-last-evaluation").single().getElement().getTextRecursively())
                .contains("Last evaluation: turn 1", "No moves received8");
    }

    @Test
    void af2_turnLimitEndsTheGame() {
        // The game is set to 10 turns and turn 10 is open: number the turns 9 and 10.
        sql("UPDATE vote SET status = 'CLOSED' WHERE game_id = ?", game().getId());
        sql("UPDATE game SET planned_turn_count = 10 WHERE id = ?", game().getId());
        sql("UPDATE game_turn SET turn_number = turn_number + 9 WHERE game_id = ?", game().getId());

        assertThat(passDeadline(10)).containsExactly(new Result.Evaluated(10, true));

        Game game = game();
        assertThat(game.getStatus()).isEqualTo(GameStatus.ENDED);
        assertThat(game.getEndReason()).isEqualTo(EndReason.TURN_LIMIT);
        int leader = transaction.execute(status ->
                gnp.findByTurnOrderByGnpPosition(turn(10)).getFirst().getEmpire().getPlayerNumber());
        assertThat(game.getWinner().getPlayerNumber()).as("the GNP leader").isEqualTo(leader);
        assertThat(turns.findByGameAndTurnNumber(game, 11)).as("no new turn").isEmpty();
        assertThat(game.getCurrentTurnNumber()).isEqualTo(10);
        assertThat(hallOfFame.findByGameOrderByFinalRank(game)).hasSize(8).first()
                .satisfies(e -> assertThat(e.getVictoryType()).isEqualTo(EndReason.TURN_LIMIT));
        assertThat(news(10, NewsCategory.GAME_END)).singleElement().asString()
                .startsWith("The war for the galaxy is over! The last turn has been played, and the strongest economy "
                        + "carries the day.")
                .contains("the bards are already singing of Ruler " + leader + ", the victor of ")
                .contains("Final standings: 1. Ruler " + leader)
                .endsWith("The game lasted 10 turns.");
        assertThat(mailer.sent()).hasSize(8).allMatch(m -> m.subject().endsWith("has ended"));
    }

    @Test
    void af2_planetVictory() {
        // PDU at least HD, or a planet whose PDU the neutrals had not yet raised could revolt
        // in turn 1 and, by the dice, break away (Revolution): Charlie would keep only 13
        sql("UPDATE planet_turn_state SET owner_empire_id = ?, neutral_strategy = NULL, pdu = GREATEST(pdu, home_defense) "
                + "WHERE turn_id = ? AND planet_number BETWEEN 17 AND 28", empire(3).getId(), turn(0).getId());
        for (int planet = 17; planet <= 28; planet++) {
            noFleetsAt(planet); // the neutral ships would attack
        }
        // the other neutral planets stay at home: a CLASSIC one sends ships to a random planet
        // (UC-027 BR-11), which may be one of Charlie's
        sql("UPDATE planet_turn_state SET neutral_strategy = 'DEFENSIVE' WHERE turn_id = ? AND owner_empire_id IS NULL",
                turn(0).getId());

        passDeadline();

        assertThat(game().getEndReason()).as("14 planets: more than 13").isEqualTo(EndReason.PLANET_VICTORY);
        assertThat(game().getWinner().getPlayerNumber()).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT u.username FROM hall_of_fame_entry h JOIN app_user u ON u.id = h.user_id "
                + "WHERE h.final_rank = 1", String.class)).isEqualTo("Charlie");
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br03_aFinishedEvaluationCannotBeRepeated() {
        passDeadline();
        assertThat(evaluation.evaluate(turn(1).getId(), true)).isEqualTo(new Result.NotStarted());
        assertThat(turns.findByGameOrderByTurnNumber(game())).hasSize(3);
    }

    @Test
    void br04_theTurnSeedMakesItReproducible() {
        Supplier<Integer> revolt = () -> {
            sql("UPDATE planet_turn_state SET pdu = 1 WHERE turn_id = ? AND planet_number = 1", turn(0).getId());
            sql("UPDATE game_turn SET random_seed = 42 WHERE id = ?", turn(1).getId());
            passDeadline();
            return planet(1, 1).getPdu();
        };
        int first = revolt.get();
        String firstNews = news(1, NewsCategory.REVOLT).toString() + news(1, NewsCategory.REVOLUTION);
        cleanUp();
        setUp();
        assertThat(revolt.get()).isEqualTo(first);
        assertThat(news(1, NewsCategory.REVOLT).toString() + news(1, NewsCategory.REVOLUTION)).isEqualTo(firstNews);
    }

    @Test
    void br05_growthDoesNotCauseARevoltInTheSameTurn() {
        // Earth: A 240, HD 6, PDU 6. With 50 FP the GIP passes 40, A grows to 241 and HD to 7.
        sql("UPDATE planet_turn_state SET fuel_plants = 50 WHERE turn_id = ? AND planet_number = 1", turn(0).getId());

        passDeadline();

        PlanetTurnState earth = planet(1, 1);
        assertThat(earth.getHomeDefense()).isEqualTo(7);
        assertThat(earth.getPdu()).isEqualTo(6);
        assertThat(news(1, NewsCategory.REVOLT)).isEmpty();
        assertThat(earth.getOwner().getPlayerNumber()).isEqualTo(1);
    }

    @Test
    void br06_gipHighWaterMark() {
        assertThat(Economy.workforceGrowth(70, 85)).as("85 → 70").isZero();
        assertThat(Economy.workforceGrowth(85, 85)).as("back to 85").isZero();
        assertThat(Economy.workforceGrowth(125, 85)).as("above 120").isEqualTo(1);
        assertThat(Economy.workforceGrowth(205, 125)).as("above 160 and 200").isEqualTo(2);
        assertThat(Economy.productionRateGrowth(205, 125)).isEqualByComparingTo("0.016");
        assertThat(Economy.productionRateGrowth(199, 125)).isEqualByComparingTo("0");
    }

    @Test
    void br07_homeDefense() {
        assertThat(Economy.homeDefense(240)).isEqualTo(6);
        assertThat(Economy.homeDefense(241)).isEqualTo(7);
        assertThat(Economy.homeDefense(40)).isEqualTo(1);
        assertThat(Economy.homeDefense(41)).isEqualTo(2);
    }

    @Test
    void br08_ordersForLostShipsAndPlanetsAreSkipped() {
        orders.addFlight(gameNumber, "Alpha", 1, 9, 15, 4);
        orders.saveProduction(gameNumber, "Alpha", 9, Production.of(0, 100, 0, 0, 0, 0, 0, 0));
        orders.submit(gameNumber, "Alpha");
        // Before the evaluation, Earth's fleet shrinks and Barnard's Arrow goes to Bravo.
        sql("UPDATE fleet SET fighters = 3, transporters = 0 WHERE turn_id = ? AND destination_planet = 1",
                turn(0).getId());
        sql("UPDATE planet_turn_state SET owner_empire_id = ? WHERE turn_id = ? AND planet_number = 9",
                empire(2).getId(), turn(0).getId());
        noFleetsAt(9);

        passDeadline();

        assertThat(planet(1, 9).getFuelPlants()).isEqualTo(3);
        assertThat(news(1, NewsCategory.SHORTAGE)).isEmpty();
        assertThat(fleets.findByTurnAndOwner(turn(1), empire(1)).stream().mapToInt(Fleet::getFighters).sum())
                .as("only the 3 FI left could fly").isEqualTo(3);
    }

    @Test
    void br09_prNeverDecreases() {
        passDeadline();
        for (PlanetTurnState planet : planetStates.findByTurnOrderByPlanetNumber(turn(1))) {
            PlanetTurnState before = planet(0, planet.getPlanetNumber());
            assertThat(planet.getProductionRate()).isGreaterThanOrEqualTo(before.getProductionRate());
            assertThat(planet.getGipHighWater()).isGreaterThanOrEqualTo(before.getGipHighWater());
        }
    }

    @Test
    void rulebookExamples() {
        assertThat(Economy.output(30, new BigDecimal("0.816"))).isEqualTo(24);
        assertThat(Economy.output(16, new BigDecimal("1.166"))).isEqualTo(18);
        assertThat(Economy.output(10, new BigDecimal("0.7"))).isEqualTo(7);
        assertThat(Economy.stockAfterOutput(155, 16, new BigDecimal("1.166"))).as("storage of 16 FP = 160").isEqualTo(160);
    }

    // --- Trigger (UC-020 BR-05, BR-07) ------------------------------------------------------

    @Test
    void trigger_notBeforeTheDeadline() {
        assertThat(evaluation.startDue()).isEmpty();
        assertThat(turn(1).getStatus()).isEqualTo(TurnStatus.OPEN);
    }

    @Test
    void trigger_earlyStartOnceAllOrdersAreIn() {
        sql("UPDATE game SET early_evaluation = TRUE WHERE id = ?", game().getId());
        PLAYERS.forEach(name -> orders.submit(gameNumber, name));
        sql("UPDATE order_sheet SET submitted_at = ?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(61));

        assertThat(evaluation.startDue()).containsExactly(new Result.Evaluated(1, false));
    }

    @Test
    void trigger_evaluateNowOnThePage() {
        PLAYERS.forEach(name -> orders.submit(gameNumber, name));
        openTurnPage();

        test($(Button.class).withText("Evaluate now").single()).click();
        assertThat($(Dialog.class).single().getElement().getTextRecursively())
                .contains("All empires have submitted their orders.");
        test($(Button.class).withClassName("turn-evaluate-confirm").single()).click();

        assertThat(turn(1).getStatus()).isEqualTo(TurnStatus.EVALUATED);
        assertThat($(H1.class).single().getText()).isEqualTo("Turn 2");
    }

    @Test
    void trigger_noEvaluateNowWhileOrdersAreMissing() {
        orders.submit(gameNumber, "Alpha");
        openTurnPage();
        assertThat($(Button.class).withText("Evaluate now").exists()).isFalse();
    }

    // --- Helpers ----------------------------------------------------------------------------

    private List<Result> passDeadline() {
        return passDeadline(1);
    }

    private List<Result> passDeadline(int turnNumber) {
        sql("UPDATE game_turn SET deadline = ? WHERE id = ?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1),
                turn(turnNumber).getId());
        return evaluation.startDue();
    }

    private void openTurnPage() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/turn");
        assertThat(getCurrentView()).isInstanceOf(TurnManagementView.class);
    }

    private void sql(String statement, Object... args) {
        jdbc.update(statement, args);
    }

    private void noFleetsAt(int planet) {
        sql("DELETE FROM fleet WHERE turn_id = ? AND destination_planet = ?", turn(0).getId(), planet);
    }

    private void declare(int from, int to, int value) {
        sql("UPDATE political_relation SET declared_value = ? WHERE turn_id = ? AND from_empire_id = ? AND to_empire_id = ?",
                value, turn(0).getId(), empire(from).getId(), empire(to).getId());
    }

    private int pp(int player) {
        return empireStates.findByEmpireAndTurn(empire(player), turn(1)).orElseThrow().getPoliticalPoints();
    }

    /** Alpha's FI and TR in orbit at a planet. */
    private int[] orbit(int turnNumber, int planet) {
        return transaction.execute(status -> fleets.findByTurnAndDestinationPlanetAndTurnsRemaining(turn(turnNumber), planet, 0)
                .stream().filter(f -> f.getOwner() != null && f.getOwner().getPlayerNumber() == 1).findFirst()
                .map(f -> new int[] {f.getFighters(), f.getTransporters()}).orElse(new int[] {0, 0}));
    }

    private int distance(int from, int to) {
        return distances.findByKeyFromPlanetOrderByKeyToPlanet(from).stream().filter(d -> d.getToPlanet() == to)
                .findFirst().orElseThrow().getDistance();
    }

    private long vote(String type) {
        return jdbc.queryForObject("SELECT id FROM vote WHERE game_id = ? AND vote_type = ?", Long.class,
                game().getId(), type);
    }

    private List<String> news(int turnNumber, NewsCategory category) {
        GameTurn turn = turn(turnNumber);
        return transaction.execute(status -> news.findAll().stream()
                .filter(n -> n.getTurn().getId().equals(turn.getId()) && n.getCategory() == category)
                .sorted(java.util.Comparator.comparing(NewsItem::getId)).map(NewsItem::getBody).toList());
    }

    private PlanetTurnState planet(int turnNumber, int planet) {
        return transaction.execute(status -> {
            PlanetTurnState state = planetStates.findByTurnAndPlanetNumber(turn(turnNumber), planet).orElseThrow();
            if (state.getOwner() != null) {
                state.getOwner().getPlayerNumber(); // load before the session closes
            }
            return state;
        });
    }

    private Game game() {
        return transaction.execute(status -> {
            Game game = games.findByGameNumber(gameNumber).orElseThrow();
            if (game.getWinner() != null) {
                game.getWinner().getPlayerNumber();
            }
            return game;
        });
    }

    private Empire empire(int player) {
        return empires.findByGameAndPlayerNumber(game(), player).orElseThrow();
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
