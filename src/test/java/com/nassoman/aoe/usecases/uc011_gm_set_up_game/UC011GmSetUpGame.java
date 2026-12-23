package com.nassoman.aoe.usecases.uc011_gm_set_up_game;

import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.GameSetupView;
import com.nassoman.aoe.games.MyGamesView;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.games.StartGameResult;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.galaxy.PlanetTemplate;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.game.PoliticalRelation;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.vote.Vote;
import com.nassoman.aoe.model.vote.VoteStatus;
import com.nassoman.aoe.model.vote.VoteType;
import com.nassoman.aoe.model.waitinglist.WaitingListEntry;
import com.nassoman.aoe.model.waitinglist.WaitingListStatus;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.galaxy.PlanetTemplateRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.game.PoliticalRelationRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.vote.VoteRepository;
import com.nassoman.aoe.repository.waitinglist.WaitingListEntryRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.GameWishes;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.nassoman.aoe.games.GameSettings;
import com.nassoman.aoe.games.WishSummary;
import com.nassoman.aoe.games.StartGameResult.Field;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberFieldTester;
import com.vaadin.flow.component.datetimepicker.DateTimePicker;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.router.HasErrorParameter;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalTime;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static java.time.ZoneOffset.UTC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * UC-011: Game Master Sets Up a New Game (spec/use-cases/use-case-011-gm-set-up-game.md).
 */
