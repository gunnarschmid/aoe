package com.nassoman.aoe.account;

import com.nassoman.aoe.i18n.Texts;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The rules every account must follow, whether created by self sign-up (UC-028 BR-01 – BR-03)
 * or as the initial admin (UC-029 BR-02). Each check returns the problem, or empty if the
 * value is fine: as an English fragment for the operator's configuration errors
 * ({@code usernameProblem} …), or as a sentence in the user's language for a form field
 * ({@code usernameError} …, UC-036).
 */
@Component
public class AccountRules {

    public static final int USERNAME_MIN_LENGTH = 3;
    public static final int USERNAME_MAX_LENGTH = 20;
    public static final int PASSWORD_MIN_LENGTH = 10;

    private static final Pattern USERNAME = Pattern.compile(
            "[A-Za-z0-9_-]{" + USERNAME_MIN_LENGTH + "," + USERNAME_MAX_LENGTH + "}");

    private enum Problem {
        EMPTY("must not be empty", "empty"),
        USERNAME_FORMAT("must be " + USERNAME_MIN_LENGTH + "–" + USERNAME_MAX_LENGTH
                + " characters of letters A–Z, digits, '-' and '_'", "format"),
        EMAIL_INVALID("is not a valid email address", "invalid"),
        PASSWORD_SHORT("must be at least " + PASSWORD_MIN_LENGTH + " characters long", "short");

        private final String fragment;
        private final String key;

        Problem(String fragment, String key) {
            this.fragment = fragment;
            this.key = key;
        }
    }

    public Optional<String> usernameProblem(String username) {
        return username(username).map(p -> p.fragment);
    }

    /** E.g. "Username must be 3–20 characters …", in the language in effect. */
    public Optional<String> usernameError(String username) {
        return username(username).map(p -> Texts.t("auth.error.username." + p.key, USERNAME_MIN_LENGTH,
                USERNAME_MAX_LENGTH));
    }

    /**
     * Checks the email after trimming it (UC-028 BR-02).
     */
    public Optional<String> emailProblem(String email) {
        return email(email).map(p -> p.fragment);
    }

    /** E.g. "This is not a valid email address.", in the language in effect. */
    public Optional<String> emailError(String email) {
        return email(email).map(p -> Texts.t("auth.error.email." + p.key));
    }

    public Optional<String> passwordProblem(String password) {
        return password(password).map(p -> p.fragment);
    }

    /** E.g. "Password must be at least 10 characters long.", in the language in effect. */
    public Optional<String> passwordError(String password) {
        return password(password).map(p -> Texts.t("auth.error.password." + p.key, PASSWORD_MIN_LENGTH));
    }

    private static Optional<Problem> username(String username) {
        if (StringUtils.isBlank(username)) {
            return Optional.of(Problem.EMPTY);
        }
        if (!USERNAME.matcher(username).matches()) {
            return Optional.of(Problem.USERNAME_FORMAT);
        }
        return Optional.empty();
    }

    private static Optional<Problem> email(String email) {
        String trimmed = StringUtils.trim(email);
        if (StringUtils.isEmpty(trimmed)) {
            return Optional.of(Problem.EMPTY);
        }
        try {
            new InternetAddress(trimmed, true).validate();
            if (!trimmed.contains("@")) {
                return Optional.of(Problem.EMAIL_INVALID);
            }
            return Optional.empty();
        } catch (AddressException e) {
            return Optional.of(Problem.EMAIL_INVALID);
        }
    }

    private static Optional<Problem> password(String password) {
        if (StringUtils.isEmpty(password)) {
            return Optional.of(Problem.EMPTY);
        }
        if (password.length() < PASSWORD_MIN_LENGTH) {
            return Optional.of(Problem.PASSWORD_SHORT);
        }
        return Optional.empty();
    }
}
