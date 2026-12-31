package com.nassoman.aoe.registration;

import com.nassoman.aoe.security.LoginView;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import com.nassoman.aoe.ui.PublicPage;

/**
 * "Check your inbox" (UC-028 Main Flow step 7, AF-5 – AF-7).
 */
@Route(value = "register/sent", autoLayout = false)
@AnonymousAllowed
public class RegistrationSentView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    private final RegistrationService registration;

    final H1 heading = new H1();
    final Paragraph explanation = new Paragraph();
    final Button sendAgain = new Button();
    final Paragraph status = new Paragraph();

    private PendingRegistration pending;

    public RegistrationSentView(RegistrationService registration) {
        this.registration = registration;
        status.getElement().setAttribute("role", "status");
        status.setVisible(false);
        sendAgain.setText(getTranslation("auth.sendAgain"));
        sendAgain.addClickListener(e -> sendAgain());
        addContent(heading, explanation, new Paragraph(getTranslation("auth.noEmail")), sendAgain, status,
                new Paragraph(new RouterLink(getTranslation("auth.backToLogin"), LoginView.class)));
    }

    @Override
    public String getPageTitle() {
        return getTranslation("auth.sent.pageTitle");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        pending = VaadinSession.getCurrent().getAttribute(PendingRegistration.class);
        if (pending == null) {
            event.forwardTo(RegisterView.class);
            return;
        }
        showState();
    }

    private void showState() {
        explanation.removeAll();
        if (pending.mailSent()) {
            heading.setText(getTranslation("auth.sent.heading"));
            explanation.add(new Text(getTranslation("auth.sent.before")), emphasized(pending.email()),
                    new Text(getTranslation("auth.sent.after")));
        } else {
            heading.setText(getTranslation("auth.sent.notSent"));
            explanation.add(new Text(getTranslation("auth.sent.notSentText")));
        }
    }

    private static Span emphasized(String text) {
        Span span = new Span(text);
        span.addClassName("public-page-emphasis");
        return span;
    }

    private void sendAgain() {
        ResendResult result = registration.resend(pending);
        status.setVisible(true);
        switch (result) {
            case SENT -> {
                status.setText(getTranslation("auth.sent.newLink"));
                pending = pending.withMailSent(true);
                VaadinSession.getCurrent().setAttribute(PendingRegistration.class, pending);
                showState();
            }
            case RATE_LIMITED -> status.setText(getTranslation("auth.pleaseWait"));
            case MAIL_FAILED -> status.setText(getTranslation("auth.mailFailed"));
        }
    }
}
