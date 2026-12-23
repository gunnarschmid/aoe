package com.nassoman.aoe.devdata;

import com.nassoman.aoe.seats.SeatService;
import com.nassoman.aoe.account.DatabaseInfo;
import com.nassoman.aoe.dashboard.DashboardGame;
import com.nassoman.aoe.dashboard.DashboardService;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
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

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The dev data seeder (DEVELOPMENT.md). Built by hand, so the tests do not need the dev
 * profile, which would seed the shared test database at startup.
 */
@SpringBootTest
class DevDataSeederTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    @Autowired AppUserRepository users;
    @Autowired GameRepository games;
    @Autowired EmpireRepository empires;
    @Autowired PasswordEncoder encoder;
    @Autowired WaitingListService waiting;
    @Autowired GameCreationService creation;
    @Autowired GameSetupService setup;
    @Autowired OrderSheetService orders;
    @Autowired SeatService seats;
    @Autowired com.nassoman.aoe.games.GameEndService ending;
    @Autowired DatabaseInfo database;
    @Autowired DashboardService dashboard;
    @Autowired JdbcTemplate jdbc;

    DevDataSeeder seeder;

    @BeforeEach
    void setUp() {
        cleanUp();
        seeder = new DevDataSeeder(users, games, empires, encoder, waiting, creation, setup, orders, seats, ending,
                database, Optional.empty());
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM hall_of_fame_entry");
        jdbc.update("UPDATE game SET winner_empire_id = NULL");
        for (String table : List.of("vote_ballot", "order_sheet", "gnp_entry", "news_item", "vote", "fleet",
                "political_relation", "empire_turn_state", "planet_turn_state", "game_turn", "seat_departure", "empire", "game",
                "home_planet_preference", "waiting_list_entry", "password_reset", "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    @Test
    void createsUsersGamesAndOrders() {
        assertThat(seeder.seedIfEmpty()).isTrue();

        assertThat(users.count()).isEqualTo(DevDataSeeder.USERS.size());
        assertThat(encoder.matches(DevDataSeeder.PASSWORD, users.findAll().getFirst().getPasswordHash())).isTrue();
        assertThat(games.findAll()).extracting(g -> g.getStatus())
                .containsExactlyInAnyOrder(GameStatus.ACTIVE, GameStatus.ACTIVE, GameStatus.ENDED, GameStatus.SETUP);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM hall_of_fame_entry", Integer.class))
                .as("game 3 ended with a result (UC-023)").isEqualTo(8);
        assertThat(dashboard.gamesOf("Alpha")).hasSize(2).allMatch(DashboardGame::ordersDue);
        assertThat(dashboard.gamesOf("Bravo").getFirst().orders()).isEqualTo(OrderSheetStatus.DRAFT);
        assertThat(dashboard.gamesOf("Charlie").getFirst().orders()).isEqualTo(OrderSheetStatus.SUBMITTED);
        assertThat(dashboard.gamesOf("Hotel")).as("left game 1").isEmpty();
        assertThat(seats.offerFor("Xray")).as("Hotel's seat").hasValueSatisfying(o -> assertThat(o.playerNumber()).isEqualTo(8));
        assertThat(dashboard.gamesOf("Zulu")).isEmpty();
        int inSetup = games.findAll().stream().filter(g -> g.getStatus() == GameStatus.SETUP).findFirst().orElseThrow()
                .getGameNumber();
        assertThat(setup.candidates(inSetup)).hasSize(9);
    }

    @Test
    void skipsADatabaseThatHasData() {
        seeder.seedIfEmpty();

        assertThat(seeder.seedIfEmpty()).isFalse();
        assertThat(games.count()).isEqualTo(4);
    }
}
