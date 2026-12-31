package com.nassoman.aoe.usecases.uc034_gm_assign_bots;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.bots.BotTypes;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSettings;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.GameSetupView;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.seats.SeatResult;
import com.nassoman.aoe.seats.SeatService;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Paragraph;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** UC-034 AF-8: without a registered bot type, nothing offers bots. */
@SpringBootTest
@WithMockUser(username = "Hydra", roles = "USER")
class UC034NoBotTypes extends SpringBrowserlessTest {

    @TestConfiguration
    static class Configuration {
        @Bean
        @Primary
        BotTypes noBotTypes() {
            return new BotTypes(List.of());
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired SeatService seats;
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

    @Test
    void af8_theSetupPageOffersNoBots() {
        navigate("games/" + gameNumber + "/setup", GameSetupView.class);

        assertThat($(Button.class).withText("Add bot").exists()).isFalse();
        assertThat($(Paragraph.class).all()).extracting(Paragraph::getText).doesNotContain(Texts.t(GameSetupView.BOTS_INTRO));
        assertThatThrownBy(() -> setup.start(gameNumber, "Hydra", List.of(), Instant.now().plus(7, ChronoUnit.DAYS),
                NeutralStrategies.DEFAULT, List.of(), GameSettings.DEFAULT, List.of("BALANCED")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void af8_theGamePageOffersNoBots() {
        List<Long> ids = setup.candidates(gameNumber).stream().map(SetupCandidate::entryId).toList();
        setup.start(gameNumber, "Hydra", ids, Instant.now().plus(7, ChronoUnit.DAYS), NeutralStrategies.DEFAULT, List.of());
        seats.leave(gameNumber, "Alpha");
        jdbc.update("UPDATE empire SET consecutive_nmr = 2 WHERE player_number = 2");

        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/admin");
        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);
        @SuppressWarnings("unchecked") Grid<?> grid = $(Grid.class).withClassName("game-seats").single();
        String actions = test(grid).getCellComponent(0, 11).getElement().getTextRecursively()
                + test(grid).getCellComponent(1, 11).getElement().getTextRecursively();
        assertThat(actions).contains("Remove").doesNotContain("bot");
        assertThat(seats.giveToBot(gameNumber, "Hydra", 1, "BALANCED"))
                .isEqualTo(new SeatResult.Rejected("There is no such bot type."));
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
