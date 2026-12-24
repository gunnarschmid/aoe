package com.nassoman.aoe.repository.user;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.EmailConfirmation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;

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

    /** UC-032 AF-2, BR-07. */
    @Modifying
    @Query("delete from EmailConfirmation c where c.user = :user")
    void deleteByUser(@Param("user") AppUser user);
}
