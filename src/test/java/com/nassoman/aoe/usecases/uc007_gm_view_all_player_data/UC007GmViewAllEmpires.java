package com.nassoman.aoe.usecases.uc007_gm_view_all_player_data;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.EmpireStanding;
import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameEmpiresService;
import com.nassoman.aoe.games.GameEndService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.GmEmpireView;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetState;
import com.nassoman.aoe.report.TurnReport;
import com.nassoman.aoe.report.TurnReportService;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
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
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-007: Game Master Views All Empires of a Game
 * (spec/use-cases/use-case-007-gm-view-all-player-data.md).
 * <p>
 * Hydra runs game "Dawn"; Alpha … Hotel are players 1 … 8. In turn 1 Alpha sent press signed
 * "The Watcher" and an anonymous message to Bravo; turn 1 is evaluated, so turn 2 is open.
 */
@SpringBootTest
@WithMockUser(username = "Hydra", roles = "USER")
class UC007GmViewAllEmpires extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");
    static final String PRESS = "The stars are restless.";

    @Autowired GameEmpiresService empires;
    @Autowired TurnReportService reports;
    @Autowired OrderSheetService orders;
    @Autowired GameEndService ending;
    @Autowired TurnEvaluationService evaluation;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired GameRepository games;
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
        orders.savePress(gameNumber, "Alpha", PRESS, "The Watcher");
        orders.sendMessage(gameNumber, "Alpha", 2, "Watch your back.", false, false);
        orders.submit(gameNumber, "Alpha");
        passDeadline();
        evaluation.startDue();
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

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_steps1_2_oneRowPerEmpireWithWhatOnlyTheGmSees() {
        orders.saveRelation(gameNumber, "Alpha", 3, 2); // a draft for turn 2
        orders.submit(gameNumber, "Bravo");

        Map<Integer, EmpireStanding> rows = empires.standings(gameNumber, "Hydra").orElseThrow();

        assertThat(rows).hasSize(8);
        EmpireStanding alpha = rows.get(1);
        assertThat(alpha.email()).isEqualTo("alpha@example.org");
        assertThat(alpha.empireName()).isNotBlank();
        assertThat(alpha.sheetStatus()).isEqualTo(OrderSheetStatus.DRAFT);
        assertThat(alpha.planets()).isEqualTo(sql1("SELECT COUNT(*) FROM planet_turn_state p JOIN game_turn t ON t.id = p.turn_id "
                + "WHERE t.game_id = ? AND t.turn_number = 1 AND p.owner_empire_id = ?", game().getId(), empireId(1)));
        assertThat(alpha.gnpPosition()).isBetween(1, 8);
        assertThat(rows.get(2).sheetStatus()).isEqualTo(OrderSheetStatus.SUBMITTED);
        assertThat(rows.get(2).submittedAt()).isNotNull();
        assertThat(rows.get(3).sheetStatus()).as("nothing entered").isNull();

        openGamePage();
        Grid<?> grid = $(Grid.class).withClassName("game-seats").single();
        assertThat(grid.getColumns().stream().map(c -> c.getHeaderText()).toList()).containsSubsequence(
                "No.", "Ruler", "Empire", "Home planet", "Player", "Email", "Status", "Missed turns", "Orders", "Planets", "GNP");
        assertThat(test(grid).getCellText(0, 5)).isEqualTo("alpha@example.org");
        assertThat(test(grid).getCellText(0, 8)).isEqualTo("Draft");
        assertThat(test(grid).getCellText(1, 8)).startsWith("Submitted ");
        assertThat(test(grid).getCellText(2, 8)).isEqualTo("—");
    }

    @Test
    void mainFlow_steps3_4_theEmpiresReportWithATurnSelector() {
        openGamePage();
        Grid<?> grid = $(Grid.class).withClassName("game-seats").single();
        RouterLink link = (RouterLink) test(grid).getCellComponent(1, 1);
        assertThat(link.getText()).isEqualTo(ruler(2));
        UI.getCurrent().navigate(link.getHref()); // a click on the link

        assertThat(getCurrentView()).isInstanceOf(GmEmpireView.class);
        assertThat(text()).contains(ruler(2), "Bravo", "bravo@example.org", "Player 2");
        @SuppressWarnings("unchecked")
        Select<Integer> turn = $(Select.class).withClassName("turn-report-select").single();
        assertThat(turn.getValue()).isEqualTo(1);
        assertThat(turn.getListDataView().getItems().toList()).containsExactly(1, 0);
        assertThat($(TabSheet.class).single().getElement().getTextRecursively()).contains("Overview", "Planets", "GNP", "Orders");

        UI.getCurrent().navigate("games/" + gameNumber + "/admin/empires/2/0");
        @SuppressWarnings("unchecked")
        Select<Integer> earlier = $(Select.class).withClassName("turn-report-select").single();
        assertThat(earlier.getValue()).isEqualTo(0);
    }

    @Test
    void mainFlow_step5_theCurrentSheetReadOnly_andTheEarlierOnes() {
        orders.saveRelation(gameNumber, "Alpha", 3, 2);

        OrderSheetState current = orders.stateForGameMaster(gameNumber, "Hydra", 1, null).orElseThrow();
        assertThat(current.turnNumber()).isEqualTo(2);
        assertThat(current.status()).as("BR-02: drafts too").isEqualTo(OrderSheetStatus.DRAFT);
        assertThat(current.editable()).isFalse();
        assertThat(current.diplomacy()).anySatisfy(d -> assertThat(d.ordered()).isEqualTo(2));
        OrderSheetState earlier = orders.stateForGameMaster(gameNumber, "Hydra", 1, 1).orElseThrow();
        assertThat(earlier.status()).isEqualTo(OrderSheetStatus.PROCESSED);
        assertThat(earlier.press().body()).isEqualTo(PRESS);
        assertThat(orders.orderTurns(gameNumber)).containsExactly(2, 1);

        openEmpire(1);
        assertThat(ordersTab()).contains("Draft, not submitted.", "PV 1 → 2");
        @SuppressWarnings("unchecked")
        Select<Integer> turn = $(Select.class).withClassName("gm-orders-select").single();
        test(turn).selectItem("Turn 1");
        assertThat(ordersTab()).contains("and evaluated.", "signed The Watcher", PRESS, "To 2 Ruler 2, unsigned",
                "Watch your back.");
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    @WithMockUser(username = "Alpha", roles = "USER")
    void af1_br01_aPlayerHasNoAccess() {
        openEmpireAs(2);
        assertThat(note()).isEqualTo(Texts.t(GmEmpireView.NO_PERMISSION));
        assertThat(text()).doesNotContain("bravo@example.org");
        assertThat(empires.standings(gameNumber, "Alpha")).isEmpty();
        assertThat(reports.reportForGameMaster(gameNumber, "Alpha", 2, null)).isEmpty();
        assertThat(orders.stateForGameMaster(gameNumber, "Alpha", 2, null)).isEmpty();
    }

    @Test
    @WithMockUser(username = "Root", roles = "ADMIN")
    void af1_br01_theAdminSeesNoContactDetails() {
        users.save(admin("Root"));
        openEmpireAs(2);
        assertThat(note()).isEqualTo(Texts.t(GmEmpireView.NO_PERMISSION));

        openGamePage();
        Grid<?> grid = $(Grid.class).withClassName("game-seats").single();
        assertThat(grid.getColumns().stream().map(c -> c.getHeaderText()).toList()).doesNotContain("Email", "Orders");
        assertThat(grid.getColumns().get(1).getHeaderText()).isEqualTo("Ruler");
        assertThat(test(grid).getCellText(0, 1)).as("plain text, no link").isNotBlank();
    }

    @Test
    void af2_anUnknownGame() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/999/admin/empires/1");
        assertThat(note()).isEqualTo(Texts.t(GmEmpireView.NOT_FOUND));
    }

    @Test
    void af3_aVacantSeatWithoutPlayer_offeredToStandBy() {
        sql("UPDATE empire SET status = 'VACANT', user_id = NULL WHERE id = ?", empireId(8));

        assertThat(empires.standings(gameNumber, "Hydra").orElseThrow().get(8).email()).isNull();
        openGamePage();
        Grid<?> grid = $(Grid.class).withClassName("game-seats").single();
        int actions = grid.getColumns().size() - 1;
        assertThat(test(grid).getCellComponent(7, actions).getElement().getTextRecursively())
                .isEqualTo("Offer to stand-by" + "Give to bot"); // UC-034 AF-1
        assertThat(test(grid).getCellText(7, 5)).as("no email").isEqualTo("—");
        openEmpire(8);
        assertThat(text()).contains("Vacant seat");
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br02_nothingCanBeEdited() {
        orders.saveRelation(gameNumber, "Alpha", 3, 2);
        openEmpire(1);

        assertThat($(IntegerField.class).exists()).isFalse();
        assertThat($(TextField.class).exists()).isFalse();
        assertThat($(TextArea.class).exists()).isFalse();
        assertThat($(Button.class).withText("Submit orders").exists()).isFalse();
        assertThat($(Button.class).withText("Edit").exists()).isFalse();
    }

    @Test
    void br03_endedGamesStayViewable_gamesInSetUpHaveNothing() {
        ending.end(gameNumber, "Hydra", GameEndService.Choice.CANCEL, "Done.");

        assertThat(empires.standings(gameNumber, "Hydra")).isPresent();
        openEmpire(2);
        assertThat($(Select.class).withClassName("turn-report-select").exists()).isTrue();

        sql("UPDATE game SET status = 'SETUP' WHERE id = ?", game().getId());
        assertThat(empires.standings(gameNumber, "Hydra")).isEmpty();
        assertThat(reports.reportForGameMaster(gameNumber, "Hydra", 2, null)).isEmpty();
    }

    @Test
    void br04_theGmSeesWhoWrotePressAndSentHiddenMessages() {
        TurnReport bravo = reports.reportForGameMaster(gameNumber, "Hydra", 2, 1).orElseThrow();
        String alpha = ruler(1) + " (Alpha)";
        assertThat(bravo.news()).anySatisfy(n -> {
            assertThat(n.body()).isEqualTo(PRESS);
            assertThat(n.source()).isEqualTo("The Watcher");
            assertThat(n.author()).isEqualTo(alpha);
        });
        assertThat(bravo.messages()).singleElement().satisfies(m -> {
            assertThat(m.sender()).isNotEqualTo(alpha);
            assertThat(m.realSender()).isEqualTo(alpha);
        });

        TurnReport players = reports.report(gameNumber, "Bravo", 1).orElseThrow();
        assertThat(players.news()).allSatisfy(n -> assertThat(n.author()).isNull());
        assertThat(players.messages()).allSatisfy(m -> assertThat(m.realSender()).isNull());

        openEmpire(2);
        assertThat(tab("Intelligence")).contains("Sent by " + alpha);
        assertThat(tab("Galactic Media")).contains("Written by " + alpha);
    }

    // --- Helpers ----------------------------------------------------------------------------

    private int tabIndex(String label) {
        TabSheet tabs = $(TabSheet.class).single();
        for (int i = 0; ; i++) {
            if (tabs.getTabAt(i).getLabel().equals(label)) {
                return i;
            }
        }
    }

    private String ordersTab() {
        return tab("Orders");
    }

    private String tab(String label) {
        TabSheet tabs = $(TabSheet.class).single();
        int index = tabIndex(label);
        tabs.setSelectedIndex(index);
        return tabs.getComponent(tabs.getTabAt(index)).getElement().getTextRecursively();
    }

    private String note() {
        return $(Paragraph.class).withClassName("game-read-only-note").first().getText();
    }

    private String ruler(int player) {
        return jdbc.queryForObject("SELECT s.ruler_name FROM empire_turn_state s JOIN game_turn t ON t.id = s.turn_id "
                + "WHERE t.game_id = ? AND t.turn_number = 1 AND s.empire_id = ?", String.class, game().getId(), empireId(player));
    }

    private void openGamePage() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/admin");
        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);
    }

    private void openEmpire(int player) {
        openEmpireAs(player);
        assertThat(getCurrentView()).isInstanceOf(GmEmpireView.class);
    }

    private void openEmpireAs(int player) {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/admin/empires/" + player);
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

    private void sql(String statement, Object... args) {
        jdbc.update(statement, args);
    }

    private int sql1(String query, Object... args) {
        return jdbc.queryForObject(query, Integer.class, args);
    }

    private Game game() {
        return games.findByGameNumber(gameNumber).orElseThrow();
    }

    private AppUser admin(String username) {
        AppUser user = account(username);
        user.setRole(Role.ADMIN);
        return user;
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
