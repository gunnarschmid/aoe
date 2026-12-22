package com.nassoman.aoe.registration;

import java.io.Serializable;

/**
 * What the "Check your inbox" page knows about a sign-up. {@code userId} is null when the
 * email address was already registered (AF-5); the page looks the same in both cases (BR-08).
 *
 * @param userId    the new account, or null
 * @param email     the normalized email address the visitor entered
 * @param mailSent  false if the confirmation email could not be sent (AF-6)
 */
public record PendingRegistration(Long userId, String email, boolean mailSent) implements Serializable {

    public PendingRegistration withMailSent(boolean sent) {
        return new PendingRegistration(userId, email, sent);
    }
}
