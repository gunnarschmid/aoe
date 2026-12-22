package com.nassoman.aoe.registration;

import com.nassoman.aoe.account.AccountRules;
import com.nassoman.aoe.mail.Mailer;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.EmailConfirmation;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.registration.RegistrationResult.Field;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.user.EmailConfirmationRepository;
import com.nassoman.aoe.settings.ApplicationSettingsService;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.MailException;
import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;

/**
 * Self sign-up with email confirmation (UC-028).
 * <p>
 * Accounts and links are stored in a transaction of their own, and the email is sent after
 * it has been committed: a mail server that is down leaves the disabled account in place
 * (AF-6) instead of rolling it back.
 */
@Service
public class RegistrationService {

    /** BR-07 */
    public static final Duration LINK_VALIDITY = Duration.ofHours(24);
    /** BR-09 */
    public static final Duration RESEND_INTERVAL = Duration.ofMinutes(1);
    /** BR-09 */
    public static final int MAX_RESENDS_PER_DAY = 5;
    /** BR-10 */
    public static final Duration UNCONFIRMED_RETENTION = Duration.ofDays(7);
    /** BR-12 */
    public static final Duration SIGNUP_WARNING_INTERVAL = Duration.ofHours(24);

    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);

    /** 256 random bits per link, URL-safe (BR-07: at least 128 bits). */
    private final StringKeyGenerator tokenGenerator =
            new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), 32);

    private final AppUserRepository users;
    private final EmailConfirmationRepository links;
    private final ApplicationSettingsService settings;
    private final AccountRules rules;
    private final PasswordEncoder passwordEncoder;
    private final Mailer mailer;
    private final TransactionTemplate transaction;
    private final String baseUrl;
    private final Clock clock;

    public RegistrationService(AppUserRepository users, EmailConfirmationRepository links,
                               ApplicationSettingsService settings, AccountRules rules,
                               PasswordEncoder passwordEncoder, Mailer mailer,
                               PlatformTransactionManager transactionManager,
                               @Value("${aoe.base-url}") String baseUrl, Optional<Clock> clock) {
        this.users = users;
        this.links = links;
        this.settings = settings;
        this.rules = rules;
        this.passwordEncoder = passwordEncoder;
        this.mailer = mailer;
        this.transaction = new TransactionTemplate(transactionManager);
        this.baseUrl = baseUrl;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    // --- Sign-up -------------------------------------------------------------------------------

    /**
     * Main Flow steps 4–7: validates the form, creates the disabled account and sends the link.
     */
    public RegistrationResult register(RegistrationForm form) {
        if (!settings.isRegistrationOpen()) {
            return new RegistrationResult.Closed();
        }
        Map<Field, String> errors = validate(form);
        if (!errors.isEmpty()) {
            return new RegistrationResult.Invalid(errors);
        }
        String email = AppUser.normalizeEmail(form.email());
        if (users.existsByUsernameKey(AppUser.usernameKey(form.username()))) {
            return usernameTaken();
        }
        if (users.existsByEmail(email)) {
            return emailAlreadyRegistered(email);
        }

        NewLink created;
        try {
            created = transaction.execute(status -> {
                AppUser user = new AppUser();
                user.setUsername(form.username());
                user.setEmail(email);
                user.setPasswordHash(passwordEncoder.encode(form.password()));
                user.setRole(Role.PLAYER);
                user.setEnabled(false);
                user.setCreatedAt(now());
                users.saveAndFlush(user);
                return newLink(user);
            });
        } catch (DataIntegrityViolationException e) {
            // Someone took the username or email between the checks and the insert.
            if (users.existsByUsernameKey(AppUser.usernameKey(form.username()))) {
                return usernameTaken();
            }
            return emailAlreadyRegistered(email);
        }
        boolean sent = sendConfirmation(created);
        return new RegistrationResult.Submitted(new PendingRegistration(created.user().getId(), email, sent));
    }

    private Map<Field, String> validate(RegistrationForm form) {
        Map<Field, String> errors = new EnumMap<>(Field.class);
        if (StringUtils.isBlank(form.username())) {
            errors.put(Field.USERNAME, "Enter a username.");
        } else {
            rules.usernameProblem(form.username()).ifPresent(p -> errors.put(Field.USERNAME, "Username " + p + "."));
        }
        if (StringUtils.isBlank(form.email())) {
            errors.put(Field.EMAIL, "Enter your email address.");
        } else {
            rules.emailProblem(form.email()).ifPresent(p -> errors.put(Field.EMAIL, "This " + p + "."));
        }
        if (StringUtils.isEmpty(form.password())) {
            errors.put(Field.PASSWORD, "Enter a password.");
        } else {
            rules.passwordProblem(form.password()).ifPresent(p -> errors.put(Field.PASSWORD, "Password " + p + "."));
        }
        if (StringUtils.isEmpty(form.repeatedPassword())) {
            errors.put(Field.REPEATED_PASSWORD, "Repeat the password.");
        } else if (!form.repeatedPassword().equals(form.password())) {
            errors.put(Field.REPEATED_PASSWORD, "The passwords do not match.");
        }
        return errors;
    }

    private static RegistrationResult usernameTaken() {
        return new RegistrationResult.Invalid(Map.of(Field.USERNAME, "This username is already taken."));
    }

    /**
     * AF-5: tells the owner of the address, at most once per {@link #SIGNUP_WARNING_INTERVAL}
     * (BR-12), and answers exactly like a successful sign-up either way (BR-08).
     */
    private RegistrationResult emailAlreadyRegistered(String email) {
        Instant now = now();
        Integer claimed = transaction.execute(status ->
                users.claimSignupWarning(email, now, now.minus(SIGNUP_WARNING_INTERVAL)));
        if (claimed != null && claimed > 0) {
            sendSignupWarning(email);
        }
        return new RegistrationResult.Submitted(new PendingRegistration(null, email, true));
    }

    private void sendSignupWarning(String email) {
        try {
            mailer.send(email, "Sign-up attempt with your email address",
                    "Someone tried to create an Ashes of Empire account with your email address. "
                            + "If this was you, log in or reset your password. "
                            + "Otherwise you can ignore this email.\n\n" + baseUrl + "/login\n");
        } catch (MailException e) {
            log.warn("Sign-up warning email could not be sent", e);
        }
    }

    // --- Send again ----------------------------------------------------------------------------

    /**
     * AF-7: sends a new link for the sign-up shown on "Check your inbox". For an address that
     * was already registered (AF-5) nothing is sent, but the answer is the same (BR-08).
     */
    public ResendResult resend(PendingRegistration pending) {
        if (pending.userId() == null) {
            return ResendResult.SENT;
        }
        return resendForUser(pending.userId());
    }

    /**
     * AF-8: sends a new link for the account of an expired link.
     */
    public ResendResult resendForToken(String token) {
        return findLink(token).map(link -> resendForUser(link.getUser().getId())).orElse(ResendResult.SENT);
    }

    /**
     * BR-06: sends a new link to an account that tried to log in before confirming its email.
     */
    public ResendResult resendForUsername(String username) {
        return users.findByUsernameKey(AppUser.usernameKey(username))
                .map(user -> resendForUser(user.getId()))
                .orElse(ResendResult.SENT);
    }

    /**
     * Whether the account is disabled because its email has not been confirmed yet, as
     * opposed to having been disabled after confirmation (UC-001 AF-2).
     */
    @Transactional(readOnly = true)
    public boolean awaitsConfirmation(String username) {
        return users.findByUsernameKey(AppUser.usernameKey(username))
                .filter(user -> !user.isEnabled() && !links.existsByUserAndUsedAtIsNotNull(user))
                .isPresent();
    }

    private ResendResult resendForUser(long userId) {
        Optional<NewLink> created = transaction.execute(status -> users.findById(userId)
                .filter(user -> !user.isEnabled() && !links.existsByUserAndUsedAtIsNotNull(user))
                .flatMap(user -> rateLimited(user) ? Optional.of(NewLink.LIMITED) : Optional.of(newLink(user))));
        if (created.isEmpty()) {
            // Unknown or already confirmed account: nothing to send.
            return ResendResult.SENT;
        }
        if (created.get() == NewLink.LIMITED) {
            return ResendResult.RATE_LIMITED;
        }
        return sendConfirmation(created.get()) ? ResendResult.SENT : ResendResult.MAIL_FAILED;
    }

    /**
     * BR-09: the first link plus at most {@value #MAX_RESENDS_PER_DAY} more within 24 hours,
     * and at most one per minute.
     */
    private boolean rateLimited(AppUser user) {
        Instant now = now();
        boolean tooSoon = links.findTopByUserOrderByCreatedAtDesc(user)
                .map(last -> last.getCreatedAt().isAfter(now.minus(RESEND_INTERVAL)))
                .orElse(false);
        long lastDay = links.countByUserAndCreatedAtAfter(user, now.minus(Duration.ofDays(1)));
        return tooSoon || lastDay > MAX_RESENDS_PER_DAY;
    }

    // --- Confirmation --------------------------------------------------------------------------

    /**
     * Main Flow step 9: enables the account of a valid link and uses the link up.
     */
    @Transactional
    public ConfirmationResult confirm(String token) {
        Optional<EmailConfirmation> found = findLink(token);
        if (found.isEmpty()) {
            return ConfirmationResult.INVALID;
        }
        EmailConfirmation link = found.get();
        AppUser user = link.getUser();
        if (user.isEnabled()) {
            return ConfirmationResult.ALREADY_CONFIRMED;
        }
        if (link.isSpent()) {
            return ConfirmationResult.INVALID;
        }
        Instant now = now();
        if (link.isExpired(now)) {
            return ConfirmationResult.EXPIRED;
        }
        user.setEnabled(true);
        link.setUsedAt(now);
        return ConfirmationResult.CONFIRMED;
    }

    // --- Cleanup -------------------------------------------------------------------------------

    /**
     * BR-10: deletes accounts not confirmed within seven days of their creation.
     *
     * @return the number of deleted accounts
     */
    @Transactional
    public int deleteUnconfirmedAccounts() {
        int deleted = users.deleteUnconfirmedCreatedBefore(now().minus(UNCONFIRMED_RETENTION));
        if (deleted > 0) {
            log.info("Deleted {} unconfirmed account(s) older than {} days.", deleted, UNCONFIRMED_RETENTION.toDays());
        }
        return deleted;
    }

    // --- Links ---------------------------------------------------------------------------------

    /** A new link and its token, which exists only until the email is sent. */
    private record NewLink(AppUser user, String token) {
        static final NewLink LIMITED = new NewLink(null, null);
    }

    /** BR-07: invalidates the account's open links and creates a new one. */
    private NewLink newLink(AppUser user) {
        Instant now = now();
        links.findByUserAndUsedAtIsNullAndInvalidatedAtIsNull(user).forEach(old -> old.setInvalidatedAt(now));
        String token = tokenGenerator.generateKey();
        links.save(new EmailConfirmation(user, hash(token), now, now.plus(LINK_VALIDITY)));
        return new NewLink(user, token);
    }

    private Optional<EmailConfirmation> findLink(String token) {
        if (StringUtils.isBlank(token)) {
            return Optional.empty();
        }
        return links.findByTokenHash(hash(token));
    }

    private boolean sendConfirmation(NewLink link) {
        String url = UriComponentsBuilder.fromUriString(baseUrl)
                .path("/register/confirm").queryParam("token", link.token()).toUriString();
        try {
            mailer.send(link.user().getEmail(), "Confirm your Ashes of Empire account",
                    "Hello " + link.user().getUsername() + ",\n\n"
                            + "please confirm your email address to activate your Ashes of Empire account:\n\n"
                            + url + "\n\n"
                            + "The link is valid for 24 hours. If you did not create this account, "
                            + "you can ignore this email.\n");
            return true;
        } catch (MailException e) {
            log.warn("Confirmation email for account {} could not be sent", link.user().getId(), e);
            return false;
        }
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private Instant now() {
        return Instant.now(clock);
    }
}
