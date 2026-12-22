package com.nassoman.aoe.registration;

import com.nassoman.aoe.security.LoginView;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import com.nassoman.aoe.ui.PublicPage;

/**
 * "Check your inbox" (UC-028 Main Flow step 7, AF-5 – AF-7).
 */
@Route(value = "register/sent", autoLayout = false)
@PageTitle("Check your inbox | Ashes of Empire")
@AnonymousAllowed
public class RegistrationSentView extends PublicPage implements BeforeEnterObserver {

    private final RegistrationService registration;

    final H1 heading = new H1();
    final Paragraph explanation = new Paragraph();
    final Button sendAgain = new Button("Send again");
    final Paragraph status = new Paragraph();

    private PendingRegistration pending;

    public RegistrationSentView(RegistrationService registration) {
        this.registration = registration;
        status.getElement().setAttribute("role", "status");
        status.setVisible(false);
        sendAgain.addClickListener(e -> sendAgain());
        addContent(heading, explanation, new Paragraph("Didn't get the email?"), sendAgain, status,
                new Paragraph(new RouterLink("Back to login", LoginView.class)));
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
            heading.setText("Check your inbox");
            explanation.add(new Text("We have sent a confirmation link to "), emphasized(pending.email()),
                    new Text(". Click it to activate your account. The link is valid for 24 hours."));
        } else {
            heading.setText("Email not sent");
            explanation.add(new Text("We could not send the confirmation email. Please try again later."));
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
                status.setText("We have sent a new link.");
                pending = pending.withMailSent(true);
                VaadinSession.getCurrent().setAttribute(PendingRegistration.class, pending);
                showState();
            }
            case RATE_LIMITED -> status.setText("Please wait before requesting another email.");
            case MAIL_FAILED -> status.setText("We could not send the email. Please try again later.");
        }
    }
}
