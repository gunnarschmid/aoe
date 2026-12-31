package com.nassoman.aoe.profile;

import com.nassoman.aoe.account.AccountRules;
import com.nassoman.aoe.account.LinkTokens;
import com.nassoman.aoe.i18n.Languages;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.mail.Mailer;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.EmailChange;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.user.EmailChangeRepository;
import com.nassoman.aoe.security.ActiveSessions;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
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
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The user's own account settings: the language (UC-036), the password and the email
 * address (UC-037).
 * <p>
 * Changes are stored in a transaction of their own and the emails are sent after the commit,
 * as in UC-028 and UC-030.
 */
@Service
public class MyAccountService {

    /** UC-037 BR-06 */
    public static final Duration LINK_VALIDITY = Duration.ofHours(24);
    /** UC-037 BR-06 */
    public static final Duration REQUEST_INTERVAL = Duration.ofMinutes(1);
    /** UC-037 AF-3, as UC-028 BR-12 */
    public static final Duration TAKEN_WARNING_INTERVAL = Duration.ofDays(1);

    private static final Logger log = LoggerFactory.getLogger(MyAccountService.class);

    private final AppUserRepository users;
    private final EmailChangeRepository emailChanges;
    private final AccountRules rules;
    private final PasswordEncoder passwordEncoder;
    private final LinkTokens tokens;
    private final ActiveSessions sessions;
    private final Mailer mailer;
    private final TransactionTemplate transaction;
    private final String baseUrl;
    private final Clock clock;

