package com.nassoman.aoe.repository.user;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.EmailChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Pending changes of email addresses (UC-037).
 */
public interface EmailChangeRepository extends JpaRepository<EmailChange, Long> {

    Optional<EmailChange> findByTokenHash(String tokenHash);

    List<EmailChange> findByUserAndUsedAtIsNullAndInvalidatedAtIsNull(AppUser user);

    Optional<EmailChange> findTopByUserOrderByCreatedAtDesc(AppUser user);

    /** UC-032 BR-07: deleting or anonymizing an account removes its pending addresses too. */
    @Modifying
    @Query("delete from EmailChange c where c.user = :user")
    void deleteByUser(@Param("user") AppUser user);
}
