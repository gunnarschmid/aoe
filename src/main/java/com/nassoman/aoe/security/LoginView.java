package com.nassoman.aoe.security;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.passwordreset.ForgotPasswordView;
import com.nassoman.aoe.registration.RegisterView;
import com.nassoman.aoe.registration.RegistrationService;
import com.nassoman.aoe.settings.ApplicationSettingsService;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.login.LoginI18n;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.WrappedSession;
import com.vaadin.flow.spring.security.AuthenticationContext;

import java.util.Map;
import java.util.List;

/**
 * Login page (UC-001). Spring Security processes the form POST to {@code /login} and comes
 * back with {@code ?error} or {@code ?disabled} ({@link LoginFailureHandler}). After a
 * logout, Spring Security shows it with {@code ?logout} and the note "You have been logged
 * out." (UC-009).
 * <p>
 * Offers "Create account" while registration is open, a new confirmation link to an
 * account that has not confirmed its email yet (UC-028 BR-06), and "Forgot password?"
 * (UC-030).
 */
@Route(value = "login", autoLayout = false)
@PageTitle("Login | Ashes of Empire")
public class LoginView extends PublicPage implements BeforeEnterObserver {

    private final AuthenticationContext authentication;
    private final ApplicationSettingsService settings;
    private final RegistrationService registration;

    /** Query parameter of the login page right after a logout (UC-009). */
    public static final String LOGGED_OUT = "logout";

    final Paragraph loggedOut = new Paragraph("You have been logged out.");
    final LoginForm login = new LoginForm();
    final Paragraph createAccount = new Paragraph(new Text("New here? "), new RouterLink("Create account", RegisterView.class));
    final Button sendConfirmation = new Button("Send a new confirmation link");
    final Paragraph status = new Paragraph();

    public LoginView(AuthenticationContext authentication, ApplicationSettingsService settings,
                     RegistrationService registration) {
        this.authentication = authentication;
        this.settings = settings;
        this.registration = registration;
        login.setAction("login");
        login.setI18n(i18n());
        login.setForgotPasswordButtonVisible(true);
        login.addForgotPasswordListener(e -> getUI().ifPresent(ui -> ui.navigate(ForgotPasswordView.class)));
        sendConfirmation.setVisible(false);
        sendConfirmation.addClickListener(e -> sendConfirmation());
        status.getElement().setAttribute("role", "status");
        status.setVisible(false);
        loggedOut.addClassNames("login-note", "aura-accent-green", "aura-surface");
        loggedOut.getElement().setAttribute("role", "status");
        addContent(loggedOut, login, sendConfirmation, status, createAccount);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (authentication.isAuthenticated()) {
            // AF-6
            event.forwardTo(StartView.class);
            return;
        }
        Map<String, List<String>> parameters = event.getLocation().getQueryParameters().getParameters();
        createAccount.setVisible(settings.isRegistrationOpen());
        loggedOut.setVisible(parameters.containsKey(LOGGED_OUT));
        if (parameters.containsKey("disabled")) {
            showDisabled();
        } else {
            login.setError(parameters.containsKey("error"));
        }
    }

    private void showDisabled() {
        LoginI18n i18n = i18n();
        String username = disabledUsername();
        if (username != null && registration.awaitsConfirmation(username)) {
            i18n.getErrorMessage().setTitle("Email not confirmed");
            i18n.getErrorMessage().setMessage("Confirm your email address with the link we sent you, then log in.");
            sendConfirmation.setVisible(true);
        } else {
            i18n.getErrorMessage().setTitle("Account not active");
            i18n.getErrorMessage().setMessage("Your account is not active. Contact the administrator.");
        }
        login.setI18n(i18n);
        login.setError(true);
    }

    private static LoginI18n i18n() {
        LoginI18n i18n = LoginI18n.createDefault();
        i18n.getForm().setForgotPassword("Forgot password?");
        return i18n;
    }

    private void sendConfirmation() {
        String username = disabledUsername();
        status.setVisible(true);
        switch (username == null ? null : registration.resendForUsername(username)) {
            case SENT -> {
                status.setText("We have sent a new link. Please check your inbox.");
                sendConfirmation.setVisible(false);
            }
            case RATE_LIMITED -> status.setText("Please wait before requesting another email.");
            case MAIL_FAILED -> status.setText("We could not send the email. Please try again later.");
            case null -> status.setText("Please log in again first.");
        }
    }

    private static String disabledUsername() {
        WrappedSession session = VaadinSession.getCurrent().getSession();
        return session == null ? null : (String) session.getAttribute(LoginFailureHandler.DISABLED_USERNAME);
    }
}
