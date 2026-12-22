package com.nassoman.aoe.passwordreset;

import com.nassoman.aoe.account.AccountRules;
import com.nassoman.aoe.account.LinkTokens;
import com.nassoman.aoe.mail.Mailer;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.PasswordReset;
import com.nassoman.aoe.passwordreset.PasswordResetResult.Field;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.user.EmailConfirmationRepository;
import com.nassoman.aoe.repository.user.PasswordResetRepository;
import com.nassoman.aoe.security.ActiveSessions;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Password reset by email link (UC-030).
 * <p>
 * None of the methods tells its caller whether an account exists (BR-02): requesting a link
 * returns nothing, and the pages answer the same way in every case. Links are stored in a
 * transaction of their own and the email is sent after the commit, like in UC-028.
 */
@Service
public class PasswordResetService {

    /** BR-03 */
    public static final Duration LINK_VALIDITY = Duration.ofHours(1);
    /** BR-04 */
    public static final Duration REQUEST_INTERVAL = Duration.ofMinutes(1);
    /** BR-04, counting the first link */
    public static final int MAX_LINKS_PER_DAY = 5;

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final AppUserRepository users;
    private final PasswordResetRepository links;
    private final EmailConfirmationRepository confirmations;
    private final AccountRules rules;
    private final PasswordEncoder passwordEncoder;
    private final LinkTokens tokens;
    private final ActiveSessions sessions;
    private final Mailer mailer;
    private final TransactionTemplate transaction;
    private final String baseUrl;
    private final Clock clock;

