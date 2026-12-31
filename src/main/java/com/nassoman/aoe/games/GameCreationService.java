package com.nassoman.aoe.games;

import com.nassoman.aoe.games.CreateGameResult.Field;
import com.nassoman.aoe.i18n.Languages;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.mail.Mailer;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The admin creates a game and assigns its game master (UC-031).
 * <p>
 * The game is saved in its own transaction; the email to the game master is sent after
 * the commit, so a mail failure never undoes the game (AF-4).
 */
@Service
public class GameCreationService {

    /** BR-05 */
    public static final int MAX_NAME_LENGTH = 40;

    static final String NAME_TOO_LONG = "games.create.nameTooLong";
    static final String NO_GAME_MASTER = "games.create.noGameMaster";
    static final String NOT_ELIGIBLE = "games.create.notEligible";

    private static final Logger log = LoggerFactory.getLogger(GameCreationService.class);

    private final GameRepository games;
    private final AppUserRepository users;
    private final Mailer mailer;
    private final TransactionTemplate transaction;
    private final String baseUrl;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public GameCreationService(GameRepository games, AppUserRepository users, Mailer mailer,
                               PlatformTransactionManager transactionManager,
                               @Value("${aoe.base-url}") String baseUrl, Optional<Clock> clock) {
        this.games = games;
        this.users = users;
        this.mailer = mailer;
        this.transaction = new TransactionTemplate(transactionManager);
        this.baseUrl = baseUrl;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    /** Main Flow step 2: the users who can be game master (BR-02), ordered by username. */
    @Transactional(readOnly = true)
    public List<GameMasterCandidate> candidates() {
        return users.findByRoleAndEnabledTrueAndEmailConfirmedAtIsNotNullOrderByUsernameKey(Role.USER).stream()
                .map(user -> new GameMasterCandidate(user.getId(), user.getUsername(), user.getEmail()))
                .toList();
    }

    /** The number the next game gets (BR-04), shown as the default name in the dialog (BR-05). */
    @Transactional(readOnly = true)
    public int nextGameNumber() {
        return games.findTopByOrderByGameNumberDesc().map(Game::getGameNumber).orElse(0) + 1;
    }

    /** The admin's list of games, newest first. */
    @Transactional(readOnly = true)
    public List<GameSummary> games() {
        return games.findAllByOrderByGameNumberDesc().stream()
                .map(game -> new GameSummary(game.getGameNumber(), game.getName(), game.getStatus(),
                        game.getGameMaster().displayName()))
                .toList();
    }

    /** Main Flow steps 5–6. {@code gameMasterId} is null when no game master was chosen. */
    public CreateGameResult createGame(String name, Long gameMasterId) {
        String trimmed = StringUtils.trimToEmpty(name);
        Map<Field, String> errors = new EnumMap<>(Field.class);
        if (trimmed.length() > MAX_NAME_LENGTH) {
            errors.put(Field.NAME, Texts.t(NAME_TOO_LONG, MAX_NAME_LENGTH)); // AF-2
        }
        if (gameMasterId == null) {
            errors.put(Field.GAME_MASTER, Texts.t(NO_GAME_MASTER));
        }
        if (!errors.isEmpty()) {
            return new CreateGameResult.Invalid(errors);
        }

        NewGame created = transaction.execute(status -> users.findById(gameMasterId)
                .filter(GameCreationService::canBeGameMaster)
                .map(gameMaster -> save(trimmed, gameMaster))
                .orElse(null));
        if (created == null) {
            return new CreateGameResult.Invalid(Map.of(Field.GAME_MASTER, Texts.t(NOT_ELIGIBLE))); // AF-3
        }
        log.info("Game {} created with game master account {}", created.gameNumber(), created.gameMasterId());
        return new CreateGameResult.Created(created.gameNumber(), created.name(), notify(created));
    }

    /** BR-05: the name of a game left without one. A name, so the same in every language. */
    static String defaultName(int gameNumber) {
        return "Game " + gameNumber;
    }

    /** UC-036 BR-09: the language a user reads mails in, English if none is stored. */
    static Locale languageOf(AppUser user) {
        return Languages.supported(Languages.of(user.getLanguage()));
    }

    /** BR-02. Anonymized accounts are disabled, so they never qualify. */
    static boolean canBeGameMaster(AppUser user) {
        return user.getRole() == Role.USER && user.isEnabled() && user.getEmailConfirmedAt() != null;
    }

    private NewGame save(String name, AppUser gameMaster) {
        // BR-04: numbers follow the highest one; uq_game_number guards against a duplicate.
        int number = nextGameNumber();
        Game game = new Game();
        game.setGameNumber(number);
        game.setName(name.isEmpty() ? defaultName(number) : name); // BR-05
        game.setStatus(GameStatus.SETUP);
        game.setGameMaster(gameMaster);
        game.setCreatedAt(Instant.now(clock));
        game.setRandomSeed(random.nextLong());
        games.save(game);
        return new NewGame(number, game.getName(), gameMaster.getId(), gameMaster.getUsername(), gameMaster.getEmail(),
                languageOf(gameMaster));
    }

    /** Main Flow step 6, BR-06; AF-4 when the mail server refuses. */
    private boolean notify(NewGame game) {
        String url = UriComponentsBuilder.fromUriString(baseUrl)
                .pathSegment("games", Integer.toString(game.gameNumber()), "admin").toUriString();
        try {
            mailer.send(game.email(), Texts.t(game.language(), "games.mail.created.subject", game.gameNumber(), game.name()),
                    Texts.t(game.language(), "games.mail.created.body", game.username(), game.gameNumber(), game.name(), url));
            return true;
        } catch (MailException e) {
            log.warn("Email to the game master of game {} could not be sent", game.gameNumber(), e);
            return false;
        }
    }

    private record NewGame(int gameNumber, String name, long gameMasterId, String username, String email, Locale language) {
    }
}
