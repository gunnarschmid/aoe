package com.nassoman.aoe.passwordreset;

import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.auth.AnonymousAllowed;

/**
 * "Check your inbox" after requesting a reset link (UC-030 Main Flow step 6, AF-3 – AF-5).
 * Looks the same whether or not an account matched (BR-02).
 */
@Route(value = "forgot-password/sent", autoLayout = false)
@PageTitle("Check your inbox | Ashes of Empire")
@AnonymousAllowed
public class PasswordResetSentView extends PublicPage implements BeforeEnterObserver {

    static final String SENT_AGAIN = "If an account matches, we have sent a new link.";

    private final PasswordResetService passwordReset;

    final Button sendAgain = new Button("Send again");
    final Paragraph status = new Paragraph();

    private PasswordResetRequest request;

    public PasswordResetSentView(PasswordResetService passwordReset) {
        this.passwordReset = passwordReset;
        status.getElement().setAttribute("role", "status");
        status.setVisible(false);
        sendAgain.addClickListener(e -> sendAgain());
        addContent(new H1("Check your inbox"),
                new Paragraph("If an account matches what you entered, we have sent a link to its email address. "
                        + "Open it to set a new password. The link is valid for 1 hour."),
                new Paragraph("Didn't get the email?"), sendAgain, status,
                new Paragraph(new RouterLink("Back to login", LoginView.class)));
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        request = VaadinSession.getCurrent().getAttribute(PasswordResetRequest.class);
        if (request == null) {
            event.forwardTo(ForgotPasswordView.class);
        }
    }

    /** AF-5: the same answer in every case (BR-02). */
    private void sendAgain() {
        passwordReset.requestReset(request.usernameOrEmail());
        status.setText(SENT_AGAIN);
        status.setVisible(true);
    }
}
