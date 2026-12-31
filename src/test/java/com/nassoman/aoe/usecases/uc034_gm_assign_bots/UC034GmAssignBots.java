package com.nassoman.aoe.usecases.uc034_gm_assign_bots;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.bots.BotRunner;
import com.nassoman.aoe.bots.BotTurn;
import com.nassoman.aoe.bots.BotType;
import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.EmpireSummary;
import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameEndService;
import com.nassoman.aoe.games.GameSettings;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.GameSetupView;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.games.StartGameResult;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.Production;
import com.nassoman.aoe.orders.ProductionItem;
import com.nassoman.aoe.report.TurnReport;
import com.nassoman.aoe.report.TurnReportService;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.seats.SeatResult;
import com.nassoman.aoe.seats.SeatService;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.select.Select;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-034: Game Master Assigns Bots to Seats (spec/use-cases/use-case-034-gm-assign-bots.md).
 * <p>
 * Hydra runs the game. Alpha … Echo wait for a new game with home planet wishes 1 … 5; Xray
 * waits on the stand-by list. Besides the real bot types there is a probe type, PROBE, whose
 * behaviour each test sets.
 */
@SpringBootTest(properties = "aoe.bots.time-limit=PT3S")
@WithMockUser(username = "Hydra", roles = "USER")
@ExtendWith(OutputCaptureExtension.class)
class UC034GmAssignBots extends SpringBrowserlessTest {

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo");

    /** What the probe bot does in its turn; set per test. */
    static volatile Consumer<BotTurn> probe = turn -> { };
    static final List<BotTurn> probed = new CopyOnWriteArrayList<>();

