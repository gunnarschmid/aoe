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
import com.vaadin.flow.router.HasDynamicTitle;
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
public class LoginView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    private final AuthenticationContext authentication;
    private final ApplicationSettingsService settings;
    private final RegistrationService registration;

    /** Query parameter of the login page right after a logout (UC-009). */
    public static final String LOGGED_OUT = "logout";

    final Paragraph loggedOut = new Paragraph();
    final LoginForm login = new LoginForm();
    final Paragraph createAccount = new Paragraph();
    final Button sendConfirmation = new Button();
    final Paragraph status = new Paragraph();

    public LoginView(AuthenticationContext authentication, ApplicationSettingsService settings,
                     RegistrationService registration) {
        this.authentication = authentication;
        this.settings = settings;
        this.registration = registration;
        loggedOut.setText(getTranslation("auth.login.loggedOut"));
        createAccount.add(new Text(getTranslation("auth.login.newHere") + " "),
                new RouterLink(getTranslation("auth.createAccount"), RegisterView.class));
        sendConfirmation.setText(getTranslation("auth.login.sendConfirmation"));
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
            i18n.getErrorMessage().setTitle(getTranslation("auth.login.unconfirmedTitle"));
            i18n.getErrorMessage().setMessage(getTranslation("auth.login.unconfirmedMessage"));
            sendConfirmation.setVisible(true);
        } else {
            i18n.getErrorMessage().setTitle(getTranslation("auth.login.inactiveTitle"));
            i18n.getErrorMessage().setMessage(getTranslation("auth.reset.inactive"));
        }
        login.setI18n(i18n);
        login.setError(true);
    }

    @Override
    public String getPageTitle() {
        return getTranslation("auth.login.pageTitle");
    }

    /** The login form's texts in the language in effect (UC-036). */
    private LoginI18n i18n() {
        LoginI18n i18n = LoginI18n.createDefault();
        i18n.getForm().setTitle(getTranslation("auth.logIn"));
        i18n.getForm().setUsername(getTranslation("auth.username"));
        i18n.getForm().setPassword(getTranslation("auth.password"));
        i18n.getForm().setSubmit(getTranslation("auth.logIn"));
        i18n.getForm().setForgotPassword(getTranslation("auth.login.forgotPassword"));
        i18n.getErrorMessage().setTitle(getTranslation("auth.login.errorTitle"));
        i18n.getErrorMessage().setMessage(getTranslation("auth.login.errorMessage"));
        i18n.getErrorMessage().setUsername(getTranslation("auth.login.usernameRequired"));
        i18n.getErrorMessage().setPassword(getTranslation("auth.login.passwordRequired"));
        return i18n;
    }

    private void sendConfirmation() {
        String username = disabledUsername();
        status.setVisible(true);
        switch (username == null ? null : registration.resendForUsername(username)) {
            case SENT -> {
                status.setText(getTranslation("auth.confirm.newLinkSent"));
                sendConfirmation.setVisible(false);
            }
            case RATE_LIMITED -> status.setText(getTranslation("auth.pleaseWait"));
            case MAIL_FAILED -> status.setText(getTranslation("auth.mailFailed"));
            case null -> status.setText(getTranslation("auth.login.again"));
        }
    }

    private static String disabledUsername() {
        WrappedSession session = VaadinSession.getCurrent().getSession();
        return session == null ? null : (String) session.getAttribute(LoginFailureHandler.DISABLED_USERNAME);
    }
}
