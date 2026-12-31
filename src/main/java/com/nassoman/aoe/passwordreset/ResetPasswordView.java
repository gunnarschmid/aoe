package com.nassoman.aoe.passwordreset;

import com.nassoman.aoe.account.AccountRules;
import com.nassoman.aoe.passwordreset.PasswordResetResult.Field;
import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.auth.AnonymousAllowed;

import java.util.List;
import java.util.Map;

/**
 * Opens a password reset link: the new password form and its results (UC-030 Main Flow
 * steps 8–11, AF-6 – AF-9).
 */
@Route(value = "reset-password", autoLayout = false)
@AnonymousAllowed
public class ResetPasswordView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    private final PasswordResetService passwordReset;

    final PasswordField password = new PasswordField();
    final PasswordField repeatedPassword = new PasswordField();
    final Button setPassword = new Button();
    final Paragraph status = new Paragraph();

    private String token;
    private String title;

    public ResetPasswordView(PasswordResetService passwordReset) {
        this.passwordReset = passwordReset;
        title = getTranslation("auth.reset.title");

        password.setLabel(getTranslation("auth.newPassword"));
        repeatedPassword.setLabel(getTranslation("auth.repeatPassword"));
        setPassword.setText(getTranslation("auth.reset.set"));
        password.setHelperText(getTranslation("auth.passwordHelp", AccountRules.PASSWORD_MIN_LENGTH));
        password.setAutocomplete(Autocomplete.NEW_PASSWORD);
        repeatedPassword.setAutocomplete(Autocomplete.NEW_PASSWORD);
        for (PasswordField field : List.of(password, repeatedPassword)) {
            field.setRequiredIndicatorVisible(true);
            field.setManualValidation(true);
            field.setWidthFull();
        }
        setPassword.addThemeVariants(ButtonVariant.PRIMARY);
        setPassword.setWidthFull();
        setPassword.addClickShortcut(Key.ENTER);
        setPassword.addClickListener(e -> submit());
        status.getElement().setAttribute("role", "status");
        status.setVisible(false);
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        token = event.getLocation().getQueryParameters().getParameters()
                .getOrDefault("token", List.of()).stream().findFirst().orElse(null);
        switch (passwordReset.check(token)) {
            case VALID -> showForm();
            case EXPIRED -> showExpired();
            case INVALID -> showInvalid();
        }
    }

    @Override
    public String getPageTitle() {
        return title + " | Ashes of Empire";
    }

    /** Shows a new state: its heading is also the browser tab's title. */
    private void showState(String heading) {
        clearContent();
        title = heading;
        addContent(new H1(heading));
        getUI().ifPresent(ui -> ui.getPage().setTitle(getPageTitle()));
    }

    private void showForm() {
        showState(getTranslation("auth.reset.title"));
        Div form = new Div(password, repeatedPassword, setPassword);
        form.addClassName("public-page-form");
        addContent(new Paragraph(getTranslation("auth.reset.intro")), form);
        password.focus();
    }

    private void submit() {
        switch (passwordReset.resetPassword(token, password.getValue(), repeatedPassword.getValue())) {
            case PasswordResetResult.Invalid invalid -> showErrors(invalid.errors());
            case PasswordResetResult.LinkProblem problem -> {
                if (problem.state() == LinkState.EXPIRED) {
                    showExpired();
                } else {
                    showInvalid();
                }
            }
            case PasswordResetResult.Changed changed -> showChanged(changed.accountActive());
        }
    }

    /** AF-8: errors at the fields; both fields are cleared, so typing starts at the first. */
    private void showErrors(Map<Field, String> errors) {
        show(password, errors.get(Field.PASSWORD));
        show(repeatedPassword, errors.get(Field.REPEATED_PASSWORD));
        password.clear();
        repeatedPassword.clear();
        password.focus();
    }

    private static void show(PasswordField field, String error) {
        field.setInvalid(error != null);
        field.setErrorMessage(error);
    }

    /** Main Flow step 11, AF-9. */
    private void showChanged(boolean accountActive) {
        showState(getTranslation("auth.reset.changed"));
        if (accountActive) {
            Button login = new Button(getTranslation("auth.goToLogin"),
                    e -> getUI().ifPresent(ui -> ui.navigate(LoginView.class)));
            login.addThemeVariants(ButtonVariant.PRIMARY);
            addContent(new Paragraph(getTranslation("auth.reset.changedText")), login);
        } else {
            addContent(new Paragraph(getTranslation("auth.reset.changedInactive")),
                    new Paragraph(getTranslation("auth.reset.inactive")));
        }
    }

    /** AF-6 */
    private void showExpired() {
        showState(getTranslation("auth.confirm.expired"));
        Button sendNew = new Button(getTranslation("auth.confirm.sendNew"));
        sendNew.addThemeVariants(ButtonVariant.PRIMARY);
        sendNew.addClickListener(e -> {
            passwordReset.requestResetForToken(token);
            status.setText(getTranslation(PasswordResetSentView.SENT_AGAIN));
            status.setVisible(true);
            sendNew.setVisible(false);
        });
        status.setVisible(false);
        addContent(new Paragraph(getTranslation("auth.reset.expiredText")), sendNew, status);
    }

    /** AF-7 */
    private void showInvalid() {
        showState(getTranslation("auth.confirm.invalid"));
        addContent(new Paragraph(getTranslation("auth.reset.invalidText")),
                new Paragraph(new RouterLink(getTranslation("auth.reset.requestNew"), ForgotPasswordView.class)));
    }
}