    public PasswordResetService(AppUserRepository users, PasswordResetRepository links,
                                EmailConfirmationRepository confirmations, AccountRules rules,
                                PasswordEncoder passwordEncoder, LinkTokens tokens, ActiveSessions sessions,
                                Mailer mailer, PlatformTransactionManager transactionManager,
                                @Value("${aoe.base-url}") String baseUrl, Optional<Clock> clock) {
        this.users = users;
        this.links = links;
        this.confirmations = confirmations;
        this.rules = rules;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.sessions = sessions;
        this.mailer = mailer;
        this.transaction = new TransactionTemplate(transactionManager);
        this.baseUrl = baseUrl;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    // --- Requesting a link ---------------------------------------------------------------------

    /**
     * Main Flow steps 4–5, AF-3 – AF-5: sends a reset link to the account matching the input,
     * if there is one and the rate limit allows it.
     */
    public void requestReset(String usernameOrEmail) {
        findAccount(usernameOrEmail).ifPresent(user -> sendNewLink(user.getId()));
    }

    /**
     * AF-6: sends a new link to the account of an expired link.
     */
    public void requestResetForToken(String token) {
        findLink(token).ifPresent(link -> sendNewLink(link.getUser().getId()));
    }

    /** BR-01: by email if the input contains "@" (usernames cannot), otherwise by username. */
    private Optional<AppUser> findAccount(String input) {
        String trimmed = StringUtils.trim(input);
        if (StringUtils.isEmpty(trimmed)) {
            return Optional.empty();
        }
        if (StringUtils.contains(trimmed, '@')) {
            return users.findByEmail(AppUser.normalizeEmail(trimmed));
        }
        return users.findByUsernameKey(AppUser.usernameKey(trimmed));
    }

    private void sendNewLink(long userId) {
        Optional<NewLink> created = transaction.execute(status -> users.findById(userId)
                .filter(user -> !rateLimited(user))
                .map(this::newLink));
        if (created == null || created.isEmpty()) {
            log.info("Password reset link for account {} not sent: rate limit", userId);
            return;
        }
        sendResetLink(created.get());
    }

    /** BR-04: at most one link per minute and {@value #MAX_LINKS_PER_DAY} per day. */
    private boolean rateLimited(AppUser user) {
        Instant now = now();
        boolean tooSoon = links.findTopByUserOrderByCreatedAtDesc(user)
                .map(last -> last.getCreatedAt().isAfter(now.minus(REQUEST_INTERVAL)))
                .orElse(false);
        long lastDay = links.countByUserAndCreatedAtAfter(user, now.minus(Duration.ofDays(1)));
        return tooSoon || lastDay >= MAX_LINKS_PER_DAY;
    }

    // --- Using a link --------------------------------------------------------------------------

    /**
     * Main Flow step 8: whether the link can be used to set a new password.
     */
    @Transactional(readOnly = true)
    public LinkState check(String token) {
        return findLink(token).map(this::stateOf).orElse(LinkState.INVALID);
    }

    /**
     * Main Flow step 10: sets the new password, uses the link up, confirms an unconfirmed
     * email, ends the account's sessions and notifies the owner.
     */
    public PasswordResetResult resetPassword(String token, String password, String repeatedPassword) {
        LinkState state = check(token);
        if (state != LinkState.VALID) {
            return new PasswordResetResult.LinkProblem(state);
        }
        Map<Field, String> errors = validate(password, repeatedPassword);
        if (!errors.isEmpty()) {
            return new PasswordResetResult.Invalid(errors);
        }
        Changed changed = transaction.execute(status -> change(token, password));
        if (changed == null) {
            // Used or replaced between the check and the change.
            return new PasswordResetResult.LinkProblem(LinkState.INVALID);
        }
        int ended = sessions.endSessionsOf(changed.username());
        if (ended > 0) {
            log.info("Password of account {} reset; ended {} session(s).", changed.userId(), ended);
        }
        sendChangedNotice(changed);
        return new PasswordResetResult.Changed(changed.accountActive());
    }

    private Changed change(String token, String password) {
        PasswordReset link = findLink(token).filter(l -> stateOf(l) == LinkState.VALID).orElse(null);
        if (link == null) {
            return null;
        }
        AppUser user = link.getUser();
        Instant now = now();
        user.setPasswordHash(passwordEncoder.encode(password));
        link.setUsedAt(now);
        links.findByUserAndUsedAtIsNullAndInvalidatedAtIsNull(user).forEach(other -> other.setInvalidatedAt(now));
        if (user.awaitsEmailConfirmation()) {
            // BR-06: the link proves control of the address.
            user.setEnabled(true);
            user.setEmailConfirmedAt(now);
            confirmations.findByUserAndUsedAtIsNullAndInvalidatedAtIsNull(user)
                    .forEach(confirmation -> confirmation.setInvalidatedAt(now));
        }
        return new Changed(user.getId(), user.getUsername(), user.getEmail(), user.isEnabled());
    }

    private LinkState stateOf(PasswordReset link) {
        if (link.isSpent()) {
            return LinkState.INVALID;
        }
        return link.isExpired(now()) ? LinkState.EXPIRED : LinkState.VALID;
    }

    /** BR-05, with the messages of UC-028. */
    private Map<Field, String> validate(String password, String repeatedPassword) {
        Map<Field, String> errors = new EnumMap<>(Field.class);
        if (StringUtils.isEmpty(password)) {
            errors.put(Field.PASSWORD, "Enter a password.");
        } else {
            rules.passwordProblem(password).ifPresent(p -> errors.put(Field.PASSWORD, "Password " + p + "."));
        }
        if (StringUtils.isEmpty(repeatedPassword)) {
            errors.put(Field.REPEATED_PASSWORD, "Repeat the password.");
        } else if (!repeatedPassword.equals(password)) {
            errors.put(Field.REPEATED_PASSWORD, "The passwords do not match.");
        }
        return errors;
    }

    // --- Links and emails ----------------------------------------------------------------------

    /** A new link and its token, which exists only until the email is sent. */
    private record NewLink(AppUser user, String token) {
    }

    /** What the emails and the session cleanup need after the transaction. */
    private record Changed(long userId, String username, String email, boolean accountActive) {
    }

    /** BR-03: invalidates the account's open links and creates a new one. */
    private NewLink newLink(AppUser user) {
        Instant now = now();
        links.findByUserAndUsedAtIsNullAndInvalidatedAtIsNull(user).forEach(old -> old.setInvalidatedAt(now));
        String token = tokens.newToken();
        links.save(new PasswordReset(user, tokens.hash(token), now, now.plus(LINK_VALIDITY)));
        return new NewLink(user, token);
    }

    private Optional<PasswordReset> findLink(String token) {
        if (StringUtils.isBlank(token)) {
            return Optional.empty();
        }
        return links.findByTokenHash(tokens.hash(token));
    }

    /** AF-4: a failure is logged; the visitor sees the usual page (BR-02). */
    private void sendResetLink(NewLink link) {
        String url = UriComponentsBuilder.fromUriString(baseUrl)
                .path("/reset-password").queryParam("token", link.token()).toUriString();
        try {
            mailer.send(link.user().getEmail(), "Reset your Ashes of Empire password",
                    "Hello " + link.user().getUsername() + ",\n\n"
                            + "someone asked to reset the password of your Ashes of Empire account. "
                            + "To set a new password, open this link:\n\n"
                            + url + "\n\n"
                            + "The link is valid for 1 hour and can be used once. If you did not ask for this, "
                            + "you can ignore this email; your password stays unchanged.\n");
        } catch (MailException e) {
            log.warn("Password reset email for account {} could not be sent", link.user().getId(), e);
        }
    }

    /** BR-08 */
    private void sendChangedNotice(Changed changed) {
        try {
            mailer.send(changed.email(), "Your password was changed",
                    "Hello " + changed.username() + ",\n\n"
                            + "the password of your Ashes of Empire account was changed just now, "
                            + "and all sessions of the account were logged out.\n\n"
                            + "If you did this, there is nothing else to do. If you did not, "
                            + "contact the administrator right away.\n");
        } catch (MailException e) {
            log.warn("Password change notice for account {} could not be sent", changed.userId(), e);
        }
    }

    private Instant now() {
        return Instant.now(clock);
    }
}