    @TestConfiguration
    static class Configuration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }

        @Bean
        BotType probeBot() {
            return new BotType() {
                @Override
                public String key() {
                    return "PROBE";
                }

                @Override
                public String label() {
                    return "Probe";
                }

                @Override
                public String description() {
                    return "Does what the test says.";
                }

                @Override
                public void play(BotTurn turn) {
                    probed.add(turn);
                    probe.accept(turn);
                }
            };
        }
    }

    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired SeatService seats;
    @Autowired OrderSheetService orders;
    @Autowired TurnReportService reports;
    @Autowired TurnEvaluationService evaluation;
    @Autowired GameEndService ending;
    @Autowired BotRunner runner;
    @Autowired RecordingMailer mailer;
    @Autowired GameRepository games;
    @Autowired GameTurnRepository turns;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    int gameNumber;

    @BeforeEach
    void setUp() {
        cleanUp();
        probe = turn -> { };
        probed.clear();
        AppUser hydra = users.save(account("Hydra"));
        for (int i = 0; i < PLAYERS.size(); i++) {
            users.save(account(PLAYERS.get(i)));
            waitingList.join(PLAYERS.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        users.save(account("Xray"));
        waitingList.join("Xray", WaitingListType.STANDBY, List.of());
        gameNumber = ((CreateGameResult.Created) gameCreation.createGame("Dawn", hydra.getId())).gameNumber();
        mailer.reset();
    }

    @AfterEach
    void cleanUp() {
        runner.awaitIdle();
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

    // --- Main flow ----------------------------------------------------------------------------

    @Test
    void mainFlow_steps1to4_theGmFillsTheFreeSeatsWithBotsAndStarts() {
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);
        assertThat(paragraphs()).contains("3 more players are needed before the game can start.", Texts.t(GameSetupView.BOTS_INTRO));
        Button start = $(Button.class).withText("Start game").single();
        assertThat(start.isEnabled()).isFalse();

        Button add = $(Button.class).withText("Add bot").single();
        test(add).click();
        assertThat(paragraphs()).contains("6 of 8 seats chosen: 5 players and 1 bot. Choose exactly 8.");
        test(add).click();
        test(add).click();
        assertThat(paragraphs()).contains("8 of 8 seats chosen: 5 players and 3 bots."); // step 2
        assertThat(add.isEnabled()).isFalse();
        assertThat(start.isEnabled()).isTrue();
        List<Select<String>> types = botSelects();
        assertThat(types).extracting(Select::getLabel).containsExactly("Bot 1", "Bot 2", "Bot 3");
        assertThat(types.getFirst().getValue()).isEqualTo("BALANCED");
        assertThat(types.getFirst().getHelperText()).startsWith("Builds a strong economy");
        types.get(1).setValue("CONQUEROR");

        test(start).click(); // step 3
        runner.awaitIdle();

        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);
        // Step 4: the players get their wishes; the bots the home planets left, without accounts.
        assertThat(jdbc.queryForList("SELECT player_number || ':' || COALESCE(bot_type, '-') || ':' "
                + "|| COALESCE(CAST(user_id AS VARCHAR), '-') FROM empire WHERE game_id = ? ORDER BY player_number",
                String.class, game().getId()))
                .hasSize(8).filteredOn(row -> !row.endsWith(":-")).hasSize(5).allMatch(row -> row.contains(":-:"));
        assertThat(jdbc.queryForList("SELECT bot_type FROM empire WHERE game_id = ? AND bot_type IS NOT NULL "
                + "ORDER BY player_number", String.class, game().getId()))
                .containsExactlyInAnyOrder("BALANCED", "CONQUEROR", "BALANCED");
        assertThat(sql1("SELECT COUNT(*) FROM empire WHERE game_id = ? AND bot_type IS NOT NULL AND player_number <= 5",
                game().getId())).as("players 1 … 5 got their wishes").isZero();
        // Steps 5–6: the bots have given their orders for turn 1 already.
        assertThat(sheetStatuses(1)).containsExactly("SUBMITTED", "SUBMITTED", "SUBMITTED");
        assertThat(test(seatGrid()).getCellText(5, PLAYER)).startsWith("Bot · ");
    }

    @Test
    void mainFlow_steps5to7_eightBotsPlayAGameWithoutPeople(CapturedOutput output) {
        start(List.of(), List.of("BALANCED", "CONQUEROR", "BUILDER", "BALANCED", "CONQUEROR", "BUILDER", "BALANCED",
                "CONQUEROR"));
        for (int turn = 1; turn <= 6; turn++) {
            assertThat(sheetStatuses(turn)).as("turn " + turn).hasSize(8).containsOnly("SUBMITTED");
            evaluate(); // step 7: evaluated like everyone's orders
        }
        assertThat(rulers(1)).as("BR-03: renamed in the first turn").noneMatch(r -> r.startsWith("Ruler "));
        assertThat(sql1("SELECT COUNT(*) FROM flight_order")).as("BR-04: they attack").isPositive();
        assertThat(neutralPlanets(6)).as("BR-04: they take neutral planets").isLessThan(24);
        assertThat(sql1("SELECT MIN(political_points) FROM empire_turn_state")).as("never bankrupt").isNotNegative();
        assertThat(jdbc.queryForList("SELECT LOWER(body) FROM news_item", String.class))
                .as("BR-05, BR-09").noneMatch(body -> body.contains("bot"));
        assertThat(mailer.sent()).as("BR-12").isEmpty();
        assertThat(output.getAll()).doesNotContain("could not finish").doesNotContain("failed in turn");
    }

    @Test
    void mainFlow_steps5to6_aBotSeesWhatItsPlayerSeesAndItsOrdersAreCheckedLikeAPlayers() {
        List<OrderResult> results = new ArrayList<>();
        probe = turn -> {
            results.add(turn.flight(17, 1, 1, 0)); // a planet it does not own
            results.add(turn.production(turn.sheet().production().getFirst().number(),
                    Production.NONE.with(ProductionItem.FP, 1)));
        };
        start(PLAYERS, List.of("PROBE", "PROBE", "PROBE"));

        assertThat(probed).hasSize(3);
        BotTurn turn = probed.getFirst();
        TurnReport report = turn.report();
        assertThat(report.turnNumber()).isZero();
        assertThat(turn.sheet().playerNumber()).isEqualTo(report.playerNumber());
        assertThat(report.planets()).as("BR-02: its own planets only").hasSize(2)
                .allMatch(p -> p.owner().equals(report.rulerName()));
        assertThat(report).isEqualTo(reportAsGm(report.playerNumber())
                .map(r -> new TurnReport(r.gameNumber(), r.gameName(), r.turnNumber(), r.turns(), r.participating(),
                        r.playerNumber(), r.rulerName(), r.empireName(), r.nextDeadline(), r.relations(), r.planets(), r.gnp(),
                        r.fleets(), r.cargo(), r.status(), r.combats(), r.allies(), r.spyReports(), r.messages(),
                        r.news().stream().map(n -> new TurnReport.News(n.source(), n.body())).toList(), r.neutralStrategy()))
                .orElseThrow());
        assertThat(results.getFirst()).as("BR-03: rejected as for a player").isEqualTo(new OrderResult.Rejected(
                "You have no ships in orbit at planet 17."));
        assertThat(results.get(1)).isInstanceOf(OrderResult.Saved.class);
        assertThat(sql1("SELECT COUNT(*) FROM production_order")).isEqualTo(3);
    }

    // --- Alternative flows ----------------------------------------------------------------------

    @Test
    void af1_theGmGivesAVacantSeatToABot_andTheOpenOfferIsWithdrawn() {
        start(List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo"), List.of("BALANCED", "BALANCED", "BALANCED"));
        seats.leave(gameNumber, "Alpha");
        assertThat(seat(1).offeredTo()).isEqualTo("Xray");
        mailer.reset();
        openGamePage();
        test(action(0, "Give to bot")).click();
        Dialog dialog = $(Dialog.class).single(); // 1.
        assertThat(dialog.getHeaderTitle()).isEqualTo("Give seat 1 to a bot");
        assertThat(dialog.getElement().getTextRecursively()).contains("The offer to Xray is withdrawn.");
        $(Select.class).withClassName("bot-seat-type").single().setValue("BUILDER"); // 2.
        test($(Button.class).withClassName("bot-seat-confirm").single()).click();
        runner.awaitIdle();

        assertThat(lastNotification()).isEqualTo("The seat is now played by a bot (Builder).");
        assertThat(seat(1).status()).isEqualTo(com.nassoman.aoe.model.game.EmpireStatus.ACTIVE); // 3.
        assertThat(seat(1).bot()).isEqualTo("BUILDER");
        assertThat(seat(1).offeredTo()).isNull();
        assertThat(mailer.sent()).singleElement().satisfies(m -> {
            assertThat(m.to()).isEqualTo("xray@example.org");
            assertThat(m.subject()).contains("is no longer offered to you");
        });
        assertThat(news()).contains("A new ruler has taken over the empire of Ruler 1."); // 4.
        assertThat(sheetStatus(1)).isEqualTo("SUBMITTED"); // 5.
        openGamePage();
        assertThat(test(seatGrid()).getCellText(0, PLAYER)).isEqualTo("Bot · Builder");
        assertThat(test(seatGrid()).getCellText(0, STATUS)).isEqualTo("Active");
    }

    @Test
    void af2_theGmReplacesAPlayerWhoMissedTwoTurnsWithABot() {
        start(PLAYERS, List.of("BALANCED", "BALANCED", "BALANCED"));
        orders.saveRelation(gameNumber, "Alpha", 2, 2); // a draft of the open turn
        jdbc.update("UPDATE empire SET consecutive_nmr = 2 WHERE game_id = ? AND player_number = 1", game().getId());
        assertThat(seats.replaceWithBot(gameNumber, "Hydra", 2, "BALANCED")).as("not removable")
                .isEqualTo(new SeatResult.Rejected("Only players who missed 2 turns in a row, or whose account is disabled, "
                        + "can be removed."));
        mailer.reset();
        openGamePage();
        test(action(0, "Replace with bot")).click(); // 1.
        assertThat($(Dialog.class).single().getHeaderTitle()).isEqualTo("Replace Alpha with a bot?");
        test($(Button.class).withClassName("bot-seat-confirm").single()).click(); // 2.
        runner.awaitIdle();

        assertThat(jdbc.queryForObject("SELECT reason FROM seat_departure", String.class)).isEqualTo("REMOVED"); // 3.
        assertThat(news()).contains("Ruler 1 has been removed after 2 turns without orders. A new ruler has taken over the empire.");
        assertThat(seat(1).bot()).isEqualTo("BALANCED");
        assertThat(seat(1).missedTurns()).isZero();
        assertThat(mailer.sent()).as("not offered to Xray").isEmpty();
        assertThat(sql1("SELECT COUNT(*) FROM relation_order r JOIN order_sheet s ON s.id = r.order_sheet_id "
                + "JOIN empire e ON e.id = s.empire_id WHERE e.player_number = 1"))
                .as("Alpha's draft is gone").isZero();
        assertThat(sheetStatus(1)).isEqualTo("SUBMITTED");
    }

    @Test
    void af3_theGmRemovesABot_andTheSeatIsOfferedToAStandbyPlayer() {
        start(PLAYERS, List.of("BALANCED", "BALANCED", "BALANCED"));
        int bot = botPlayers().getFirst();
        assertThat(sheetStatus(bot)).isEqualTo("SUBMITTED");
        openGamePage();
        test(action(bot - 1, "Remove bot")).click();
        test($(ConfirmDialog.class).single()).confirm();

        assertThat(lastNotification()).isEqualTo("The bot has left. The seat is offered to the first stand-by player.");
        assertThat(seat(bot).status()).isEqualTo(com.nassoman.aoe.model.game.EmpireStatus.VACANT);
        assertThat(seat(bot).bot()).isNull();
        assertThat(seat(bot).offeredTo()).isEqualTo("Xray");
        assertThat(sheetStatus(bot)).as("the bot's orders are dropped").isNull();
        assertThat(news()).anyMatch(n -> n.endsWith("has left the game. The empire waits for a new ruler."));
    }

    @Test
    void af4_theGmChangesTheBotType_andTheNewTypeGivesTheOrdersAgain() {
        probe = turn -> turn.production(turn.sheet().production().getFirst().number(), Production.NONE.with(ProductionItem.FP, 7));
        start(PLAYERS, List.of("BALANCED", "BALANCED", "BALANCED"));
        int bot = botPlayers().getFirst();
        assertThat(sql1("SELECT COUNT(*) FROM production_order p JOIN order_sheet s ON s.id = p.order_sheet_id "
                + "JOIN empire e ON e.id = s.empire_id WHERE e.player_number = ? AND p.fuel_plants = 7", bot)).isZero();
        openGamePage();
        test(action(bot - 1, "Change bot type")).click();
        Select<String> type = $(Select.class).withClassName("bot-seat-type").single();
        assertThat(type.getValue()).as("the current type").isEqualTo("BALANCED");
        type.setValue("PROBE");
        test($(Button.class).withClassName("bot-seat-confirm").single()).click();
        runner.awaitIdle();

        assertThat(seat(bot).bot()).isEqualTo("PROBE");
        assertThat(sheetStatus(bot)).isEqualTo("SUBMITTED");
        assertThat(jdbc.queryForList("SELECT p.fuel_plants FROM production_order p JOIN order_sheet s ON s.id = p.order_sheet_id "
                + "JOIN empire e ON e.id = s.empire_id WHERE e.player_number = ? AND e.game_id = ?", Integer.class, bot,
                game().getId())).as("only the probe's orders").containsExactly(7);
    }

    @Test
    void af5_nothingChangesWhileTheTurnIsBeingEvaluated() {
        start(PLAYERS, List.of("BALANCED", "BALANCED", "BALANCED"));
        int bot = botPlayers().getFirst();
        seats.leave(gameNumber, "Alpha");
        jdbc.update("UPDATE empire SET consecutive_nmr = 2 WHERE game_id = ? AND player_number = 2", game().getId());
        jdbc.update("UPDATE game_turn SET status = 'EVALUATING' WHERE game_id = ? AND status = 'OPEN'", game().getId());
        SeatResult evaluating = new SeatResult.Rejected("The turn is being evaluated. Try again in a moment.");

        assertThat(seats.giveToBot(gameNumber, "Hydra", 1, "BALANCED")).isEqualTo(evaluating);
        assertThat(seats.replaceWithBot(gameNumber, "Hydra", 2, "BALANCED")).isEqualTo(evaluating);
        assertThat(seats.removeBot(gameNumber, "Hydra", bot)).isEqualTo(evaluating);
        assertThat(seats.changeBotType(gameNumber, "Hydra", bot, "BUILDER")).isEqualTo(evaluating);
        assertThat(seat(1).bot()).isNull();
        assertThat(seat(bot).bot()).isEqualTo("BALANCED");
    }

    @Test
    void af6_aFailingBot_submitsWhatItSaved_andTheGmIsTold(CapturedOutput output) {
        probe = turn -> {
            turn.production(turn.sheet().production().getFirst().number(), Production.NONE.with(ProductionItem.FP, 2));
            throw new IllegalStateException("the probe broke");
        };
        start(PLAYERS, List.of("PROBE", "BALANCED", "BALANCED"));
        int bot = jdbc.queryForObject("SELECT player_number FROM empire WHERE bot_type = 'PROBE'", Integer.class);

        assertThat(sheetStatus(bot)).as("1. what it saved counts").isEqualTo("SUBMITTED");
        assertThat(sql1("SELECT COUNT(*) FROM production_order p JOIN order_sheet s ON s.id = p.order_sheet_id "
                + "JOIN empire e ON e.id = s.empire_id WHERE e.player_number = ? AND p.fuel_plants = 2", bot)).isEqualTo(1);
        assertThat(output.getAll()).contains("failed in turn 1: the probe broke"); // 2.
        assertThat(mailer.sent()).singleElement().satisfies(m -> {
            assertThat(m.to()).isEqualTo("hydra@example.org");
            assertThat(m.subject()).isEqualTo("Ashes of Empire: a bot in game " + gameNumber + " could not finish its orders");
            assertThat(m.body()).contains("(player " + bot + ")", "for turn 1: the probe broke.",
                    "The orders it had saved so far were submitted.", "/games/" + gameNumber + "/admin");
        });

        mailer.reset();
        probe = turn -> {
            while (true) {
                turn.checkTime(); // BR-10: one that never ends runs out of time
                Thread.onSpinWait();
            }
        };
        evaluate(); // 3. it tries again next turn
        assertThat(sheetStatus(bot)).as("nothing saved").isNull();
        assertThat(mailer.sent()).filteredOn(m -> m.to().equals("hydra@example.org")).singleElement()
                .satisfies(m -> assertThat(m.body()).contains("it took longer than 3 seconds.", "It has no orders this turn."));
        evaluate();
        assertThat(sql1("SELECT consecutive_nmr FROM empire WHERE game_id = ? AND player_number = ?", game().getId(), bot))
                .as("BR-06: a failure is never a missed turn").isZero();
    }

    @Test
    void af7_anEliminatedBotGivesNoMoreOrders() {
        start(PLAYERS, List.of("PROBE", "PROBE", "PROBE"));
        int bot = botPlayers().getFirst();
        jdbc.update("UPDATE empire SET status = 'ELIMINATED' WHERE game_id = ? AND player_number = ?", game().getId(), bot);
        probed.clear();
        evaluate();

        assertThat(probed).hasSize(2).noneMatch(t -> t.report().playerNumber() == bot);
        assertThat(sheetStatus(bot)).isNull();
    }

    // --- Business rules ---------------------------------------------------------------------------

    @Test
    void br01_playersAndBotsMakeExactlyEightSeats() {
        StartGameResult.Invalid tooFew = (StartGameResult.Invalid) start(PLAYERS, List.of("BALANCED", "BALANCED"));
        assertThat(tooFew.errors()).containsValue("Choose exactly 8 seats: players and bots.");
        assertThat(start(PLAYERS, List.of("BALANCED", "BALANCED", "BALANCED", "BALANCED")))
                .isInstanceOf(StartGameResult.Invalid.class);
        assertThat(start(List.of("Alpha"), java.util.Collections.nCopies(7, "BUILDER")))
                .isInstanceOf(StartGameResult.Started.class);
        assertThat(sql1("SELECT COUNT(*) FROM empire WHERE bot_type = 'BUILDER'")).isEqualTo(7);
    }

    @Test
    @WithMockUser(username = "Alpha", roles = "USER")
    void br05_playersNeverLearnWhichEmpiresAreBots() {
        start(PLAYERS, List.of("BALANCED", "CONQUEROR", "BUILDER"));
        evaluate();
        TurnReport report = reports.report(gameNumber, "Alpha", null).orElseThrow();
        assertThat(report.toString().toLowerCase()).doesNotContain("bot");
        assertThat(reportAsGm(botPlayers().getFirst()).orElseThrow().relations()).isNotEmpty();
        assertThat(seats.giveToBot(gameNumber, "Alpha", 1, "BALANCED")).as("BR-11").isEqualTo(new SeatResult.NotFound());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void br05_theAdminSeesTheBotsReadOnly() {
        start(PLAYERS, List.of("BALANCED", "BALANCED", "BALANCED"));
        openGamePage();
        assertThat(test(seatGrid()).getCellText(botPlayers().getFirst() - 1, 3)).as("the admin's Player column")
                .isEqualTo("Bot · Balanced");
        assertThat(seats.removeBot(gameNumber, "admin", botPlayers().getFirst())).as("BR-11").isEqualTo(new SeatResult.NotFound());
    }

    @Test
    void br06_botsAreRankedButGetNoHallOfFameEntry() {
        start(PLAYERS, List.of("BALANCED", "BALANCED", "BALANCED"));
        evaluate();
        ending.end(gameNumber, "Hydra", GameEndService.Choice.WITH_RESULT, "Test over.");

        assertThat(sql1("SELECT COUNT(*) FROM hall_of_fame_entry")).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT end_message FROM game WHERE id = ?", String.class, game().getId()))
                .isNotNull();
        assertThat(sql1("SELECT COUNT(*) FROM gnp_entry g JOIN empire e ON e.id = g.empire_id WHERE e.bot_type IS NOT NULL "
                + "AND g.turn_id = (SELECT MAX(id) FROM game_turn WHERE status = 'EVALUATED')")).as("ranked").isEqualTo(3);
    }

    @Test
    void br04_aBotBuildsThePduMissingUpToHomeDefenceFirst_soThatAConquestDoesNotRevolt() {
        start(PLAYERS, List.of("BALANCED", "CONQUEROR", "BUILDER"));
        int bot = jdbc.queryForObject("SELECT player_number FROM empire WHERE game_id = ? AND bot_type = 'CONQUEROR'",
                Integer.class, game().getId());
        // Two planets just conquered by the bot, without PDU: a small one (one PDU is most of its
        // workforce) and one whose HD costs more than 40 % of its workforce.
        List<Integer> planets = jdbc.queryForList("SELECT planet_number FROM planet_turn_state WHERE turn_id = "
                + "(SELECT id FROM game_turn WHERE game_id = ? AND turn_number = 0) AND owner_empire_id IS NULL "
                + "AND (workforce BETWEEN 15 AND 39 OR (home_defense * 15 > workforce * 0.4 AND workforce > 40)) "
                + "ORDER BY workforce", Integer.class, game().getId());
        int small = planets.getFirst();
        int large = planets.getLast();
        jdbc.update("UPDATE planet_turn_state SET owner_empire_id = (SELECT id FROM empire WHERE game_id = ? AND player_number = ?), "
                + "pdu = 0, morale = 50, neutral_strategy = NULL WHERE turn_id = (SELECT id FROM game_turn WHERE game_id = ? "
                + "AND turn_number = 0) AND planet_number IN (?, ?)", game().getId(), bot, game().getId(), small, large);
        jdbc.update("DELETE FROM order_sheet WHERE empire_id IN (SELECT id FROM empire WHERE bot_type IS NOT NULL)");
        jdbc.update("DELETE FROM rename_order");
        runner.playAfterCommit(gameNumber);
        runner.awaitIdle();

        for (int planet : List.of(small, large)) {
            int hd = sql1("SELECT home_defense FROM planet_turn_state WHERE planet_number = ? AND turn_id = "
                    + "(SELECT id FROM game_turn WHERE game_id = ? AND turn_number = 0)", planet, game().getId());
            assertThat(sql1("SELECT p.pdu FROM production_order p JOIN order_sheet s ON s.id = p.order_sheet_id "
                    + "JOIN empire e ON e.id = s.empire_id WHERE e.game_id = ? AND e.player_number = ? AND p.planet_number = ?",
                    game().getId(), bot, planet)).as("planet " + planet + ": at least HD").isGreaterThanOrEqualTo(hd);
        }
    }

    @Test
    void br08_theSameReportGivesTheSameOrders() {
        start(PLAYERS, List.of("BALANCED", "CONQUEROR", "BUILDER"));
        List<String> first = botOrders();
        jdbc.update("DELETE FROM order_sheet WHERE empire_id IN (SELECT id FROM empire WHERE bot_type IS NOT NULL)");
        jdbc.update("DELETE FROM rename_order");
        runner.playAfterCommit(gameNumber);
        runner.awaitIdle();

        assertThat(botOrders()).isEqualTo(first).isNotEmpty();
    }

    @Test
    void br12_botsGetNoMails_andNeverCountMissedTurns() {
        start(PLAYERS, List.of("BALANCED", "BALANCED", "BALANCED"));
        jdbc.update("DELETE FROM order_sheet WHERE empire_id IN (SELECT id FROM empire WHERE bot_type IS NOT NULL)");
        probe = turn -> { };
        for (int turn = 1; turn <= 2; turn++) {
            jdbc.update("UPDATE empire SET bot_type = 'PROBE' WHERE bot_type IS NOT NULL");
            jdbc.update("DELETE FROM order_sheet WHERE empire_id IN (SELECT id FROM empire WHERE bot_type IS NOT NULL)");
            PLAYERS.forEach(player -> orders.submit(gameNumber, player));
            evaluate();
        }
        assertThat(sql1("SELECT MAX(consecutive_nmr) FROM empire WHERE bot_type IS NOT NULL")).isZero();
        assertThat(mailer.sent()).extracting(RecordingMailer.Mail::to)
                .as("reports for the players only; no missed-turn notice for bots")
                .allMatch(to -> PLAYERS.stream().anyMatch(p -> to.equals(p.toLowerCase() + "@example.org")));
    }

    // --- Helpers ------------------------------------------------------------------------------

    static final int PLAYER = 4;
    static final int STATUS = 6;
    static final int ACTIONS = 11;

    private void openGamePage() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/admin");
        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);
    }

    @SuppressWarnings("unchecked")
    private Grid<EmpireSummary> seatGrid() {
        return $(Grid.class).withClassName("game-seats").single();
    }

    private Button action(int row, String text) {
        return test(seatGrid()).getCellComponent(row, ACTIONS).getChildren().map(Button.class::cast)
                .filter(b -> b.getText().equals(text)).findFirst().orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private List<Select<String>> botSelects() {
        return $(Select.class).withClassName("setup-bot-type").all().stream().map(s -> (Select<String>) s).toList();
    }

    private List<String> paragraphs() {
        return $(Paragraph.class).all().stream().map(Paragraph::getText).toList();
    }

    private String lastNotification() {
        return $(com.vaadin.flow.component.notification.Notification.class).all().getLast().getElement()
                .getProperty("text");
    }

    private EmpireSummary seat(int player) {
        return setup.overview(gameNumber).orElseThrow().empires().get(player - 1);
    }

    private List<Integer> botPlayers() {
        return jdbc.queryForList("SELECT player_number FROM empire WHERE game_id = ? AND bot_type IS NOT NULL "
                + "ORDER BY player_number", Integer.class, game().getId());
    }

    private java.util.Optional<TurnReport> reportAsGm(int player) {
        return reports.reportForGameMaster(gameNumber, "Hydra", player, null);
    }

    /** The order sheet states of the bots in a turn. */
    private List<String> sheetStatuses(int turn) {
        return jdbc.queryForList("SELECT s.status FROM order_sheet s JOIN empire e ON e.id = s.empire_id JOIN game_turn t "
                + "ON t.id = s.turn_id WHERE e.bot_type IS NOT NULL AND t.turn_number = ? AND t.game_id = ? "
                + "ORDER BY e.player_number", String.class, turn, game().getId())
                .stream().map(st -> st.equals("PROCESSED") ? "SUBMITTED" : st).toList();
    }

    /** The order sheet status of one seat in the open turn; null without a sheet. */
    private String sheetStatus(int player) {
        List<String> found = jdbc.queryForList("SELECT s.status FROM order_sheet s JOIN empire e ON e.id = s.empire_id "
                + "JOIN game_turn t ON t.id = s.turn_id WHERE e.player_number = ? AND e.game_id = ? AND t.status = 'OPEN'",
                String.class, player, game().getId());
        return found.isEmpty() ? null : found.getFirst();
    }

    private List<String> botOrders() {
        List<String> rows = new ArrayList<>();
        rows.addAll(jdbc.queryForList("SELECT e.player_number || ' P' || p.planet_number || ':' || p.pdu || '/' || p.fuel_plants "
                + "|| '/' || p.ore_plants || '/' || p.rare_plants || '/' || p.fighter_yards || '/' || p.transporter_yards || '/' "
                + "|| p.fighters || '/' || p.transporters FROM production_order p JOIN order_sheet s ON s.id = p.order_sheet_id "
                + "JOIN empire e ON e.id = s.empire_id WHERE e.bot_type IS NOT NULL ORDER BY 1", String.class));
        rows.addAll(jdbc.queryForList("SELECT e.player_number || ' F' || f.origin_planet || '>' || f.destination_planet || ':' "
                + "|| f.fighters || '/' || f.transporters FROM flight_order f JOIN order_sheet s ON s.id = f.order_sheet_id "
                + "JOIN empire e ON e.id = s.empire_id WHERE e.bot_type IS NOT NULL ORDER BY 1", String.class));
        rows.addAll(jdbc.queryForList("SELECT e.player_number || ' R' || r.target_empire_id || ':' || r.new_value "
                + "FROM relation_order r JOIN order_sheet s ON s.id = r.order_sheet_id "
                + "JOIN empire e ON e.id = s.empire_id WHERE e.bot_type IS NOT NULL ORDER BY 1", String.class));
        return rows;
    }

    private List<String> rulers(int turn) {
        return jdbc.queryForList("SELECT s.ruler_name FROM empire_turn_state s JOIN game_turn t ON t.id = s.turn_id "
                + "WHERE t.turn_number = ? AND t.game_id = ?", String.class, turn, game().getId());
    }

    private int neutralPlanets(int turn) {
        return sql1("SELECT COUNT(*) FROM planet_turn_state p JOIN game_turn t ON t.id = p.turn_id WHERE t.turn_number = ? "
                + "AND t.game_id = ? AND p.owner_empire_id IS NULL", turn, game().getId());
    }

    private List<String> news() {
        return jdbc.queryForList("SELECT body FROM news_item ORDER BY id", String.class);
    }

    private StartGameResult start(List<String> players, List<String> bots) {
        List<Long> ids = setup.candidates(gameNumber).stream().filter(c -> players.contains(c.username()))
                .map(SetupCandidate::entryId).toList();
        StartGameResult result = setup.start(gameNumber, "Hydra", ids, Instant.now().plus(7, ChronoUnit.DAYS),
                NeutralStrategies.DEFAULT, List.of(), GameSettings.DEFAULT, bots);
        runner.awaitIdle();
        return result;
    }

    private void evaluate() {
        jdbc.update("UPDATE game_turn SET deadline = ? WHERE game_id = ? AND status = 'OPEN'",
                LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1), game().getId());
        evaluation.startDue();
        runner.awaitIdle();
    }

    private int sql1(String query, Object... args) {
        return jdbc.queryForObject(query, Integer.class, args);
    }

    private Game game() {
        return games.findByGameNumber(gameNumber).orElseThrow();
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
