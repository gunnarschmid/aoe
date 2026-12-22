package com.nassoman.aoe.repository.user;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.PasswordReset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Password reset links (UC-030).
 */
public interface PasswordResetRepository extends JpaRepository<PasswordReset, Long> {

    Optional<PasswordReset> findByTokenHash(String tokenHash);

    List<PasswordReset> findByUserAndUsedAtIsNullAndInvalidatedAtIsNull(AppUser user);

    Optional<PasswordReset> findTopByUserOrderByCreatedAtDesc(AppUser user);

    long countByUserAndCreatedAtAfter(AppUser user, Instant after);
}
