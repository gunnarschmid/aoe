package com.nassoman.aoe.mail;

import org.springframework.mail.MailException;

/**
 * Sends plain-text emails to users (UC-028).
 */
public interface Mailer {

    /**
     * @throws MailException if the mail server rejects the message or cannot be reached
     */
    void send(String to, String subject, String body);
}
