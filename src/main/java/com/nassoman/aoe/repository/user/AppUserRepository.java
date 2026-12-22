package com.nassoman.aoe.repository.user;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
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

    /**
     * Deletes player accounts created before the cutoff whose email was never confirmed
     * (UC-028 BR-10). Their confirmation links go with them (ON DELETE CASCADE). Accounts
     * that were confirmed and later disabled are kept.
     */
    @Modifying
    @Query("""
            delete from AppUser u
            where u.enabled = false
              and u.role = com.nassoman.aoe.model.user.Role.PLAYER
              and u.createdAt < :cutoff
              and not exists (select c from EmailConfirmation c where c.user = u and c.usedAt is not null)
            """)
    int deleteUnconfirmedCreatedBefore(@Param("cutoff") Instant cutoff);
}
