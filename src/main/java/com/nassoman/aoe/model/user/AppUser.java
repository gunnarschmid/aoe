package com.nassoman.aoe.model.user;

import com.nassoman.aoe.model.common.AbstractEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.apache.commons.lang3.StringUtils;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Locale;

/**
 * An account (player or game master). Table app_user because USER is reserved.
 * <p>
 * Username and email are unique regardless of case (UC-028 BR-01, BR-02). Because the
 * databases compare text differently, uniqueness is enforced on normalized values:
 * {@code usernameKey} is the lower-case username, and the email is stored trimmed and
 * lower-case. Both are set by the setters.
 */
@Entity
@Table(name = "app_user")
public class AppUser extends AbstractEntity {

    @Column(name = "username", nullable = false, length = 50)
    private String username;

    @Column(name = "username_key", nullable = false, length = 50)
    private String usernameKey;

    /** Null once the account is anonymized (UC-032 BR-07). */
    @Column(name = "password_hash", length = 255)
    private String passwordHash;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role", nullable = false, length = 10)
    private Role role;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /**
     * When the email address was confirmed (UC-028 BR-06, UC-030 BR-06); null while it is not.
     * Tells an account that awaits confirmation apart from one an admin disabled.
     */
    @Column(name = "email_confirmed_at")
    private Instant emailConfirmedAt;

    /** When the owner was last warned about a sign-up with this email (UC-028 BR-12); null if never. */
    @Column(name = "signup_warning_sent_at")
    private Instant signupWarningSentAt;

    /** When the admin deleted an account that had taken part in a game (UC-032 BR-07); null while it is not. */
    @Column(name = "anonymized_at")
    private Instant anonymizedAt;

    /** UC-036 BR-04: the language tag the user reads in ("en", "de"); null follows the browser. */
    @Column(name = "language", length = 10)
    private String language;

    public AppUser() {
        // id is assigned by the database on persist
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getUsername() {
        return username;
    }

    /**
     * Sets the username as the user typed it, and its lower-case key.
     */
    public void setUsername(String username) {
        this.username = username;
        this.usernameKey = usernameKey(username);
    }

    public String getUsernameKey() {
        return usernameKey;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getEmail() {
        return email;
    }

    /**
     * Stores the email trimmed and in lower case.
     */
    public void setEmail(String email) {
        this.email = normalizeEmail(email);
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getEmailConfirmedAt() {
        return emailConfirmedAt;
    }

    public void setEmailConfirmedAt(Instant emailConfirmedAt) {
        this.emailConfirmedAt = emailConfirmedAt;
    }

    /** Whether the account is disabled only because its email has not been confirmed yet. */
    public boolean awaitsEmailConfirmation() {
        return !enabled && emailConfirmedAt == null;
    }

    public Instant getSignupWarningSentAt() {
        return signupWarningSentAt;
    }

    public void setSignupWarningSentAt(Instant signupWarningSentAt) {
        this.signupWarningSentAt = signupWarningSentAt;
    }

    public Instant getAnonymizedAt() {
        return anonymizedAt;
    }

    public boolean isAnonymized() {
        return anonymizedAt != null;
    }

    /** What pages show for the account: its username, or "former player" once it is anonymized (UC-032 BR-07). */
    public String displayName() {
        return isAnonymized() ? FORMER_PLAYER : username;
    }

    /** The email address to show, or null once the account is anonymized. */
    public String displayEmail() {
        return isAnonymized() ? null : email;
    }

    /**
     * UC-032 BR-07: placeholders derived from the id replace username and email, the password is
     * removed and the account can never log in again. The placeholder username contains a space,
     * which registration never allows, so it can never collide with a real account (BR-08).
     */
    public void anonymize(Instant at) {
        setUsername("former player " + getId());
        setEmail("former-player-" + getId() + "@anonymized.invalid");
        passwordHash = null;
        enabled = false;
        anonymizedAt = at;
    }

    public static final String FORMER_PLAYER = "former player";

    /**
     * The key under which a username is unique: the username in lower case.
     */
    public static String usernameKey(String username) {
        return StringUtils.lowerCase(username, Locale.ROOT);
    }

    /**
     * The form in which an email is stored and compared: trimmed and in lower case.
     */
    public static String normalizeEmail(String email) {
        return StringUtils.lowerCase(StringUtils.trim(email), Locale.ROOT);
    }
}
