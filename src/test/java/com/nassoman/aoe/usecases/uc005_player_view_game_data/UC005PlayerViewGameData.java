package com.nassoman.aoe.usecases.uc005_player_view_game_data;

import com.nassoman.aoe.dashboard.DashboardGame;
import com.nassoman.aoe.dashboard.DashboardService;
import com.nassoman.aoe.dashboard.PlayerDashboard;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.report.TurnReportView;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import com.nassoman.aoe.repository.report.GnpEntryRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.nassoman.aoe.waitinglist.WaitingListView;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.router.HasErrorParameter;
import com.vaadin.flow.router.RouterLink;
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
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-005: Player Views Their Games (spec/use-cases/use-case-005-player-view-game-data.md).
 * <p>
 * Every player wishes for a different home planet, so Alpha is player 1 in every game.
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC005PlayerViewGameData extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired DashboardService service;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired GameRepository games;
    @Autowired GameTurnRepository turns;
    @Autowired EmpireRepository empires;
    @Autowired OrderSheetRepository orderSheets;
    @Autowired GnpEntryRepository gnp;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    AppUser hydra;
    Instant deadline;
    int gameNumber;

    @BeforeEach
    void setUp() {
        cleanUp();
        hydra = users.save(account("Hydra"));
        users.save(account("Medusa"));
        PLAYERS.forEach(name -> users.save(account(name)));
        deadline = Instant.now().plus(7, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
        gameNumber = startGame("Dawn", deadline);
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("order_sheet", "gnp_entry", "news_item", "vote", "fleet", "political_relation",
                "empire_turn_state", "planet_turn_state", "game_turn", "empire", "game", "home_planet_preference",
                "waiting_list_entry", "password_reset", "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_steps1and2_oneRowPerGame() {
        DashboardGame row = service.gamesOf("Alpha").getFirst();

        assertThat(row.gameNumber()).isEqualTo(gameNumber);
        assertThat(row.name()).isEqualTo("Dawn");
        assertThat(row.rulerName()).isEqualTo("Ruler 1");
        assertThat(row.playerNumber()).isEqualTo(1);
        assertThat(row.gameStatus()).isEqualTo(GameStatus.ACTIVE);
        assertThat(row.currentTurn()).isEqualTo(1);
        assertThat(row.turnOpen()).isTrue();
        assertThat(row.deadline()).isEqualTo(deadline);
        assertThat(row.orders()).as("no order sheet yet").isNull();
        GameTurn turn0 = turns.findByGameAndTurnNumber(game(gameNumber), 0).orElseThrow();
        assertThat(row.gnpPosition()).isEqualTo(gnp.findByTurnAndEmpire(turn0, alphaIn(gameNumber)).orElseThrow().getGnpPosition());
    }

    @Test
    void mainFlow_step2_shownOnTheStartPage() {
        openStartPage();

        String card = cardText();
        assertThat(card).contains("Game " + gameNumber + ": Dawn", "Ruler 1 · Player 1", "Running", "Turn", "Deadline",
                "None yet", "GNP position");
    }

    @Test
    void mainFlow_step2_orderSheetStatus() {
        orderSheet(OrderSheetStatus.DRAFT);
        assertThat(service.gamesOf("Alpha").getFirst().orders()).isEqualTo(OrderSheetStatus.DRAFT);

        openStartPage();
        assertThat(cardText()).contains("Draft");
    }

    @Test
    void mainFlow_step3_runningGamesByDeadlineThenEndedGames() {
        int sooner = startGame("Soon", deadline.minus(3, ChronoUnit.DAYS));
        int ended = startGame("Over", deadline.minus(5, ChronoUnit.DAYS));
        change(game(ended), g -> g.setStatus(GameStatus.ENDED));

        assertThat(service.gamesOf("Alpha")).extracting(DashboardGame::gameNumber).containsExactly(sooner, gameNumber, ended);
        DashboardGame over = service.gamesOf("Alpha").getLast();
        assertThat(over.deadline()).as("an ended game has no deadline").isNull();
        assertThat(over.ordersDue()).isFalse();
    }

    @Test
    void mainFlow_step4_waitingListEntries() {
        waitingList.join("Alpha", WaitingListType.STANDBY, List.of());
        waitingList.join("Bravo", WaitingListType.STANDBY, List.of());
        waitingList.join("Alpha", WaitingListType.NEW_GAME, List.of(3));

        openStartPage();

        assertThat(paragraphs()).contains("New game: you are number 1 of 1.", "Stand-by: you are number 1 of 2.");
        assertThat($(RouterLink.class).withText("Manage waiting lists").single().getHref()).isEqualTo("waiting-list");
    }

    @Test
    void mainFlow_step4_noWaitingSectionWithoutEntries() {
        openStartPage();

        assertThat($(RouterLink.class).withText("Manage waiting lists").exists()).isFalse();
    }

    @Test
    void mainFlow_steps5and6_cardOpensTheLatestReport() {
        openStartPage();

        RouterLink card = $(RouterLink.class).withClassName("dashboard-game").single();
        assertThat(card.getHref()).isEqualTo("games/" + gameNumber + "/report");
        UI.getCurrent().navigate(card.getHref());

        assertThat(getCurrentView()).isInstanceOf(TurnReportView.class);
        assertThat($(H1.class).single().getText()).isEqualTo("Ruler 1, turn 0");
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    @WithMockUser(username = "Medusa", roles = "USER")
    void af1_noGamesYet() {
        openStartPage();

        Paragraph empty = $(Paragraph.class).withClassName("dashboard-empty").single();
        assertThat(empty.getElement().getTextRecursively()).startsWith(Texts.t(PlayerDashboard.NO_GAMES));
        RouterLink link = $(RouterLink.class).withText("Join a waiting list").single();
        UI.getCurrent().navigate(link.getHref());
        assertThat(getCurrentView()).isInstanceOf(WaitingListView.class);
    }

    @Test
    @WithMockUser(username = "Medusa", roles = "USER")
    void af2_foreignGameIsNotFound() {
        assertThat(notFound("games/" + gameNumber + "/report")).isTrue();
    }

    @Test
    void af3_unknownGameIsNotFound() {
        assertThat(notFound("games/999/report")).isTrue();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_onlyGamesWithAnOwnEmpire() {
        assertThat(service.gamesOf("Medusa")).isEmpty();
        assertThat(service.gamesOf("Hydra")).as("the game master holds no empire").isEmpty();
        assertThat(service.gamesOf("Bravo")).singleElement()
                .satisfies(row -> assertThat(row.playerNumber()).isEqualTo(2))
                .satisfies(row -> assertThat(row.rulerName()).isEqualTo("Ruler 2"));
    }

    @Test
    void br01_gamesInSetupAreNotShown() {
        PLAYERS.forEach(name -> waitingList.join(name, WaitingListType.NEW_GAME, List.of()));
        gameCreation.createGame("Later", hydra.getId());

        assertThat(service.gamesOf("Alpha")).extracting(DashboardGame::gameNumber).containsExactly(gameNumber);
    }

    @Test
    void br02_resignedSeatStaysReadOnly() {
        change(alphaIn(gameNumber), e -> e.setStatus(EmpireStatus.RESIGNED));

        DashboardGame row = service.gamesOf("Alpha").getFirst();
        assertThat(row.playing()).isFalse();
        assertThat(row.ordersDue()).isFalse();

        openStartPage();
        assertThat(cardText()).contains("Resigned").doesNotContain("Orders", "Deadline");
        UI.getCurrent().navigate($(RouterLink.class).withClassName("dashboard-game").single().getHref());
        assertThat(getCurrentView()).as("the reports stay readable").isInstanceOf(TurnReportView.class);
    }

    @Test
    void br02_leftSeatsComeAfterRunningGames() {
        int later = startGame("Later", deadline.plus(3, ChronoUnit.DAYS));
        change(alphaIn(gameNumber), e -> e.setStatus(EmpireStatus.ELIMINATED));

        assertThat(service.gamesOf("Alpha")).extracting(DashboardGame::gameNumber).containsExactly(later, gameNumber);
        assertThat(PlayerDashboard.statusLabel(service.gamesOf("Alpha").getLast())).isEqualTo("Eliminated");
    }

    @Test
    void br03_gamesWithoutSubmittedOrdersAreHighlighted() {
        openStartPage();
        RouterLink card = $(RouterLink.class).withClassName("dashboard-game").single();
        assertThat(card.hasClassName("orders-due")).isTrue();
        assertThat(cardText()).contains(Texts.t(PlayerDashboard.ORDERS_DUE));

        orderSheet(OrderSheetStatus.SUBMITTED);
        openStartPage();
        card = $(RouterLink.class).withClassName("dashboard-game").single();
        assertThat(card.hasClassName("orders-due")).isFalse();
        assertThat(cardText()).contains("Submitted").doesNotContain(Texts.t(PlayerDashboard.ORDERS_DUE));
    }

    @Test
    void br03_noLongerDueAfterTheDeadline() {
        GameTurn turn = turns.findByGameAndTurnNumber(game(gameNumber), 1).orElseThrow();
        turn.setDeadline(Instant.now().minusSeconds(60));
        turns.save(turn);

        DashboardGame row = service.gamesOf("Alpha").getFirst();
        assertThat(row.ordersDue()).isFalse();
        openStartPage();
        assertThat(cardText()).contains("Being evaluated").doesNotContain(Texts.t(PlayerDashboard.ORDERS_DUE));
    }

    @Test
    void br03_draftOrdersAreStillDue() {
        orderSheet(OrderSheetStatus.DRAFT);

        assertThat(service.gamesOf("Alpha").getFirst().ordersDue()).isTrue();
    }

    @Test
    void br04_plannedGameLengthIsNeverShown() {
        change(game(gameNumber), g -> g.setPlannedTurnCount(27));

        assertThat(Arrays.stream(DashboardGame.class.getRecordComponents()).map(c -> c.getName().toLowerCase()))
                .noneMatch(name -> name.contains("planned") || name.contains("length"));
        openStartPage();
        String shown = cardText().replace(BrowserTime.format(deadline), "").replace("Game " + gameNumber, "");
        assertThat(shown).doesNotContain("27", "length");
    }

    // --- Helpers ----------------------------------------------------------------------------

    private int startGame(String name, Instant turnDeadline) {
        for (int i = 0; i < PLAYERS.size(); i++) {
            waitingList.join(PLAYERS.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        int number = ((CreateGameResult.Created) gameCreation.createGame(name, hydra.getId())).gameNumber();
        List<Long> seats = setup.candidates(number).stream().map(SetupCandidate::entryId).toList();
        setup.start(number, "Hydra", seats, turnDeadline, NeutralStrategies.DEFAULT, List.of());
        return number;
    }

    private void openStartPage() {
        navigate(WaitingListView.class); // leave the start page built before the test data
        navigate(StartView.class);
    }

    private String cardText() {
        return $(RouterLink.class).withClassName("dashboard-game").single().getElement().getTextRecursively();
    }

    private List<String> paragraphs() {
        return $(Paragraph.class).all().stream().map(Paragraph::getText).toList();
    }

    private boolean notFound(String path) {
        UI.getCurrent().navigate(path);
        return getCurrentView() instanceof HasErrorParameter<?>;
    }

    private Game game(int number) {
        return games.findByGameNumber(number).orElseThrow();
    }

    private Empire alphaIn(int number) {
        return empires.findByGameAndPlayerNumber(game(number), 1).orElseThrow();
    }

    private void orderSheet(OrderSheetStatus status) {
        OrderSheet sheet = new OrderSheet();
        sheet.setEmpire(alphaIn(gameNumber));
        sheet.setTurn(turns.findByGameAndTurnNumber(game(gameNumber), 1).orElseThrow());
        sheet.setStatus(status);
        sheet.setSubmittedAt(status == OrderSheetStatus.SUBMITTED ? Instant.now() : null);
        orderSheets.save(sheet);
    }

    private void change(Game game, Consumer<Game> change) {
        change.accept(game);
        games.save(game);
    }

    private void change(Empire empire, Consumer<Empire> change) {
        change.accept(empire);
        empires.save(empire);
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