    public MyAccountService(AppUserRepository users, EmailChangeRepository emailChanges, AccountRules rules,
                            PasswordEncoder passwordEncoder, LinkTokens tokens, ActiveSessions sessions, Mailer mailer,
                            PlatformTransactionManager transactionManager, @Value("${aoe.base-url}") String baseUrl,
                            Optional<Clock> clock) {
        this.users = users;
        this.emailChanges = emailChanges;
        this.rules = rules;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.sessions = sessions;
        this.mailer = mailer;
        this.transaction = new TransactionTemplate(transactionManager);
        this.baseUrl = baseUrl;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    /**
     * What the account page shows.
     *
     * @param pendingEmail the new address waiting for its link to be clicked, or null
     */
    public record Account(String username, String email, Locale language, String pendingEmail) {
    }

    /** The fields of the password and email forms, for errors. */
    public enum Field { CURRENT_PASSWORD, NEW_PASSWORD, REPEATED_PASSWORD, NEW_EMAIL, EMAIL_PASSWORD }

    public sealed interface PasswordResult {
        record Changed() implements PasswordResult { }
        record Invalid(Map<Field, String> errors) implements PasswordResult { }
    }

    public sealed interface EmailResult {
        /** Step 4 and AF-3: the same answer whether the address is free or not (BR-08). */
        record Sent(String newEmail) implements EmailResult { }
        record Invalid(Map<Field, String> errors) implements EmailResult { }
        /** AF-4 */
        record TooSoon() implements EmailResult { }
        /** AF-7 */
        record MailFailed() implements EmailResult { }
    }

    public sealed interface ConfirmResult {
        /** Step 6 */
        record Changed(String email) implements ConfirmResult { }
        /** AF-5: used, replaced or unknown */
        record Invalid() implements ConfirmResult { }
        /** AF-5 */
        record Expired() implements ConfirmResult { }
        /** AF-6 */
        record Taken() implements ConfirmResult { }
    }

    // --- Language (UC-036) ---------------------------------------------------------------------

    /**
     * UC-036 Main Flow step 2.
     *
     * @param inEffect the language the user is reading in, shown when the account has none (BR-04)
     */
    @Transactional(readOnly = true)
    public Optional<Account> account(String username, Locale inEffect) {
        return users.findByUsernameKey(AppUser.usernameKey(username)).map(u -> new Account(u.getUsername(), u.getEmail(),
                Optional.ofNullable(Languages.of(u.getLanguage())).orElse(Languages.supported(inEffect)),
                pending(u).map(EmailChange::getNewEmail).orElse(null)));
    }

    /** UC-036 Main Flow step 4, BR-05: stored at once. */
    @Transactional
    public void setLanguage(String username, Locale language) {
        Locale offered = Languages.supported(language);
        users.findByUsernameKey(AppUser.usernameKey(username)).ifPresent(user -> {
            user.setLanguage(offered.getLanguage());
            log.info("User {} reads in {} now", user.getUsername(), offered.getLanguage());
        });
    }

    // --- Password (UC-037 steps 1–2) -----------------------------------------------------------

    /**
     * Main Flow step 2, AF-1, AF-2.
     *
     * @param keptSessionId the session that made the change, which stays logged in (BR-03)
     */
    public PasswordResult changePassword(String username, String current, String password, String repeated,
                                         String keptSessionId) {
        Map<Field, String> errors = new EnumMap<>(Field.class);
        if (StringUtils.isEmpty(current)) {
            errors.put(Field.CURRENT_PASSWORD, Texts.t("account.error.enterCurrentPassword"));
        }
        if (StringUtils.isEmpty(password)) {
            errors.put(Field.NEW_PASSWORD, Texts.t("auth.error.enterPassword"));
        } else {
            rules.passwordError(password).ifPresent(p -> errors.put(Field.NEW_PASSWORD, p));
        }
        if (StringUtils.isEmpty(repeated)) {
            errors.put(Field.REPEATED_PASSWORD, Texts.t("auth.error.repeatPassword"));
        } else if (!repeated.equals(password)) {
            errors.put(Field.REPEATED_PASSWORD, Texts.t("auth.error.passwordsDiffer"));
        }
        if (!errors.isEmpty()) {
            return new PasswordResult.Invalid(errors);
        }
        Mail notice = transaction.execute(status -> {
            AppUser user = users.findByUsernameKey(AppUser.usernameKey(username)).orElseThrow();
            if (!passwordEncoder.matches(current, user.getPasswordHash())) {
                errors.put(Field.CURRENT_PASSWORD, Texts.t("account.error.wrongPassword")); // AF-1
                return null;
            }
            if (passwordEncoder.matches(password, user.getPasswordHash())) {
                errors.put(Field.NEW_PASSWORD, Texts.t("account.error.samePassword")); // BR-02
                return null;
            }
            user.setPasswordHash(passwordEncoder.encode(password));
            Locale lang = language(user);
            return new Mail(user.getEmail(), Texts.t(lang, "mail.passwordChangedByUser.subject"),
                    Texts.t(lang, "mail.passwordChangedByUser.body", user.getUsername(), baseUrl + "/forgot-password"));
        });
        if (notice == null) {
            return new PasswordResult.Invalid(errors);
        }
        int ended = sessions.endSessionsOf(username, keptSessionId);
        log.info("User {} changed their password; ended {} other session(s)", username, ended);
        send(notice, "Password change notice"); // BR-04; AF-7: a failure is only logged
        return new PasswordResult.Changed();
    }

    // --- Email address (UC-037 steps 3–6) ------------------------------------------------------

    /** Main Flow step 4, AF-1 – AF-4, AF-7. */
    public EmailResult requestEmailChange(String username, String newEmail, String password) {
        Map<Field, String> errors = new EnumMap<>(Field.class);
        if (StringUtils.isBlank(newEmail)) {
            errors.put(Field.NEW_EMAIL, Texts.t("auth.error.enterEmail"));
        } else {
            rules.emailError(newEmail).ifPresent(p -> errors.put(Field.NEW_EMAIL, p));
        }
        if (StringUtils.isEmpty(password)) {
            errors.put(Field.EMAIL_PASSWORD, Texts.t("account.error.enterCurrentPassword"));
        }
        if (!errors.isEmpty()) {
            return new EmailResult.Invalid(errors);
        }
        String email = AppUser.normalizeEmail(newEmail);
        Instant now = now();
        Request request = transaction.execute(status -> {
            AppUser user = users.findByUsernameKey(AppUser.usernameKey(username)).orElseThrow();
            if (!passwordEncoder.matches(password, user.getPasswordHash())) {
                return Request.problem(Field.EMAIL_PASSWORD, Texts.t("account.error.wrongPassword")); // AF-1
            }
            if (email.equals(user.getEmail())) {
                return Request.problem(Field.NEW_EMAIL, Texts.t("account.error.sameEmail")); // AF-2
            }
            boolean tooSoon = emailChanges.findTopByUserOrderByCreatedAtDesc(user)
                    .map(last -> last.getCreatedAt().isAfter(now.minus(REQUEST_INTERVAL))).orElse(false);
            if (tooSoon) {
                return Request.TOO_SOON; // AF-4
            }
            if (users.existsByEmail(email)) {
                // AF-3, BR-08: no link; the owner of the address hears of it at most once a day
                boolean warn = users.claimSignupWarning(email, now, now.minus(TAKEN_WARNING_INTERVAL)) > 0;
                return warn ? Request.warning(takenWarning(email)) : Request.SILENT;
            }
            emailChanges.findByUserAndUsedAtIsNullAndInvalidatedAtIsNull(user).forEach(old -> old.setInvalidatedAt(now));
            String token = tokens.newToken();
            EmailChange change = emailChanges.save(new EmailChange(user, email, tokens.hash(token), now,
                    now.plus(LINK_VALIDITY)));
            String url = UriComponentsBuilder.fromUriString(baseUrl).path("/account/confirm-email")
                    .queryParam("token", token).toUriString();
            Locale lang = language(user);
            return Request.link(change.getId(), new Mail(email, Texts.t(lang, "mail.emailChange.link.subject"),
                    Texts.t(lang, "mail.emailChange.link.body", user.getUsername(), url)));
        });
        if (request.errors() != null) {
            return new EmailResult.Invalid(request.errors());
        }
        if (request == Request.TOO_SOON) {
            return new EmailResult.TooSoon();
        }
        if (request.mail() != null && !send(request.mail(), "Email change link")) {
            if (request.changeId() != null) {
                emailChanges.deleteById(request.changeId()); // AF-7: no wait for the next try
                return new EmailResult.MailFailed();
            }
        }
        if (request.changeId() != null) {
            log.info("User {} asked to change their email address; link sent", username);
        }
        return new EmailResult.Sent(email);
    }

    /** Main Flow step 6, AF-5, AF-6. Works without a login (BR-09). */
    public ConfirmResult confirmEmailChange(String token) {
        if (StringUtils.isBlank(token)) {
            return new ConfirmResult.Invalid();
        }
        Instant now = now();
        Confirmed confirmed;
        try {
            confirmed = transaction.execute(status -> {
                EmailChange change = emailChanges.findByTokenHash(tokens.hash(token)).orElse(null);
                if (change == null || change.isSpent()) {
                    return new Confirmed(new ConfirmResult.Invalid(), null);
                }
                if (change.isExpired(now)) {
                    return new Confirmed(new ConfirmResult.Expired(), null);
                }
                change.setUsedAt(now);
                if (users.existsByEmail(change.getNewEmail())) {
                    return new Confirmed(new ConfirmResult.Taken(), null); // AF-6
                }
                AppUser user = change.getUser();
                String old = user.getEmail();
                user.setEmail(change.getNewEmail());
                user.setEmailConfirmedAt(now);
                emailChanges.findByUserAndUsedAtIsNullAndInvalidatedAtIsNull(user).forEach(o -> o.setInvalidatedAt(now));
                users.flush();
                Locale lang = language(user);
                log.info("User {} changed their email address", user.getUsername());
                return new Confirmed(new ConfirmResult.Changed(user.getEmail()),
                        new Mail(old, Texts.t(lang, "mail.emailChange.done.subject"),
                                Texts.t(lang, "mail.emailChange.done.body", user.getUsername(), masked(user.getEmail()))));
            });
        } catch (DataIntegrityViolationException e) {
            // Another account took the address between the check and the update (AF-6).
            transaction.executeWithoutResult(status -> emailChanges.findByTokenHash(tokens.hash(token))
                    .ifPresent(change -> change.setUsedAt(now)));
            return new ConfirmResult.Taken();
        }
        if (confirmed.notice() != null) {
            send(confirmed.notice(), "Email change notice"); // BR-07
        }
        return confirmed.result();
    }

    /** BR-07: "g•••@example.org". */
    static String masked(String email) {
        int at = email.indexOf('@');
        return at <= 0 ? "•••" : email.charAt(0) + "•••" + email.substring(at);
    }

    // --- Internals -----------------------------------------------------------------------------

    private record Mail(String to, String subject, String body) {
    }

    /** What a request for a new address came to, decided in its transaction. */
    private record Request(Map<Field, String> errors, Long changeId, Mail mail) {
        static final Request TOO_SOON = new Request(null, null, null);
        static final Request SILENT = new Request(null, null, null);

        static Request problem(Field field, String message) {
            return new Request(Map.of(field, message), null, null);
        }

        static Request warning(Mail mail) {
            return new Request(null, null, mail);
        }

        static Request link(long changeId, Mail mail) {
            return new Request(null, changeId, mail);
        }
    }

    private record Confirmed(ConfirmResult result, Mail notice) {
    }

    private Mail takenWarning(String email) {
        Locale lang = users.findByEmail(email).map(u -> Languages.of(u.getLanguage())).orElse(null);
        lang = lang == null ? Languages.ENGLISH : lang;
        return new Mail(email, Texts.t(lang, "mail.emailChange.taken.subject"),
                Texts.t(lang, "mail.emailChange.taken.body", baseUrl + "/forgot-password"));
    }

    private Optional<EmailChange> pending(AppUser user) {
        Instant now = now();
        return emailChanges.findByUserAndUsedAtIsNullAndInvalidatedAtIsNull(user).stream()
                .filter(c -> !c.isExpired(now)).findFirst();
    }

    /** UC-036 BR-09: the account's language, else the one the user reads in. */
    private static Locale language(AppUser user) {
        Locale stored = Languages.of(user.getLanguage());
        return stored == null ? Texts.locale() : stored;
    }

    /** @return whether the mail went out */
    private boolean send(Mail mail, String what) {
        try {
            mailer.send(mail.to(), mail.subject(), mail.body());
            return true;
        } catch (MailException e) {
            log.warn("{} could not be sent", what, e);
            return false;
        }
    }

    private Instant now() {
        return Instant.now(clock);
    }
}
