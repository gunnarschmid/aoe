package com.nassoman.aoe.games;

import com.nassoman.aoe.mail.Mailer;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.Serializable;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * UC-033: the admin hands a game to another game master. The change is saved in its own
 * transaction; the emails go out after the commit, so a mail failure never undoes it (AF-4).
 */
@Service
public class GameMasterReplacement {

    static final String NO_LONGER_ELIGIBLE = "This user can no longer take over. Choose another one.";
    static final String ENDED = "This game has ended.";
    static final String NOT_ALLOWED = "Only the admin can replace a game master.";
    static final String FAILED = "Failed to save. Please try again.";
    static final String MAIL_FAILED = " An email could not be sent.";
    public static final String NO_CANDIDATES = "No user can take over this game. A game master needs an active account "
            + "with a confirmed email address and no seat in this game.";

    private static final Logger log = LoggerFactory.getLogger(GameMasterReplacement.class);

    private final GameRepository games;
    private final EmpireRepository empires;
    private final AppUserRepository users;
    private final GameCreationService creation;
    private final Mailer mailer;
    private final TransactionTemplate transaction;
    private final String baseUrl;

    public GameMasterReplacement(GameRepository games, EmpireRepository empires, AppUserRepository users,
                                 GameCreationService creation, Mailer mailer, PlatformTransactionManager transactionManager,
                                 @Value("${aoe.base-url}") String baseUrl) {
        this.games = games;
        this.empires = empires;
        this.users = users;
        this.creation = creation;
        this.mailer = mailer;
        this.transaction = new TransactionTemplate(transactionManager);
        this.baseUrl = baseUrl;
    }

    /** BR-01: a game in set-up or running. */
    @Transactional(readOnly = true)
    public boolean canReplace(int gameNumber) {
        return games.findByGameNumber(gameNumber).filter(GameMasterReplacement::open).isPresent();
    }

    /** Main Flow step 1, BR-02: who can take over, ordered by username. */
    @Transactional(readOnly = true)
    public List<GameMasterCandidate> candidates(int gameNumber) {
        Optional<Game> game = games.findByGameNumber(gameNumber).filter(GameMasterReplacement::open);
        if (game.isEmpty()) {
            return List.of();
        }
        return creation.candidates().stream()
                .filter(c -> users.findById(c.userId()).filter(u -> eligible(game.get(), u)).isPresent())
                .toList();
    }

    /** Main Flow steps 3–6, AF-2, AF-3, AF-4. */
    public Result replace(int gameNumber, String adminUsername, long newGameMasterId) {
        Change change;
        try {
            change = change(gameNumber, adminUsername, newGameMasterId);
        } catch (DataAccessException e) {
            log.error("Replacing the game master of game {} failed", gameNumber, e); // AF-6
            return new Result.Rejected(FAILED);
        }
        if (change.rejected() != null) {
            return change.rejected();
        }
        Mails mails = change.mails();
        boolean sent = notifyNew(mails) & notifyOld(mails);
        return new Result.Done(mails.newUsername() + " is now game master of game " + mails.gameNumber() + "."
                + (sent ? "" : MAIL_FAILED));
    }

    private Change change(int gameNumber, String adminUsername, long newGameMasterId) {
        return transaction.execute(status -> {
            boolean admin = adminUsername != null && users.findByUsernameKey(AppUser.usernameKey(adminUsername))
                    .filter(u -> u.getRole() == Role.ADMIN).isPresent();
            if (!admin) {
                return new Change(new Result.Rejected(NOT_ALLOWED), null);
            }
            Optional<Game> found = games.findByGameNumber(gameNumber);
            if (found.isEmpty() || !open(found.get())) {
                return new Change(new Result.Rejected(ENDED), null); // AF-3
            }
            Game game = found.get();
            Optional<AppUser> next = users.findById(newGameMasterId).filter(u -> eligible(game, u));
            if (next.isEmpty()) {
                return new Change(new Result.Rejected(NO_LONGER_ELIGIBLE), null); // AF-2
            }
            AppUser old = game.getGameMaster();
            game.setGameMaster(next.get()); // BR-03: the rights follow at once
            games.save(game);
            log.info("Admin {} replaced the game master of game {}: {} -> {}", adminUsername, gameNumber,
                    old.getUsername(), next.get().getUsername()); // BR-06
            return new Change(null, new Mails(game.getGameNumber(), game.getName(), next.get().getUsername(),
                    next.get().getEmail(), old.getUsername(), old.getEmail()));
        });
    }

    /** BR-02: may be game master (UC-031 BR-02), is not already, and holds no seat here. */
    private boolean eligible(Game game, AppUser user) {
        return GameCreationService.canBeGameMaster(user)
                && !Objects.equals(user.getId(), game.getGameMaster().getId())
                && empires.findByGameAndUser(game, user).isEmpty();
    }

    private static boolean open(Game game) {
        return game.getStatus() == GameStatus.SETUP || game.getStatus() == GameStatus.ACTIVE;
    }

    /** Main Flow step 4, as UC-031 BR-06. */
    private boolean notifyNew(Mails m) {
        String url = UriComponentsBuilder.fromUriString(baseUrl)
                .pathSegment("games", Integer.toString(m.gameNumber()), "admin").toUriString();
        return send(m.newEmail(), "You are game master of game " + m.gameNumber() + ": " + m.gameName(),
                "Hello " + m.newUsername() + ",\n\n"
                        + "the administrator has made you game master of game " + m.gameNumber() + ", \"" + m.gameName()
                        + "\". You take over from its previous game master at once.\n\n"
                        + "Run it here (you need to log in):\n\n" + url + "\n");
    }

    /** Main Flow step 5, BR-05: without naming the successor. */
    private boolean notifyOld(Mails m) {
        return send(m.oldEmail(), "You no longer run game " + m.gameNumber() + ": " + m.gameName(),
                "Hello " + m.oldUsername() + ",\n\n"
                        + "the administrator has handed game " + m.gameNumber() + ", \"" + m.gameName()
                        + "\", to another game master. You no longer run it.\n");
    }

    private boolean send(String to, String subject, String body) {
        try {
            mailer.send(to, subject, body);
            return true;
        } catch (MailException e) {
            log.warn("Email \"{}\" could not be sent", subject, e);
            return false;
        }
    }

    private record Mails(int gameNumber, String gameName, String newUsername, String newEmail, String oldUsername,
                         String oldEmail) {
    }

    private record Change(Result rejected, Mails mails) {
    }

    public sealed interface Result extends Serializable {

        record Done(String message) implements Result {
        }

        record Rejected(String message) implements Result {
        }
    }
}
