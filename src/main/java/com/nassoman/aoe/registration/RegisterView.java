package com.nassoman.aoe.registration;

import com.nassoman.aoe.account.AccountRules;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.registration.RegistrationResult.Field;
import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.settings.ApplicationSettingsService;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.shared.HasValidationProperties;
import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import com.vaadin.flow.spring.security.AuthenticationContext;

import java.util.Map;

/**
 * Sign-up form (UC-028 Main Flow steps 2–4, AF-1 – AF-4).
 */
@Route(value = "register", autoLayout = false)
@AnonymousAllowed
public class RegisterView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    private final AuthenticationContext authentication;
    private final ApplicationSettingsService settings;
    private final RegistrationService registration;

    final TextField username = new TextField();
    final EmailField email = new EmailField();
    final PasswordField password = new PasswordField();
    final PasswordField repeatedPassword = new PasswordField();
    final Button createAccount = new Button();

    public RegisterView(AuthenticationContext authentication, ApplicationSettingsService settings,
                        RegistrationService registration) {
        this.authentication = authentication;
        this.settings = settings;
        this.registration = registration;
        username.setLabel(getTranslation("auth.username"));
        email.setLabel(getTranslation("auth.email"));
        password.setLabel(getTranslation("auth.password"));
        repeatedPassword.setLabel(getTranslation("auth.repeatPassword"));
        createAccount.setText(getTranslation("auth.createAccount"));
    }

    @Override
    public String getPageTitle() {
        return getTranslation("auth.register.pageTitle");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (authentication.isAuthenticated()) {
            // AF-2. The player dashboard (UC-005) does not exist yet; the start page stands in.
            event.forwardTo(StartView.class);
            return;
        }
        clearContent();
        if (settings.isRegistrationOpen()) {
            showForm();
        } else {
            showClosed();
        }
    }

    private void showClosed() {
        addContent(new H1(getTranslation("auth.createAccount")),
                new Paragraph(getTranslation("auth.register.closed")),
                loginLink());
    }

    private Paragraph loginLink() {
        return new Paragraph(new Text(getTranslation("auth.register.haveAccount") + " "),
                new RouterLink(getTranslation("auth.logIn"), LoginView.class));
    }

    private void showForm() {
        username.setHelperText(getTranslation("auth.register.usernameHelp", AccountRules.USERNAME_MIN_LENGTH,
                AccountRules.USERNAME_MAX_LENGTH));
        username.setMaxLength(AccountRules.USERNAME_MAX_LENGTH);
        username.setAutocomplete(Autocomplete.USERNAME);
        email.setAutocomplete(Autocomplete.EMAIL);
        password.setHelperText(getTranslation("auth.passwordHelp", AccountRules.PASSWORD_MIN_LENGTH));
        password.setAutocomplete(Autocomplete.NEW_PASSWORD);
        repeatedPassword.setAutocomplete(Autocomplete.NEW_PASSWORD);
        for (var field : new com.vaadin.flow.component.textfield.TextFieldBase<?, ?>[] {username, email, password, repeatedPassword}) {
            field.setRequiredIndicatorVisible(true);
            field.setManualValidation(true);
            field.setWidthFull();
        }
        createAccount.addThemeVariants(ButtonVariant.PRIMARY);
        createAccount.setWidthFull();
        createAccount.addClickShortcut(Key.ENTER);
        createAccount.addClickListener(e -> submit());

        Div form = new Div(username, email, password, repeatedPassword, createAccount);
        form.addClassName("public-page-form");
        addContent(new H1(getTranslation("auth.createAccount")), form, loginLink());
        username.focus();
    }

    private void submit() {
        RegistrationResult result = registration.register(new RegistrationForm(
                username.getValue(), email.getValue(), password.getValue(), repeatedPassword.getValue()));
        switch (result) {
            case RegistrationResult.Closed closed -> {
                clearContent();
                showClosed();
            }
            case RegistrationResult.Invalid invalid -> showErrors(invalid.errors());
            case RegistrationResult.Submitted submitted -> {
                VaadinSession.getCurrent().setAttribute(PendingRegistration.class, submitted.pending());
                getUI().ifPresent(ui -> ui.navigate(RegistrationSentView.class));
            }
        }
    }

    /** AF-3, AF-4: errors at the fields; password fields are cleared, the others keep their values. */
    private void showErrors(Map<Field, String> errors) {
        show(username, errors.get(Field.USERNAME));
        show(email, errors.get(Field.EMAIL));
        show(password, errors.get(Field.PASSWORD));
        show(repeatedPassword, errors.get(Field.REPEATED_PASSWORD));
        password.clear();
        repeatedPassword.clear();
        if (errors.containsKey(Field.USERNAME)) {
            username.focus();
        } else if (errors.containsKey(Field.EMAIL)) {
            email.focus();
        } else {
            password.focus();
        }
    }

    private static void show(HasValidationProperties field, String error) {
        field.setInvalid(error != null);
        field.setErrorMessage(error);
    }
}
