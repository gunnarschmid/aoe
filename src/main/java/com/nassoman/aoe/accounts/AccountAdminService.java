package com.nassoman.aoe.accounts;

import com.nassoman.aoe.mail.Mailer;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListEntry;
import com.nassoman.aoe.model.waitinglist.WaitingListStatus;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.registration.RegistrationService;
import com.nassoman.aoe.registration.ResendResult;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.SeatDepartureRepository;
import com.nassoman.aoe.repository.report.HallOfFameEntryRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.user.EmailConfirmationRepository;
import com.nassoman.aoe.repository.user.PasswordResetRepository;
import com.nassoman.aoe.repository.waitinglist.WaitingListEntryRepository;
import com.nassoman.aoe.security.ActiveSessions;
import com.nassoman.aoe.seats.SeatService;
import org.apache.commons.lang3.StringUtils;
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
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * UC-032: the admin finds accounts and disables, re-enables, confirms or deletes them.
 * <p>
 * Each change is stored in its own transaction. Only after the commit are the user's
 * sessions ended (BR-05) and the email sent (BR-06), so that a change that fails sends
 * nothing (AF-11) and a mail that fails undoes nothing (AF-10).
 */
@Service
public class AccountAdminService {

    public static final int MAX_MESSAGE = 500;
    static final String CHANGED = "This account has changed. Check it again.";
    static final String FAILED = "Failed to save. Please try again.";
    static final String NOT_ALLOWED = "Only the admin can manage accounts.";
    static final String MESSAGE_TOO_LONG = "At most " + MAX_MESSAGE + " characters.";
    static final String WRONG_USERNAME = "Type the username to confirm.";
    static final String MAIL_FAILED = " The email to the user could not be sent.";

    private static final Logger log = LoggerFactory.getLogger(AccountAdminService.class);

    private final AppUserRepository users;
    private final EmpireRepository empires;
    private final GameRepository games;
    private final SeatDepartureRepository departures;
    private final HallOfFameEntryRepository fame;
    private final WaitingListEntryRepository entries;
    private final EmailConfirmationRepository confirmations;
    private final PasswordResetRepository resets;
    private final SeatService seats;
    private final RegistrationService registration;
    private final ActiveSessions sessions;
    private final Mailer mailer;
    private final TransactionTemplate transaction;
    private final String baseUrl;
    private final Clock clock;

