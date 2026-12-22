package com.nassoman.aoe.repository.user;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.EmailConfirmation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Email confirmation links (UC-028).
 */
public interface EmailConfirmationRepository extends JpaRepository<EmailConfirmation, Long> {

    Optional<EmailConfirmation> findByTokenHash(String tokenHash);

    List<EmailConfirmation> findByUserAndUsedAtIsNullAndInvalidatedAtIsNull(AppUser user);

    Optional<EmailConfirmation> findTopByUserOrderByCreatedAtDesc(AppUser user);

    long countByUserAndCreatedAtAfter(AppUser user, Instant after);

    boolean existsByUserAndUsedAtIsNotNull(AppUser user);
}
