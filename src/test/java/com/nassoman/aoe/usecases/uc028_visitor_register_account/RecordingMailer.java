package com.nassoman.aoe.usecases.uc028_visitor_register_account;

import com.nassoman.aoe.mail.Mailer;
import org.springframework.mail.MailSendException;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Test double for the mail server: records sent emails, or fails like a server that is down.
 */
public class RecordingMailer implements Mailer {

    public record Mail(String to, String subject, String body) {
    }

    private final List<Mail> sent = new CopyOnWriteArrayList<>();
    private volatile boolean failing;

    @Override
    public void send(String to, String subject, String body) {
        if (failing) {
            throw new MailSendException("Mail server not reachable");
        }
        sent.add(new Mail(to, subject, body));
    }

    public List<Mail> sent() {
        return List.copyOf(sent);
    }

    public Mail last() {
        return sent.getLast();
    }

    public void setFailing(boolean failing) {
        this.failing = failing;
    }

    public void reset() {
        sent.clear();
        failing = false;
    }
}