    public AccountAdminService(AppUserRepository users, EmpireRepository empires, GameRepository games,
                               SeatDepartureRepository departures, HallOfFameEntryRepository fame,
                               WaitingListEntryRepository entries, EmailConfirmationRepository confirmations,
                               PasswordResetRepository resets, SeatService seats, RegistrationService registration,
                               ActiveSessions sessions, Mailer mailer, PlatformTransactionManager transactionManager,
                               @Value("${aoe.base-url}") String baseUrl, Optional<Clock> clock) {
        this.users = users;
        this.empires = empires;
        this.games = games;
        this.departures = departures;
        this.fame = fame;
        this.entries = entries;
        this.confirmations = confirmations;
        this.resets = resets;
        this.seats = seats;
        this.registration = registration;
        this.sessions = sessions;
        this.mailer = mailer;
        this.transaction = new TransactionTemplate(transactionManager);
        this.baseUrl = baseUrl;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    // --- Reading -------------------------------------------------------------------------------

    /** Main Flow step 1, BR-01: every account but the admin's, by username. */
    @Transactional(readOnly = true)
    public List<AccountRow> accounts() {
        Map<Long, List<Integer>> plays = empires.findAll().stream().filter(e -> e.getUser() != null)
                .collect(Collectors.groupingBy(e -> e.getUser().getId(),
                        Collectors.mapping(e -> e.getGame().getGameNumber(), Collectors.toList())));
        Map<Long, List<Integer>> runs = games.findAll().stream()
                .collect(Collectors.groupingBy(g -> g.getGameMaster().getId(),
                        Collectors.mapping(Game::getGameNumber, Collectors.toList())));
        return users.findByRoleOrderByUsernameKey(Role.USER).stream()
                .map(u -> new AccountRow(u.getId(), u.displayName(), u.displayEmail(), AccountStatus.of(u),
                        u.getCreatedAt(), sorted(plays.get(u.getId())), sorted(runs.get(u.getId()))))
                .toList();
    }

    /** Main Flow step 5; empty for an unknown account or the admin's (BR-01). */
    @Transactional(readOnly = true)
    public Optional<AccountDetails> details(long id) {
        return users.findById(id).filter(u -> u.getRole() == Role.USER).map(this::details);
    }

    private AccountDetails details(AppUser user) {
        List<AccountDetails.Seat> held = empires.findByUser(user).stream()
                .sorted(Comparator.comparingInt((Empire e) -> e.getGame().getGameNumber()))
                .map(e -> new AccountDetails.Seat(e.getGame().getGameNumber(), e.getGame().getName(), e.getPlayerNumber(),
                        e.getStatus()))
                .toList();
        List<AccountDetails.RunGame> run = games.findByGameMasterOrderByGameNumber(user).stream()
                .map(g -> new AccountDetails.RunGame(g.getGameNumber(), g.getName(), g.getStatus())).toList();
        List<AccountDetails.WaitingEntry> waiting = entries.findByUser(user).stream()
                .filter(e -> e.getStatus() == WaitingListStatus.WAITING)
                .map(e -> new AccountDetails.WaitingEntry(e.getListType() == WaitingListType.NEW_GAME ? "New game" : "Stand-by",
                        "Waiting", e.getListPosition(), e.getCreatedAt()))
                .toList();
        List<AccountDetails.Fame> entriesInHall = fame.findByUserOrderByGameGameNumber(user).stream()
                .map(f -> new AccountDetails.Fame(f.getGame().getGameNumber(), f.getGame().getName(), f.getFinalRank()))
                .toList();
        return new AccountDetails(user.getId(), user.displayName(), user.displayEmail(), AccountStatus.of(user),
                user.getCreatedAt(), user.getEmailConfirmedAt(), held, run, waiting, entriesInHall,
                blockingGame(user).orElse(null), tookPart(user));
    }

    // --- Changes -------------------------------------------------------------------------------

    /** Main Flow steps 7–9. */
    public Result disable(String admin, long id, AccountStatus expected, String message) {
        return change(admin, id, expected, message, AccountAction.DISABLE, user -> {
            user.setEnabled(false); // BR-04: nothing else changes
            seats.accountDisabled(user); // but a seat offered to it passes on (UC-024)
            return new Done(user.getUsername(), user.getEmail(), "Account " + user.getUsername() + " disabled.", true,
                    false, mail("Your Ashes of Empire account has been disabled",
                            "the administrator has disabled your Ashes of Empire account. You can no longer log in.",
                            message, null));
        });
    }

    /** AF-1. */
    public Result enable(String admin, long id, AccountStatus expected) {
        return change(admin, id, expected, null, AccountAction.ENABLE, user -> {
            user.setEnabled(true);
            return new Done(user.getUsername(), user.getEmail(), "Account " + user.getUsername() + " enabled.", false,
                    false, mail("Your Ashes of Empire account is active again",
                            "the administrator has enabled your Ashes of Empire account again. You can log in here:",
                            null, loginUrl()));
        });
    }

    /** AF-2: as if the user had used the link (UC-028). */
    public Result confirmEmail(String admin, long id, AccountStatus expected) {
        return change(admin, id, expected, null, AccountAction.CONFIRM_EMAIL, user -> {
            Instant now = clock.instant();
            user.setEnabled(true);
            user.setEmailConfirmedAt(now);
            confirmations.findByUserAndUsedAtIsNullAndInvalidatedAtIsNull(user).forEach(link -> link.setInvalidatedAt(now));
            return new Done(user.getUsername(), user.getEmail(), "Email of " + user.getUsername() + " confirmed.", false,
                    false, mail("Your email address has been confirmed",
                            "the administrator has confirmed your email address. Your Ashes of Empire account is "
                                    + "active; you can log in here:", null, loginUrl()));
        });
    }

    /** AF-3: a new link as in UC-028, with its limits (UC-028 BR-09). */
    public Result resendLink(String admin, long id) {
        Optional<AppUser> user = transaction.execute(status -> isAdmin(admin) ? users.findById(id)
                .filter(u -> u.getRole() == Role.USER && AccountStatus.of(u) == AccountStatus.AWAITING_CONFIRMATION)
                : Optional.<AppUser>empty());
        if (!isAdmin(admin)) {
            return new Result.Rejected(NOT_ALLOWED);
        }
        if (user.isEmpty()) {
            return new Result.Changed(CHANGED);
        }
        log.info("Admin {} sent a new confirmation link to account {} (id {})", admin, user.get().getUsername(), id);
        ResendResult sent = registration.resendForUsername(user.get().getUsername());
        return switch (sent) {
            case SENT -> new Result.Done("Confirmation link sent to " + user.get().getEmail() + ".", false);
            case RATE_LIMITED -> new Result.Rejected("A link was sent less than a minute ago, or too often today. "
                    + "Try again later.");
            case MAIL_FAILED -> new Result.Rejected("The confirmation link could not be sent.");
        };
    }

    /** AF-4, BR-07. */
    public Result delete(String admin, long id, AccountStatus expected, String typedUsername, String message) {
        return change(admin, id, expected, message, AccountAction.DELETE, user -> {
            String username = user.getUsername();
            String email = user.getEmail();
            if (!username.equals(StringUtils.strip(typedUsername))) {
                return null; // AF-5
            }
            boolean anonymize = tookPart(user);
            removeWaitingListEntries(user);
            confirmations.deleteByUser(user);
            resets.deleteByUser(user);
            if (anonymize) {
                user.anonymize(clock.instant());
            } else {
                users.delete(user);
            }
            String body = anonymize
                    ? "the administrator has deleted your Ashes of Empire account. Your games keep the empires you "
                    + "ruled; they show you as a former player."
                    : "the administrator has deleted your Ashes of Empire account.";
            return new Done(username, email, "Account " + username + (anonymize ? " anonymized." : " deleted."), true,
                    !anonymize, mail("Your Ashes of Empire account has been deleted", body, message, null));
        });
    }

    // --- Internals -----------------------------------------------------------------------------

    private interface Apply {
        /** @return the outcome, or null when the typed username does not match (AF-5) */
        Done apply(AppUser user);
    }

    /** What happened, with the address and name captured before a delete removed them. */
    private record Done(String username, String email, String notification, boolean endSessions, boolean gone,
                        Mail mail) {
    }

    private record Mail(String subject, String body) {
    }

    private record Outcome(Result rejected, Done done) {
    }

    private Result change(String admin, long id, AccountStatus expected, String message, AccountAction action,
                          Apply apply) {
        if (message != null && message.strip().length() > MAX_MESSAGE) {
            return new Result.Rejected(MESSAGE_TOO_LONG); // BR-10
        }
        Outcome outcome;
        try {
            outcome = transaction.execute(status -> {
                if (!isAdmin(admin)) {
                    return new Outcome(new Result.Rejected(NOT_ALLOWED), null);
                }
                Optional<AppUser> found = users.findById(id).filter(u -> u.getRole() == Role.USER);
                if (found.isEmpty() || AccountStatus.of(found.get()) != expected
                        || !expected.actions().contains(action)) {
                    return new Outcome(new Result.Changed(CHANGED), null); // AF-9
                }
                AppUser user = found.get();
                if (action == AccountAction.DISABLE || action == AccountAction.DELETE) {
                    Optional<Integer> blocking = blockingGame(user);
                    if (blocking.isPresent()) { // AF-6
                        return new Outcome(new Result.Rejected(user.getUsername() + " runs game " + blocking.get()
                                + ". Assign a new game master first."), null);
                    }
                }
                Done done = apply.apply(user);
                if (done == null) {
                    return new Outcome(new Result.Rejected(WRONG_USERNAME), null);
                }
                log.info("Admin {} changed account {} (id {}): {}", admin, done.username(), id, action); // BR-09
                return new Outcome(null, done);
            });
        } catch (DataAccessException e) {
            log.error("Changing account {} failed", id, e); // AF-11
            return new Result.Rejected(FAILED);
        }
        if (outcome.rejected() != null) {
            return outcome.rejected();
        }
        Done done = outcome.done();
        if (done.endSessions()) {
            sessions.endSessionsOf(done.username()); // BR-05
        }
        boolean sent = send(done.email(), done.mail());
        return new Result.Done(done.notification() + (sent ? "" : MAIL_FAILED), done.gone());
    }

    /** BR-07: waiting list entries go; a seat offered to the account goes to the next stand-by player (UC-024). */
    private void removeWaitingListEntries(AppUser user) {
        List<WaitingListEntry> own = entries.findByUser(user);
        for (WaitingListEntry entry : own) {
            if (entry.getStatus() == WaitingListStatus.WAITING) {
                entry.setStatus(WaitingListStatus.WITHDRAWN);
                seats.withdrawn(entry);
            }
        }
        entries.flush();
        entries.deleteAll(own);
    }

    /** AF-6: a game it runs that is in set-up or running. */
    private Optional<Integer> blockingGame(AppUser user) {
        return games.findByGameMasterOrderByGameNumber(user).stream()
                .filter(g -> g.getStatus() != GameStatus.ENDED).map(Game::getGameNumber).findFirst();
    }

    /** BR-07: whether any game refers to the account. */
    private boolean tookPart(AppUser user) {
        return empires.existsByUser(user) || games.existsByGameMaster(user) || fame.existsByUser(user)
                || departures.existsByUser(user);
    }

    private boolean isAdmin(String username) {
        return username != null && users.findByUsernameKey(AppUser.usernameKey(username))
                .filter(u -> u.getRole() == Role.ADMIN).isPresent();
    }

    /** BR-06: what changed and the admin's message, nothing else about the account. */
    private static Mail mail(String subject, String text, String message, String link) {
        StringBuilder body = new StringBuilder("Hello,\n\n").append(text).append("\n");
        if (link != null) {
            body.append("\n").append(link).append("\n");
        }
        if (StringUtils.isNotBlank(message)) {
            body.append("\nMessage from the administrator:\n\n").append(message.strip()).append("\n");
        }
        return new Mail(subject, body.toString());
    }

    private boolean send(String to, Mail mail) {
        try {
            mailer.send(to, mail.subject(), mail.body());
            return true;
        } catch (MailException e) {
            log.warn("Email \"{}\" could not be sent", mail.subject(), e); // AF-10
            return false;
        }
    }

    private String loginUrl() {
        return UriComponentsBuilder.fromUriString(baseUrl).path("/login").toUriString();
    }

    private static List<Integer> sorted(List<Integer> numbers) {
        return numbers == null ? List.of() : numbers.stream().sorted().toList();
    }

    public sealed interface Result extends Serializable {

        /** @param gone the account no longer exists (deleted completely) */
        record Done(String message, boolean gone) implements Result {
        }

        record Rejected(String message) implements Result {
        }

        /** AF-9: show the account as it is now. */
        record Changed(String message) implements Result {
        }
    }
}
