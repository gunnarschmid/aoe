package com.nassoman.aoe.passwordreset;

import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.auth.AnonymousAllowed;

/**
 * "Check your inbox" after requesting a reset link (UC-030 Main Flow step 6, AF-3 – AF-5).
 * Looks the same whether or not an account matched (BR-02).
 */
@Route(value = "forgot-password/sent", autoLayout = false)
@AnonymousAllowed
public class PasswordResetSentView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    /** Key of the answer to "Send again" (BR-02). */
    static final String SENT_AGAIN = "auth.reset.sentAgain";

    private final PasswordResetService passwordReset;

    final Button sendAgain = new Button();
    final Paragraph status = new Paragraph();

    private PasswordResetRequest request;

    public PasswordResetSentView(PasswordResetService passwordReset) {
        this.passwordReset = passwordReset;
        status.getElement().setAttribute("role", "status");
        status.setVisible(false);
        sendAgain.setText(getTranslation("auth.sendAgain"));
        sendAgain.addClickListener(e -> sendAgain());
        addContent(new H1(getTranslation("auth.sent.heading")),
                new Paragraph(getTranslation("auth.reset.sentText")),
                new Paragraph(getTranslation("auth.noEmail")), sendAgain, status,
                new Paragraph(new RouterLink(getTranslation("auth.backToLogin"), LoginView.class)));
    }

    @Override
    public String getPageTitle() {
        return getTranslation("auth.sent.pageTitle");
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
        status.setText(getTranslation(SENT_AGAIN));
        status.setVisible(true);
    }
}
