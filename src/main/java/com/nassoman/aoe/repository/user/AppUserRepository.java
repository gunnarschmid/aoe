package com.nassoman.aoe.repository.user;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Users (players and game masters).
 * <p>
 * Username and email lookups ignore case: pass the value as typed through
 * {@link AppUser#usernameKey(String)} or {@link AppUser#normalizeEmail(String)}.
 */
public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsernameKey(String usernameKey);

    boolean existsByUsernameKey(String usernameKey);

    Optional<AppUser> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByRole(Role role);

    /** Accounts that can be made game master (UC-031 BR-02). */
    List<AppUser> findByRoleAndEnabledTrueAndEmailConfirmedAtIsNotNullOrderByUsernameKey(Role role);

    /**
     * Deletes user accounts created before the cutoff whose email was never confirmed
     * (UC-028 BR-10). Their confirmation links go with them (ON DELETE CASCADE). Accounts
     * that were confirmed and later disabled are kept.
     */
    @Modifying
    @Query("""
            delete from AppUser u
            where u.enabled = false
              and u.role = com.nassoman.aoe.model.user.Role.USER
              and u.createdAt < :cutoff
              and u.emailConfirmedAt is null
            """)
    int deleteUnconfirmedCreatedBefore(@Param("cutoff") Instant cutoff);

    /**
     * Records a sign-up warning for the account with this email, unless one was sent at or
     * after the cutoff (UC-028 BR-12). A single conditional update, so concurrent sign-up
     * attempts cannot both claim the warning.
     *
     * @return 1 if the warning may be sent now, 0 otherwise
     */
    @Modifying
    @Query("""
            update AppUser u
            set u.signupWarningSentAt = :now
            where u.email = :email
              and (u.signupWarningSentAt is null or u.signupWarningSentAt < :cutoff)
            """)
    int claimSignupWarning(@Param("email") String email, @Param("now") Instant now, @Param("cutoff") Instant cutoff);

    /** UC-032 Main Flow step 1: the accounts the admin manages. */
    List<AppUser> findByRoleOrderByUsernameKey(Role role);
}
