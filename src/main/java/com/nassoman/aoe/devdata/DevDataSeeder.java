package com.nassoman.aoe.devdata;

import com.nassoman.aoe.seats.SeatService;
import com.nassoman.aoe.account.DatabaseInfo;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameEndService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.vote.VoteType;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.BallotItem;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.waitinglist.GameWishes;
import com.nassoman.aoe.waitinglist.WaitingListService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Test data for trying the app by hand, only with the {@code dev} profile
 * ({@code ./mvnw -Dspring-boot.run.profiles=dev}). Runs on a database without games and
 * never on MariaDB. Everything is created through the services, as a user would. Every
 * user has the password {@value #PASSWORD}; see DEVELOPMENT.md for who is who.
 */
@Component
@Profile("dev")
public class DevDataSeeder implements ApplicationRunner {

    public static final String PASSWORD = "test-pass";

    static final List<String> USERS = List.of("Hydra", "Medusa", "Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot",
            "Golf", "Hotel", "India", "Juliett", "Kilo", "Lima", "Mike", "November", "Oscar", "Papa", "Quebec", "Romeo",
            "Sierra", "Tango", "Uniform", "Victor", "Whiskey", "Xray", "Yankee", "Zulu");

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    private final AppUserRepository users;
    private final GameRepository games;
    private final EmpireRepository empires;
    private final PasswordEncoder encoder;
    private final WaitingListService waiting;
    private final GameCreationService creation;
    private final GameSetupService setup;
    private final OrderSheetService orders;
    private final SeatService seats;
    private final GameEndService ending;
    private final DatabaseInfo database;
    private final Clock clock;

    public DevDataSeeder(AppUserRepository users, GameRepository games, EmpireRepository empires, PasswordEncoder encoder,
                         WaitingListService waiting, GameCreationService creation, GameSetupService setup,
                         OrderSheetService orders, SeatService seats, GameEndService ending, DatabaseInfo database, Optional<Clock> clock) {
        this.seats = seats;
        this.ending = ending;
        this.users = users;
        this.games = games;
        this.empires = empires;
        this.encoder = encoder;
        this.waiting = waiting;
        this.creation = creation;
        this.setup = setup;
        this.orders = orders;
        this.database = database;
        this.clock = clock.orElseGet(Clock::systemUTC);
    }

    @Override
    public void run(ApplicationArguments args) {
        seedIfEmpty();
    }

    /** @return true when the data was created */
    public boolean seedIfEmpty() {
        if (database.isMariaDb()) {
            log.warn("Dev data is never created on MariaDB.");
            return false;
        }
        if (games.count() > 0 || users.existsByUsernameKey(AppUser.usernameKey(USERS.getFirst()))) {
            log.info("Dev data skipped: the database already has data. Delete ./data/ to start over.");
            return false;
        }
        seed();
        log.info("Dev data created: {} users with the password '{}', 4 games.", USERS.size(), PASSWORD);
        return true;
    }

    private void seed() {
        String hash = encoder.encode(PASSWORD);
        USERS.forEach(name -> users.save(user(name, hash)));
        Instant hour = Instant.now(clock).truncatedTo(ChronoUnit.HOURS);

        // Game 1, running, GM Hydra: Alpha … Hotel are players 1 … 8.
        int dawn = start("Dawn of Ashes", "Hydra",
                List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel"),
                hour.plus(3, ChronoUnit.DAYS), List.of("Should cargo ships pass hostile orbits without escort?"));
        voteGameLength(dawn, "Bravo", 15);                  // Bravo: draft
        voteGameLength(dawn, "Charlie", 22);
        orders.submit(dawn, "Charlie");                     // Charlie: submitted
        // UC-025: something for the game master to review in the Galactic Media
        orders.savePress(dawn, "Bravo", "The Crab Federation greets its neighbours.\nOur fleets come in peace. Mostly.",
                "A friend");
        orders.saveName(dawn, "Bravo", RenameTarget.EMPIRE, null, "Crab Federation");
        orders.savePress(dawn, "Delta", "Who is hoarding all the fighters near Lenin? We are watching.", "");

        // Game 2, running, GM Medusa: Alpha plays a second game, Hydra is a player here.
        start("Iron Tide", "Medusa", List.of("India", "Alpha", "Juliett", "Kilo", "Lima", "Mike", "Hydra", "November"),
                hour.plus(6, ChronoUnit.DAYS), List.of());

        // Game 3, ended, GM Hydra.
        int over = start("First Light", "Hydra",
                List.of("Bravo", "Charlie", "Delta", "Echo", "India", "Juliett", "Kilo", "Lima"),
                hour.plus(1, ChronoUnit.DAYS), List.of());
        // UC-003 "End with result", so the Hall of Fame and the final standings have an entry (UC-023)
        ending.end(over, "Hydra", GameEndService.Choice.WITH_RESULT, "The galaxy has seen enough of this war.");

        // Game 4, in setup, GM Hydra: nine wait on the new-game list, one more than needed,
        // most of them with game wishes (UC-010 BR-08).
        List<String> nine = List.of("Oscar", "Papa", "Quebec", "Romeo", "Sierra", "Tango", "Uniform", "Victor", "Whiskey");
        List<GameWishes> wishes = List.of(new GameWishes(7, true), new GameWishes(14, true), new GameWishes(5, null),
                GameWishes.NONE, new GameWishes(10, false), new GameWishes(7, true), new GameWishes(null, false),
                new GameWishes(21, null), new GameWishes(3, true));
        IntStream.range(0, nine.size()).forEach(i -> waiting.join(nine.get(i), WaitingListType.NEW_GAME,
                List.of(i % 8 + 1, (i + 3) % 8 + 1), wishes.get(i)));
        creation.createGame("Silent Stars", id("Hydra"));

        // Stand-by list: Xray, Yankee and Alpha. Zulu has nothing at all.
        List.of("Xray", "Yankee", "Alpha").forEach(name -> waiting.join(name, WaitingListType.STANDBY, List.of()));

        // UC-024: Hotel leaves game 1; its seat is offered to Xray (Alpha already plays there).
        seats.leave(dawn, "Hotel");
    }

    /** Players wish for home planets 1 … 8 in turn, so they get player numbers 1 … 8. */
    private int start(String name, String gameMaster, List<String> players, Instant deadline, List<String> questions) {
        for (int i = 0; i < players.size(); i++) {
            waiting.join(players.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        int number = ((CreateGameResult.Created) creation.createGame(name, id(gameMaster))).gameNumber();
        setup.start(number, gameMaster, setup.candidates(number).stream().map(SetupCandidate::entryId).toList(),
                deadline, NeutralStrategies.DEFAULT, questions);
        return number;
    }

    private void voteGameLength(int gameNumber, String player, int turns) {
        BallotItem length = orders.state(gameNumber, player).orElseThrow().ballots().stream()
                .filter(b -> b.type() == VoteType.GAME_LENGTH).findFirst().orElseThrow();
        orders.saveBallot(gameNumber, player, length.voteId(), turns);
    }

    private long id(String username) {
        return users.findByUsernameKey(AppUser.usernameKey(username)).orElseThrow().getId();
    }

    private AppUser user(String name, String passwordHash) {
        AppUser user = new AppUser();
        user.setUsername(name);
        user.setEmail(name.toLowerCase() + "@example.org");
        user.setRole(Role.USER);
        user.setEnabled(true);
        user.setPasswordHash(passwordHash);
        user.setCreatedAt(Instant.now(clock));
        user.setEmailConfirmedAt(Instant.now(clock));
        return user;
    }
}
