package com.nassoman.aoe.usecases.uc023_system_score_and_end_game;

import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.fame.FameEntry;
import com.nassoman.aoe.fame.FinalStandingsView;
import com.nassoman.aoe.fame.GameStandings;
import com.nassoman.aoe.fame.HallOfFameService;
import com.nassoman.aoe.fame.HallOfFameView;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameEndService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.EndReason;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.report.TurnReportView;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Paragraph;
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
import java.util.Comparator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-023 UI Surface: the Hall of Fame and the final standings page
 * (spec/use-cases/use-case-023-system-score-and-end-game.md). How a game ends and how the
 * entries are ranked is covered in UC021SystemEvaluateTurn and UC003GmEndGame.
 * <p>
 * Hydra runs game "Dawn"; Alpha … Hotel are players 1 … 8. Turn 1 is evaluated.
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC023HallOfFameAndStandings extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired HallOfFameService fame;
    @Autowired GameEndService ending;
    @Autowired TurnEvaluationService evaluation;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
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
        jdbc.update("UPDATE game_turn SET deadline = ? WHERE status = 'OPEN'", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1));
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

    // --- Hall of Fame -----------------------------------------------------------------------

    @Test
    void hallOfFame_emptyUntilAGameEndsWithAResult() {
        assertThat(fame.hallOfFame()).isEmpty();
        navigate(HallOfFameView.class);
        assertThat(text()).contains("No game has ended with a result yet.");
        assertThat($(Grid.class).exists()).isFalse();
    }

    @Test
    void hallOfFame_everyPlayerOfEveryEndedGame_bestGnpFirst() {
        endWithResult();

        List<FameEntry> entries = fame.hallOfFame();

        assertThat(entries).hasSize(8).extracting(FameEntry::username).containsExactlyInAnyOrderElementsOf(PLAYERS);
        assertThat(entries).isSortedAccordingTo(Comparator.comparing(FameEntry::finalGnp));
        assertThat(entries).filteredOn(FameEntry::winner).singleElement().satisfies(w -> {
            assertThat(w.finalRank()).isEqualTo(1);
            assertThat(w.victory()).isEqualTo(EndReason.GM_ABORT);
        });
        assertThat(entries).allSatisfy(e -> {
            assertThat(e.gameName()).isEqualTo("Dawn");
            assertThat(e.rulerName()).startsWith("Ruler ");
            assertThat(e.empireName()).isNotBlank();
        });

        navigate(HallOfFameView.class);
        Grid<?> grid = $(Grid.class).withClassName("fame-grid").single();
        assertThat(grid.getColumns().stream().map(c -> c.getHeaderText()).toList())
                .containsExactly("Player", "Final GNP", "Place", "Ruler", "Game", "Victory");
        assertThat(test(grid).size()).isEqualTo(8);
        assertThat(test(grid).getCellText(0, 0)).isEqualTo(entries.getFirst().username());
        RouterLink game = (RouterLink) test(grid).getCellComponent(0, 4);
        assertThat(game.getText()).isEqualTo("Game " + gameNumber + ": Dawn");
        assertThat(game.getHref()).isEqualTo("games/" + gameNumber + "/standings");
    }

    @Test
    void hallOfFame_aCancelledGameAddsNobody() {
        ending.end(gameNumber, "Hydra", GameEndService.Choice.CANCEL, "Not enough players.");
        assertThat(fame.hallOfFame()).isEmpty();
    }

    // --- Final standings --------------------------------------------------------------------

    @Test
    void standings_byFinalRank_withHowTheGameEnded() {
        endWithResult();

        GameStandings standings = fame.standings(gameNumber).orElseThrow();

        assertThat(standings.entries()).hasSize(8).extracting(FameEntry::finalRank).containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
        assertThat(standings.result()).startsWith("Ended by the game master. Winner: ");
        assertThat(standings.turns()).isEqualTo(1);
        assertThat(standings.endedAt()).isNotNull();

        UI.getCurrent().navigate("games/" + gameNumber + "/standings");
        assertThat(getCurrentView()).isInstanceOf(FinalStandingsView.class);
        assertThat(text()).contains("Game " + gameNumber + ": Dawn", "Final standings", "Ended by the game master", "1 turn");
        Grid<?> grid = $(Grid.class).withClassName("fame-grid").single();
        assertThat(grid.getColumns().stream().map(c -> c.getHeaderText()).toList())
                .containsExactly("Place", "Ruler", "Empire", "Player", "Final GNP", "Victory");
        assertThat(test(grid).getCellText(0, 0)).isEqualTo("1");
        assertThat(test(grid).getCellComponent(0, 5).getElement().getText()).isEqualTo("Winner (ended by the GM)");
        assertThat(test(grid).getCellComponent(1, 5).getElement().getText()).isEmpty();
    }

    @Test
    void standings_aCancelledGameSaysItHasNone() {
        ending.end(gameNumber, "Hydra", GameEndService.Choice.CANCEL, "Not enough players.");

        UI.getCurrent().navigate("games/" + gameNumber + "/standings");

        assertThat($(Paragraph.class).withText("The game was cancelled without a result. It has no final standings.").exists())
                .isTrue();
        assertThat($(Grid.class).exists()).isFalse();
    }

    @Test
    void standings_aRunningGameHasNone() {
        assertThat(fame.standings(gameNumber)).isEmpty();
        assertThat(fame.standings(999)).isEmpty();
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/standings");
        assertThat(getCurrentView()).isNotInstanceOf(FinalStandingsView.class);
    }

    // --- Links ------------------------------------------------------------------------------

    @Test
    void links_fromTheStartPage_theReportAndTheGamePage() {
        navigate(StartView.class);
        assertThat($(Button.class).withText("Hall of Fame").exists()).isTrue();
        UI.getCurrent().navigate("games/" + gameNumber + "/report");
        assertThat(getCurrentView()).isInstanceOf(TurnReportView.class);
        assertThat($(RouterLink.class).withText("Final standings").exists()).as("not while running").isFalse();

        endWithResult();

        UI.getCurrent().navigate("games/" + gameNumber + "/report");
        assertThat($(RouterLink.class).withText("Final standings").single().getHref())
                .isEqualTo("games/" + gameNumber + "/standings");
    }

    @Test
    @WithMockUser(username = "Hydra", roles = "USER")
    void links_theGamePageOfAnEndedGame() {
        endWithResult();
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/admin");
        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);
        assertThat($(RouterLink.class).withText("Final standings").single().getHref())
                .isEqualTo("games/" + gameNumber + "/standings");
    }

    @Test
    @WithMockUser(username = "Root", roles = "ADMIN")
    void links_theAdminSeesTheHallOfFameToo() {
        users.save(admin("Root"));
        navigate(StartView.class);
        assertThat($(Button.class).withText("Hall of Fame").exists()).isTrue();
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void endWithResult() {
        assertThat(ending.end(gameNumber, "Hydra", GameEndService.Choice.WITH_RESULT, "Time to stop."))
                .isInstanceOf(GameEndService.Result.Done.class);
    }

    private String text() {
        return getCurrentView().getElement().getTextRecursively();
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
