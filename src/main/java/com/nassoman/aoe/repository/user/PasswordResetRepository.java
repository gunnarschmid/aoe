package com.nassoman.aoe.repository.user;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.PasswordReset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;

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

    /** UC-032 BR-07. */
    @Modifying
    @Query("delete from PasswordReset r where r.user = :user")
    void deleteByUser(@Param("user") AppUser user);
}
