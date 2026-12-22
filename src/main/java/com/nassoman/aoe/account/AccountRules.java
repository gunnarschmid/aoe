package com.nassoman.aoe.account;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The rules every account must follow, whether created by self sign-up (UC-028 BR-01 – BR-03)
 * or as the initial admin (UC-029 BR-02). Each check returns the problem, or empty if the
 * value is fine.
 */
@Component
public class AccountRules {

    public static final int USERNAME_MIN_LENGTH = 3;
    public static final int USERNAME_MAX_LENGTH = 20;
    public static final int PASSWORD_MIN_LENGTH = 10;

    private static final Pattern USERNAME = Pattern.compile(
            "[A-Za-z0-9_-]{" + USERNAME_MIN_LENGTH + "," + USERNAME_MAX_LENGTH + "}");

    public Optional<String> usernameProblem(String username) {
        if (StringUtils.isBlank(username)) {
            return Optional.of("must not be empty");
        }
        if (!USERNAME.matcher(username).matches()) {
            return Optional.of("must be " + USERNAME_MIN_LENGTH + "–" + USERNAME_MAX_LENGTH
                    + " characters of letters A–Z, digits, '-' and '_'");
        }
        return Optional.empty();
    }

    /**
     * Checks the email after trimming it (UC-028 BR-02).
     */
    public Optional<String> emailProblem(String email) {
        String trimmed = StringUtils.trim(email);
        if (StringUtils.isEmpty(trimmed)) {
            return Optional.of("must not be empty");
        }
        try {
            new InternetAddress(trimmed, true).validate();
            if (!trimmed.contains("@")) {
                return Optional.of("is not a valid email address");
            }
            return Optional.empty();
        } catch (AddressException e) {
            return Optional.of("is not a valid email address");
        }
    }

    public Optional<String> passwordProblem(String password) {
        if (StringUtils.isEmpty(password)) {
            return Optional.of("must not be empty");
        }
        if (password.length() < PASSWORD_MIN_LENGTH) {
            return Optional.of("must be at least " + PASSWORD_MIN_LENGTH + " characters long");
        }
        return Optional.empty();
    }
}