@SpringBootTest
@WithMockUser(username = "Hydra", roles = "USER")
class UC011GmSetUpGame extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    /** Waiting players in join order; the game master Hydra waits too, after Delta. */
    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel", "India");

    @Autowired GameSetupService service;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired GameRepository games;
    @Autowired GameTurnRepository turns;
    @Autowired EmpireRepository empires;
    @Autowired EmpireTurnStateRepository empireStates;
    @Autowired PlanetTurnStateRepository planetStates;
    @Autowired PoliticalRelationRepository relations;
    @Autowired FleetRepository fleets;
    @Autowired VoteRepository votes;
    @Autowired NewsItemRepository news;
    @Autowired PlanetTemplateRepository planets;
    @Autowired WaitingListEntryRepository entries;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    int gameNumber;

    @BeforeEach
    void setUp() {
        cleanUp();
        users.save(account("boss", Role.ADMIN));
        AppUser hydra = users.save(account("Hydra", Role.USER));
        users.save(account("Medusa", Role.USER));
        PLAYERS.forEach(name -> users.save(account(name, Role.USER)));

        waitingList.join("Alpha", WaitingListType.NEW_GAME, List.of(3));
        waitingList.join("Bravo", WaitingListType.NEW_GAME, List.of(3, 5));
        waitingList.join("Charlie", WaitingListType.NEW_GAME, List.of());
        waitingList.join("Delta", WaitingListType.NEW_GAME, List.of(5, 1));
        waitingList.join("Hydra", WaitingListType.NEW_GAME, List.of(2));
        PLAYERS.subList(4, PLAYERS.size()).forEach(name -> waitingList.join(name, WaitingListType.NEW_GAME, List.of()));

        gameNumber = ((com.nassoman.aoe.games.CreateGameResult.Created)
                gameCreation.createGame("Dawn", hydra.getId())).gameNumber();
    }

    /** Everything a started game references, child tables first. */
    @AfterEach
    void cleanUp() {
        for (String table : List.of("gnp_entry", "news_item", "vote", "fleet", "political_relation", "empire_turn_state",
                "planet_turn_state", "game_turn", "empire", "game", "home_planet_preference", "waiting_list_entry",
                "password_reset", "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_setUpAndStartFromTheAdministrationPage() {
        navigate("games/" + gameNumber + "/admin", GameAdminView.class);
        assertThat(paragraphs()).contains("The game waits for its players. Fill it from the waiting list and start it.");
        assertThat($(Button.class).withText("Log out").exists()).as("UC-009 BR-03").isTrue();

        test($(Button.class).withText("Set up game").single()).click();
        assertThat(getCurrentView()).isInstanceOf(GameSetupView.class);
        assertThat($(Button.class).withText("Log out").exists()).as("UC-009 BR-03").isTrue();

        // 1.–2. The first eight, without the game master
        assertThat(selectedPlayers()).containsExactlyInAnyOrderElementsOf(PLAYERS.subList(0, 8));
        assertThat(paragraphs()).contains("8 of 8 players chosen.");

        // 3. Deadline (proposed a week ahead) and strategy (CLASSIC)
        assertThat($(DateTimePicker.class).single().getValue()).isAfter(LocalDateTime.now().plusDays(6));
        assertThat($(RadioButtonGroup.class).single().getValue()).isEqualTo(NeutralStrategies.DEFAULT);
        test($(Button.class).withText("Start game").single()).click();

        // 13. The game page
        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);
        Game game = game();
        assertThat(game.getStatus()).isEqualTo(GameStatus.ACTIVE);
        assertThat(empires.findByGameOrderByPlayerNumber(game)).hasSize(8);
        assertThat($(Grid.class).single().getListDataView().getItemCount()).isEqualTo(8);
    }

    @Test
    void mainFlow_step2_swapPlayers() {
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);
        @SuppressWarnings("unchecked") Grid<SetupCandidate> grid = $(Grid.class).single();

        test(grid).deselect(2); // Charlie
        assertThat(paragraphs()).contains("7 of 8 players chosen. Choose exactly 8.");
        assertThat($(Button.class).withText("Start game").single().isEnabled()).isFalse();
        test(grid).select(8);   // India
        test($(Button.class).withText("Start game").single()).click();

        assertThat(seatedPlayers()).contains("India").doesNotContain("Charlie");
        assertThat(entryOf("Charlie").getStatus()).isEqualTo(WaitingListStatus.WAITING);
        assertThat(entryOf("India").getStatus()).isEqualTo(WaitingListStatus.ASSIGNED);
    }

    @Test
    void mainFlow_step1_playersWithTheirGameWishes() {
        wish("Alpha", 7, true);
        wish("Bravo", null, false);

        assertThat(service.candidates(gameNumber)).extracting(SetupCandidate::wishes).startsWith(
                new GameWishes(7, true), new GameWishes(null, false), GameWishes.NONE);

        navigate("games/" + gameNumber + "/setup", GameSetupView.class);
        @SuppressWarnings("unchecked") Grid<SetupCandidate> grid = $(Grid.class).single();
        assertThat(grid.getColumns().getLast().getHeaderText()).isEqualTo("Game wishes");
        assertThat(List.of(0, 1, 2)).extracting(row -> test(grid).getCellText(row, 3))
                .containsExactly("7 days · early: yes", "early: no", "–");
    }

    @Test
    void mainFlow_step2_wishSummaryFollowsTheChosenPlayers() {
        wish("Alpha", 5, true);
        wish("Bravo", 14, true);
        wish("Charlie", 7, false);
        wish("India", 28, false);
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);
        assertThat(wishLines()).containsExactly("Wishes of the chosen players",
                "Days between turns: 5–14, median 7 (3 wishes)", "Early evaluation: 2 yes, 1 no, 5 no preference");

        @SuppressWarnings("unchecked") Grid<SetupCandidate> grid = $(Grid.class).single();
        test(grid).deselect(0); // Alpha
        test(grid).select(8);   // India

        assertThat(wishLines()).contains("Days between turns: 7–28, median 14 (3 wishes)",
                "Early evaluation: 1 yes, 2 no, 5 no preference");
    }

    @Test
    void mainFlow_step3_settingsProposedFromTheWishes() {
        wish("Alpha", 10, true);
        wish("Bravo", 14, true);
        wish("Charlie", null, false);
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);

        assertThat(intervalField().getValue()).as("median of 10 and 14").isEqualTo(12);
        assertThat(earlyBox().getValue()).as("2 yes, 1 no").isTrue();
        assertThat(deadlinePicker().getValue())
                .isEqualTo(LocalDateTime.of(LocalDate.now(UTC).plusDays(12), LocalTime.of(20, 0)));
    }

    @Test
    void mainFlow_step3_withoutWishesSevenDaysAndNoEarlyEvaluation() {
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);

        assertThat(intervalField().getValue()).isEqualTo(7);
        assertThat(earlyBox().getValue()).isFalse();
        assertThat(wishLines()).contains("Days between turns: no wishes", "Early evaluation: 0 yes, 0 no, 8 no preference");
        assertThat(deadlinePicker().getValue())
                .isEqualTo(LocalDateTime.of(LocalDate.now(UTC).plusDays(7), LocalTime.of(20, 0)));
    }

    @Test
    void mainFlow_step3_deadlineFollowsTheDaysUntilTheGameMasterSetsIt() {
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);

        new NumberFieldTester<>(intervalField()).setValue(14);
        assertThat(deadlinePicker().getValue().toLocalDate()).isEqualTo(LocalDate.now(UTC).plusDays(14));

        LocalDateTime own = LocalDateTime.of(LocalDate.now(UTC).plusDays(3), LocalTime.of(18, 0));
        test(deadlinePicker()).setValue(own);
        new NumberFieldTester<>(intervalField()).setValue(21);
        assertThat(deadlinePicker().getValue()).as("kept").isEqualTo(own);
    }

    @Test
    void mainFlow_step3_choicesOfTheGameMasterSurviveSwaps() {
        wish("India", 28, true);
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);
        new NumberFieldTester<>(intervalField()).setValue(10);

        @SuppressWarnings("unchecked") Grid<SetupCandidate> grid = $(Grid.class).single();
        test(grid).deselect(0);
        test(grid).select(8); // India: 28 days, yes

        assertThat(intervalField().getValue()).isEqualTo(10);
        assertThat(earlyBox().getValue()).as("not touched, so it follows").isTrue();
    }

    @Test
    void mainFlow_step5_settingsAreStoredWithTheGame() {
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);
        new NumberFieldTester<>(intervalField()).setValue(10);
        test(earlyBox()).click();
        test($(Button.class).withText("Start game").single()).click();

        Game game = game();
        assertThat(game.getTurnIntervalDays()).isEqualTo(10);
        assertThat(game.isEarlyEvaluation()).isTrue();
        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);
        assertThat($(DescriptionList.class).withClassName("game-facts").single().getElement().getTextRecursively())
                .contains("Days between turns10", "Early evaluationOn");
    }

    @Test
    void af2_daysBetweenTurnsFrom1To28() {
        assertThat(service.start(gameNumber, "Hydra", firstEight(), nextWeek(), NeutralStrategies.DEFAULT, List.of(),
                new GameSettings(0, false)))
                .isEqualTo(new StartGameResult.Invalid(Map.of(Field.TURN_INTERVAL, "Enter 1 to 28 days.")));
        assertThat(service.start(gameNumber, "Hydra", firstEight(), nextWeek(), NeutralStrategies.DEFAULT, List.of(),
                new GameSettings(29, false))).isInstanceOf(StartGameResult.Invalid.class);
        assertThat(game().getStatus()).isEqualTo(GameStatus.SETUP);

        navigate("games/" + gameNumber + "/setup", GameSetupView.class);
        new NumberFieldTester<>(intervalField()).clear();
        test($(Button.class).withText("Start game").single()).click();
        assertThat(intervalField().isInvalid()).isTrue();
        assertThat(intervalField().getErrorMessage()).isEqualTo("Enter 1 to 28 days.");
        assertThat(game().getStatus()).isEqualTo(GameStatus.SETUP);
    }

    @Test
    void br12_onlyTheChosenEightCountAndMissingWishesAreNoPreference() {
        WishSummary summary = WishSummary.of(List.of(new GameWishes(5, null), new GameWishes(10, true), GameWishes.NONE));

        assertThat(summary.median()).as("5 and 10, rounded down").isEqualTo(7);
        assertThat(summary.describeDays()).isEqualTo("Days between turns: 5–10, median 7 (2 wishes)");
        assertThat(summary.describeEarly()).isEqualTo("Early evaluation: 1 yes, 0 no, 2 no preference");
        assertThat(WishSummary.of(List.of(new GameWishes(7, null))).describeDays()).isEqualTo("Days between turns: 7 (1 wish)");

        wish("India", 1, false); // ninth, not chosen
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);
        assertThat(wishLines()).contains("Days between turns: no wishes");
    }

    @Test
    void br13_wishesAreOnlyAProposal() {
        assertThat(WishSummary.of(List.of(new GameWishes(null, true), new GameWishes(null, false))).proposal())
                .as("a tie proposes off").isEqualTo(new GameSettings(7, false));

        wish("Alpha", 3, true);
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());
        assertThat(game().getTurnIntervalDays()).as("the default of the plain start").isEqualTo(7);
        assertThat(game().isEarlyEvaluation()).isFalse();
    }

    @Test
    void mainFlow_step4_homePlanetsHonourPreferencesInListOrder() {
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        Map<String, Integer> seats = empires.findByGameOrderByPlayerNumber(game()).stream()
                .collect(Collectors.toMap(e -> username(e), Empire::getPlayerNumber));
        assertThat(seats.get("Alpha")).isEqualTo(3);
        assertThat(seats.get("Bravo")).as("3 is taken, so the second wish").isEqualTo(5);
        assertThat(seats.get("Delta")).as("5 is taken, so the second wish").isEqualTo(1);
        assertThat(new HashSet<>(seats.values())).as("everyone else by lot").containsExactlyInAnyOrder(1, 2, 3, 4, 5, 6, 7, 8);
    }

    @Test
    void mainFlow_steps5to7_gameAndTurns() {
        Instant deadline = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        assertThat(service.start(gameNumber, "Hydra", firstEight(), deadline, NeutralStrategies.DEFAULT, List.of()))
                .isInstanceOf(StartGameResult.Started.class);

        Game game = game();
        assertThat(game.getStatus()).isEqualTo(GameStatus.ACTIVE);
        assertThat(game.getCurrentTurnNumber()).isZero();
        assertThat(game.getStartedAt()).isNotNull();
        GameTurn turn0 = turns.findByGameAndTurnNumber(game, 0).orElseThrow();
        GameTurn turn1 = turns.findByGameAndTurnNumber(game, 1).orElseThrow();
        assertThat(turn0.getStatus()).isEqualTo(TurnStatus.EVALUATED);
        assertThat(turn0.getEvaluatedAt()).isNotNull();
        assertThat(turn1.getStatus()).isEqualTo(TurnStatus.OPEN);
        assertThat(turn1.getDeadline()).isEqualTo(deadline);
        assertThat(PLAYERS.subList(0, 8)).allSatisfy(name ->
                assertThat(entryOf(name).getStatus()).isEqualTo(WaitingListStatus.ASSIGNED));
        assertThat(entryOf("India").getStatus()).isEqualTo(WaitingListStatus.WAITING);
    }

    @Test
    void br11_seatedPlayersLeaveTheWaitingListAndMayJoinAgain() {
        int waitingBefore = waitingList.overview("India").waiting(WaitingListType.NEW_GAME);
        int indiaBefore = waitingList.overview("India").own(WaitingListType.NEW_GAME).orElseThrow().position();

        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        String seated = PLAYERS.getFirst();
        assertThat(waitingList.overview(seated).own(WaitingListType.NEW_GAME)).as("off the list").isEmpty();
        assertThat(waitingList.overview("India").waiting(WaitingListType.NEW_GAME)).isEqualTo(waitingBefore - 8);
        assertThat(waitingList.overview("India").own(WaitingListType.NEW_GAME).orElseThrow().position())
                .as("the others move up").isEqualTo(indiaBefore - 8);

        assertThat(waitingList.join(seated, WaitingListType.NEW_GAME, List.of())).as("may join again").isTrue();
        assertThat(waitingList.overview(seated).own(WaitingListType.NEW_GAME).orElseThrow().position())
                .as("at the end").isEqualTo(waitingBefore - 8 + 1);
        assertThat(waitingList.join(PLAYERS.get(1), WaitingListType.STANDBY, List.of())).isTrue();
    }

    @Test
    void mainFlow_step8_planetSnapshot() {
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        inTransaction(() -> {
            Game game = game();
            List<PlanetTurnState> states = planetStates.findByTurnOrderByPlanetNumber(turn0(game));
            Map<Integer, PlanetTemplate> templates = planets.findAllByOrderByPlanetNumber().stream()
                    .collect(Collectors.toMap(PlanetTemplate::getPlanetNumber, Function.identity()));
            assertThat(states).hasSize(40);
            for (PlanetTurnState state : states) {
                PlanetTemplate template = templates.get(state.getPlanetNumber());
                int number = state.getPlanetNumber();
                if (number <= 16) {
                    assertThat(state.getOwner().getPlayerNumber()).as("owner of " + number)
                            .isEqualTo(template.getInitialOwnerPlayerNumber());
                    assertThat(state.getNeutralStrategy()).isNull();
                } else {
                    assertThat(state.getOwner()).as("planet " + number + " is neutral").isNull();
                    assertThat(state.getNeutralStrategy()).isEqualTo("CLASSIC");
                }
                assertThat(state.getName()).isEqualTo(template.getDefaultName());
                assertThat(state.getWorkforce()).isEqualTo(template.getInitialWorkforce());
                assertThat(state.getProductionRate()).isEqualByComparingTo(template.getInitialProductionRate());
                assertThat(state.getPdu()).isEqualTo(template.getInitialPdu());
                assertThat(state.getGipHighWater()).isEqualTo(state.getGip());
                assertThat(state.getHomeDefense()).isEqualTo((template.getInitialWorkforce() - 1) / 40 + 1);
            }
            PlanetTurnState earth = states.getFirst();
            assertThat(earth.getGip()).as("datamodel example: 9 + 8 + 9").isEqualTo(26);
            assertThat(earth.getHomeDefense()).isEqualTo(6);
        });
    }

    @Test
    void mainFlow_step9_empireStates() {
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        inTransaction(() -> {
            List<EmpireTurnState> states = empireStates.findByTurn(turn0(game()));
            assertThat(states).hasSize(8).allSatisfy(state -> {
                int player = state.getEmpire().getPlayerNumber();
                assertThat(state.getHomePlanetNumber()).isEqualTo(player);
                assertThat(state.getPoliticalPoints()).isZero();
                assertThat(state.getFighterMorale()).isEqualTo(100);
                assertThat(state.getTransporterMorale()).isEqualTo(100);
                assertThat(state.getRulerName()).isEqualTo("Ruler " + player);
                assertThat(state.getEmpireName()).isEqualTo("Empire " + player);
            });
        });
    }

    @Test
    void mainFlow_step10_politicalRelations() {
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        inTransaction(() -> {
            List<PoliticalRelation> all = relations.findByTurn(turn0(game()));
            assertThat(all).hasSize(8 * 7).allSatisfy(relation -> {
                assertThat(relation.getDeclaredValue()).isEqualTo(1);
                assertThat(relation.getFromEmpire()).isNotEqualTo(relation.getToEmpire());
            });
        });
    }

    @Test
    void mainFlow_step11_initialFleetsInOrbit() {
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        inTransaction(() -> {
            Map<Integer, PlanetTemplate> withShips = planets.findAllByOrderByPlanetNumber().stream()
                    .filter(p -> p.getInitialFighters() + p.getInitialTransporters() > 0)
                    .collect(Collectors.toMap(PlanetTemplate::getPlanetNumber, Function.identity()));
            List<Fleet> all = fleets.findByTurn(turn0(game()));
            assertThat(all).hasSize(withShips.size()).allSatisfy(fleet -> {
                PlanetTemplate planet = withShips.get(fleet.getOriginPlanet());
                assertThat(fleet.getDestinationPlanet()).isEqualTo(fleet.getOriginPlanet());
                assertThat(fleet.getTurnsRemaining()).isZero();
                assertThat(fleet.getFighters()).isEqualTo(planet.getInitialFighters());
                assertThat(fleet.getTransporters()).isEqualTo(planet.getInitialTransporters());
                Integer owner = fleet.getOwner() == null ? null : fleet.getOwner().getPlayerNumber();
                assertThat(owner).isEqualTo(planet.getInitialOwnerPlayerNumber());
            });
        });
    }

    @Test
    void mainFlow_step12_gameLengthVoteAndGalacticMedia() {
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        inTransaction(() -> {
            Game game = game();
            assertThat(votes.findByGameAndStatus(game, VoteStatus.OPEN)).singleElement().satisfies(vote -> {
                assertThat(vote.getVoteType()).isEqualTo(VoteType.GAME_LENGTH);
                assertThat(vote.getMinValue()).isEqualTo(10);
                assertThat(vote.getMaxValue()).isEqualTo(30);
                assertThat(vote.getOpenedInTurn()).isZero();
            });
            NewsItem item = news.findByTurnOrderById(turn0(game)).getFirst();
            assertThat(item.getCategory()).isEqualTo(NewsCategory.VOTE);
            assertThat(item.getReviewStatus()).isEqualTo(ReviewStatus.PUBLISHED);
            assertThat(item.getBody()).contains("vote on the length of the game: 10 to 30 turns");
        });
    }

    @Test
    void mainFlow_randomStrategyDrawsPerPlanet() {
        start(firstEight(), NeutralStrategies.RANDOM, List.of());

        inTransaction(() -> {
            assertThat(game().getNeutralStrategy()).isEqualTo(NeutralStrategies.RANDOM);
            assertThat(planetStates.findByTurnAndOwnerIsNullOrderByPlanetNumber(turn0(game())))
                    .hasSize(24)
                    .extracting(PlanetTurnState::getNeutralStrategy)
                    .allMatch(key -> List.of("CLASSIC", "DEFENSIVE", "AGGRESSIVE", "CHAOTIC").contains(key));
        });
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_notEnoughPlayers() {
        waitingList.withdraw("India", WaitingListType.NEW_GAME);
        waitingList.withdraw("Hotel", WaitingListType.NEW_GAME);

        navigate("games/" + gameNumber + "/setup", GameSetupView.class);

        assertThat(paragraphs()).contains("1 more player is needed before the game can start.");
        assertThat($(Button.class).withText("Start game").single().isEnabled()).isFalse();
    }

    @Test
    void af2_deadlineInThePast() {
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);
        DateTimePicker deadline = $(DateTimePicker.class).single();
        deadline.setMin(null);
        deadline.setValue(LocalDateTime.now().minusHours(1));

        test($(Button.class).withText("Start game").single()).click();

        assertThat(deadline.isInvalid()).isTrue();
        assertThat(deadline.getErrorMessage()).isEqualTo("The deadline must be in the future.");
        assertThat(game().getStatus()).isEqualTo(GameStatus.SETUP);
    }

    @Test
    void af3_ruleQuestions() {
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);
        test($(TextArea.class).single()).setValue("Deadlines every Sunday?\n\nAllow express messages?");

        test($(Button.class).withText("Start game").single()).click();

        inTransaction(() -> {
            List<Vote> questions = votes.findByGameOrderByOpenedInTurn(game()).stream()
                    .filter(v -> v.getVoteType() == VoteType.RULE_QUESTION).toList();
            assertThat(questions).extracting(Vote::getQuestion)
                    .containsExactly("Deadlines every Sunday?", "Allow express messages?");
            assertThat(questions).allSatisfy(v -> {
                assertThat(v.getMinValue()).isZero();
                assertThat(v.getMaxValue()).isEqualTo(1);
            });
            assertThat(news.findByTurnOrderById(turn0(game())).getFirst().getBody()).contains("2 rule questions");
        });
    }

    @Test
    void af3_ruleQuestionTooLong() {
        StartGameResult result = service.start(gameNumber, "Hydra", firstEight(), nextWeek(),
                NeutralStrategies.DEFAULT, List.of("x".repeat(501)));

        assertThat(result).isInstanceOf(StartGameResult.Invalid.class);
        assertThat(game().getStatus()).isEqualTo(GameStatus.SETUP);
    }

    @Test
    void listChanged_playerWithdrewMeanwhile_nothingChanges() {
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);
        waitingList.withdraw("Bravo", WaitingListType.NEW_GAME);

        test($(Button.class).withText("Start game").single()).click();

        assertThat(game().getStatus()).isEqualTo(GameStatus.SETUP);
        assertThat(empires.count()).isZero();
        assertThat(turns.count()).isZero();
        assertThat(entryOf("Alpha").getStatus()).isEqualTo(WaitingListStatus.WAITING);
        assertThat(selectedPlayers()).as("fresh proposal").contains("India").doesNotContain("Bravo");
    }

    @Test
    void alreadyStarted_secondStartChangesNothing() {
        List<Long> chosen = firstEight(); // the same choice in two browser tabs
        start(chosen, NeutralStrategies.DEFAULT, List.of());

        assertThat(service.start(gameNumber, "Hydra", chosen, nextWeek(), NeutralStrategies.DEFAULT, List.of()))
                .isInstanceOf(StartGameResult.AlreadyStarted.class);
        assertThat(empires.count()).isEqualTo(8);
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_exactlyEightEmpires() {
        List<Long> seven = firstEight().subList(0, 7);

        assertThat(service.start(gameNumber, "Hydra", seven, nextWeek(), NeutralStrategies.DEFAULT, List.of()))
                .isInstanceOfSatisfying(StartGameResult.Invalid.class, invalid ->
                        assertThat(invalid.errors()).containsKey(StartGameResult.Field.PLAYERS));
        assertThat(empires.count()).isZero();
    }

    @Test
    void br02_gameKeepsTheNumberTheAdminGaveIt() {
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        assertThat(games.findByGameNumber(gameNumber)).isPresent();
        assertThat(games.count()).isEqualTo(1);
    }

    @Test
    void br03_br04_startingValues() {
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        inTransaction(() -> assertThat(planetStates.findByTurnOrderByPlanetNumber(turn0(game()))).allSatisfy(state -> {
            assertThat(List.of(state.getFuelPlants(), state.getOrePlants(), state.getRarePlants())).containsOnly(3);
            assertThat(List.of(state.getFuel(), state.getOre(), state.getRare())).containsOnly(30);
            assertThat(state.getFighterYards()).isEqualTo(6);
            assertThat(state.getTransporterYards()).isEqualTo(3);
            assertThat(state.getMorale()).isEqualTo(state.getPlanetNumber() <= 8 ? 150 : 100);
        }));
    }

    @Test
    void br05_noRelationsToNeutrals() {
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        assertThat(relations.count()).as("only between the eight empires").isEqualTo(56);
    }

    @Test
    void gamePage_showsTheOpenTurnAndTheLastEvaluatedOne() {
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        navigate("games/" + gameNumber + "/admin", GameAdminView.class);
        assertThat(getCurrentView().getElement().getTextRecursively()).contains("Turn1 open for orders · last evaluated: 0")
                .doesNotContain("Current turn");

        jdbc.update("UPDATE game_turn SET status = 'EVALUATING' WHERE turn_number = 1");
        navigate("games/" + gameNumber + "/admin", GameAdminView.class);
        assertThat(getCurrentView().getElement().getTextRecursively()).contains("Turn1 being evaluated · last evaluated: 0");
    }

    @Test
    void br06_gameMasterSeesWhoPlays() {
        start(firstEight(), NeutralStrategies.DEFAULT, List.of());

        navigate("games/" + gameNumber + "/admin", GameAdminView.class);

        @SuppressWarnings("unchecked") Grid<?> grid = $(Grid.class).single();
        List<String> shown = java.util.stream.IntStream.range(0, 8).mapToObj(row -> test(grid).getCellText(row, 4)).toList();
        assertThat(shown).containsExactlyInAnyOrderElementsOf(PLAYERS.subList(0, 8));
    }

    @Test
    void br07_gameMasterNeverGetsASeat() {
        assertThat(service.candidates(gameNumber)).extracting(SetupCandidate::username).doesNotContain("Hydra");

        Long hydraEntry = entryOf("Hydra").getId();
        List<Long> withHydra = new java.util.ArrayList<>(firstEight().subList(0, 7));
        withHydra.add(hydraEntry);
        assertThat(service.start(gameNumber, "Hydra", withHydra, nextWeek(), NeutralStrategies.DEFAULT, List.of()))
                .isInstanceOf(StartGameResult.ListChanged.class);

        start(firstEight(), NeutralStrategies.DEFAULT, List.of());
        assertThat(seatedPlayers()).doesNotContain("Hydra");
        assertThat(entryOf("Hydra").getStatus()).isEqualTo(WaitingListStatus.WAITING);
    }

    @Test
    @WithMockUser(username = "Medusa", roles = "USER")
    void br08_br09_otherUsersGetNotFound() {
        AppUser medusa = users.findByUsernameKey("medusa").orElseThrow();
        gameCreation.createGame("Medusa's own", medusa.getId());

        assertThat(notFound("games/" + gameNumber + "/admin")).isTrue();
        assertThat(notFound("games/" + gameNumber + "/setup")).isTrue();
        assertThat(notFound("games/999/admin")).as("unknown number looks the same").isTrue();
        assertThatThrownBy(() -> service.start(gameNumber, "Medusa", firstEight(), nextWeek(),
                NeutralStrategies.DEFAULT, List.of())).isInstanceOf(IllegalStateException.class);
        assertThat(game().getStatus()).isEqualTo(GameStatus.SETUP);
    }

    @Test
    @WithMockUser(username = "boss", roles = "ADMIN")
    void br09_adminSeesTheGameReadOnly() {
        navigate("games/" + gameNumber + "/admin", GameAdminView.class);
        assertThat(paragraphs()).contains("You see this game read-only. Only its game master can change it.");

        test($(Button.class).withText("Set up game").single()).click();

        assertThat(getCurrentView()).isInstanceOf(GameSetupView.class);
        assertThat($(Button.class).withText("Start game").exists()).isFalse();
        assertThat($(DateTimePicker.class).single().isReadOnly()).isTrue();
        assertThat($(RadioButtonGroup.class).single().isReadOnly()).isTrue();
        assertThat($(TextArea.class).single().isReadOnly()).isTrue();
        assertThat(intervalField().isReadOnly()).isTrue();
        assertThat(earlyBox().isReadOnly()).isTrue();
        assertThat($(Grid.class).single().getListDataView().getItemCount()).isEqualTo(8);
    }

    // --- My games as game master ------------------------------------------------------------

    @Test
    void myGames_listsTheGamesTheUserRuns() {
        // The start page was opened before setUp() created the game; leave it so it is built anew.
        navigate(MyGamesView.class);
        navigate(StartView.class);
        test($(Button.class).withText("My games as game master").single()).click();

        assertThat(getCurrentView()).isInstanceOf(MyGamesView.class);
        assertThat($(Grid.class).single().getListDataView().getItemCount()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = "Alpha", roles = "USER")
    void myGames_notOfferedToUsersWithoutGames() {
        navigate(StartView.class);

        assertThat($(Button.class).withText("My games as game master").exists()).isFalse();
        navigate(MyGamesView.class);
        assertThat($(Grid.class).single().getListDataView().getItemCount()).isZero();
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void start(List<Long> entryIds, String strategy, List<String> questions) {
        assertThat(service.start(gameNumber, "Hydra", entryIds, nextWeek(), strategy, questions))
                .isInstanceOf(StartGameResult.Started.class);
    }

    private void wish(String username, Integer days, Boolean early) {
        jdbc.update("UPDATE waiting_list_entry SET turn_interval_wish = ?, early_evaluation_wish = ? "
                + "WHERE user_id = (SELECT id FROM app_user WHERE username = ?)", days, early, username);
    }

    private List<String> wishLines() {
        return $(Div.class).withClassName("setup-wishes").single().getChildren()
                .map(c -> c.getElement().getText()).toList();
    }

    private IntegerField intervalField() {
        return $(IntegerField.class).withCaption("Days between turns").single();
    }

    private Checkbox earlyBox() {
        return $(Checkbox.class).withCaption("Evaluate early when all orders are in").single();
    }

    private DateTimePicker deadlinePicker() {
        return $(DateTimePicker.class).single();
    }

    private List<Long> firstEight() {
        return service.candidates(gameNumber).stream().limit(8).map(SetupCandidate::entryId).toList();
    }

    private static Instant nextWeek() {
        return Instant.now().plus(7, ChronoUnit.DAYS);
    }

    private Game game() {
        return games.findByGameNumber(gameNumber).orElseThrow();
    }

    private GameTurn turn0(Game game) {
        return turns.findByGameAndTurnNumber(game, 0).orElseThrow();
    }

    private WaitingListEntry entryOf(String username) {
        AppUser user = users.findByUsernameKey(AppUser.usernameKey(username)).orElseThrow();
        return entries.findAll().stream().filter(e -> e.getUser().getId().equals(user.getId())).findFirst().orElseThrow();
    }

    private String username(Empire empire) {
        return new TransactionTemplate(transactionManager).execute(s ->
                empires.findById(empire.getId()).orElseThrow().getUser().getUsername());
    }

    private List<String> seatedPlayers() {
        return empires.findAll().stream().map(this::username).toList();
    }

    @SuppressWarnings("unchecked")
    private List<String> selectedPlayers() {
        Grid<SetupCandidate> grid = $(Grid.class).single();
        return grid.getSelectedItems().stream().map(SetupCandidate::username).toList();
    }

    private List<String> paragraphs() {
        return $(Paragraph.class).all().stream().filter(Paragraph::isVisible).map(Paragraph::getText).toList();
    }

    private boolean notFound(String path) {
        UI.getCurrent().navigate(path);
        return getCurrentView() instanceof HasErrorParameter<?>;
    }

    private void inTransaction(Runnable check) {
        new TransactionTemplate(transactionManager).executeWithoutResult(s -> check.run());
    }

    private AppUser account(String username, Role role) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(username.toLowerCase() + "@example.org");
        user.setRole(role);
        user.setEnabled(true);
        user.setPasswordHash(passwordEncoder.encode("correct-horse-battery"));
        user.setCreatedAt(Instant.now());
        user.setEmailConfirmedAt(Instant.now());
        return user;
    }
}
