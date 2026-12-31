package com.nassoman.aoe.profile;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.i18n.Languages;
import com.nassoman.aoe.ui.PublicPage;
import com.nassoman.aoe.account.AccountRules;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextFieldBase;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;

import java.util.Locale;
import java.util.Map;

/**
 * "My account": the user's username and email, the language they read in (UC-036), and
 * changing the password and the email address (UC-037).
 */
@Route(value = "account", autoLayout = false)
@PermitAll
public class MyAccountView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    final Select<Locale> language = new Select<>();

    private final MyAccountService accounts;
    private final AuthenticationContext authentication;

    public MyAccountView(MyAccountService accounts, AuthenticationContext authentication) {
        this.accounts = accounts;
        this.authentication = authentication;
        language.addValueChangeListener(e -> {
            // the first value is the one in effect, set when the page is entered
            if (e.getOldValue() != null && e.getValue() != null && !e.getValue().equals(e.getOldValue())) {
                accounts.setLanguage(username, e.getValue()); // UC-036 BR-05: at once
                switchTo(e.getValue());
            }
        });
        changePassword.addClickListener(e -> submitPassword());
        changeEmail.addClickListener(e -> submitEmail());
    }

    /** The logged-in user, set when the page is entered. */
    private String username;

    @Override
    public String getPageTitle() {
        return getTranslation("account.pageTitle");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        clearContent();
        username = authentication.getPrincipalName().orElseThrow();
        MyAccountService.Account account = accounts.account(username, getLocale()).orElseThrow();

        Div facts = new Div(fact(getTranslation("account.username"), account.username()),
                fact(getTranslation("account.email"), account.email()));
        facts.addClassName("my-account-facts");

        language.setLabel(getTranslation("account.language"));
        language.setItems(Languages.OFFERED); // BR-10
        language.setItemLabelGenerator(Languages::nameOf);
        language.setValue(account.language()); // BR-04: the language in effect
        language.setHelperText(getTranslation("account.languageHelp"));

        // UC-009 BR-03: every page for logged-in users offers "Log out".
        Button logout = new Button(getTranslation("common.logOut"), e -> authentication.logout());
        Div footer = new Div(new RouterLink(getTranslation("common.backToStart"), StartView.class), logout);
        footer.addClassName("public-page-footer");
        addContent(new H1(getTranslation("account.title")), facts, language,
                passwordSection(), emailSection(account.pendingEmail()), footer);
    }

    // --- UC-037 ------------------------------------------------------------------------------

    final PasswordField currentPassword = new PasswordField();
    final PasswordField newPassword = new PasswordField();
    final PasswordField repeatedPassword = new PasswordField();
    final Button changePassword = new Button();
    final EmailField newEmail = new EmailField();
    final PasswordField emailPassword = new PasswordField();
    final Button changeEmail = new Button();
    final Paragraph emailStatus = new Paragraph();

    /** Main Flow steps 1–2. */
    private Div passwordSection() {
        currentPassword.setLabel(getTranslation("account.currentPassword"));
        currentPassword.setAutocomplete(Autocomplete.CURRENT_PASSWORD);
        newPassword.setLabel(getTranslation("account.newPassword"));
        newPassword.setHelperText(getTranslation("auth.passwordHelp", AccountRules.PASSWORD_MIN_LENGTH));
        newPassword.setAutocomplete(Autocomplete.NEW_PASSWORD);
        repeatedPassword.setLabel(getTranslation("account.repeatNewPassword"));
        repeatedPassword.setAutocomplete(Autocomplete.NEW_PASSWORD);
        changePassword.setText(getTranslation("account.changePassword"));
        return section(getTranslation("account.passwordTitle"), currentPassword, newPassword, repeatedPassword,
                changePassword);
    }

    /** Main Flow steps 3–4. */
    private Div emailSection(String pending) {
        newEmail.setLabel(getTranslation("account.newEmail"));
        newEmail.setAutocomplete(Autocomplete.EMAIL);
        emailPassword.setLabel(getTranslation("account.currentPassword"));
        emailPassword.setAutocomplete(Autocomplete.CURRENT_PASSWORD);
        changeEmail.setText(getTranslation("account.changeEmail"));
        emailStatus.addClassName("my-account-status");
        showPending(pending);
        return section(getTranslation("account.emailTitle"), emailStatus, newEmail, emailPassword, changeEmail);
    }

    private void submitPassword() {
        var result = accounts.changePassword(username, currentPassword.getValue(), newPassword.getValue(),
                repeatedPassword.getValue(), VaadinSession.getCurrent().getSession().getId());
        switch (result) {
            case MyAccountService.PasswordResult.Changed changed -> {
                showErrors(Map.of());
                currentPassword.clear();
                newPassword.clear();
                repeatedPassword.clear();
                Notification.show(getTranslation("account.passwordChanged"));
            }
            case MyAccountService.PasswordResult.Invalid invalid -> showErrors(invalid.errors());
        }
    }

    private void submitEmail() {
        switch (accounts.requestEmailChange(username, newEmail.getValue(), emailPassword.getValue())) {
            case MyAccountService.EmailResult.Sent sent -> {
                showErrors(Map.of());
                newEmail.clear();
                emailPassword.clear();
                showPending(sent.newEmail());
                Notification.show(getTranslation("account.emailLinkSent", sent.newEmail()));
            }
            case MyAccountService.EmailResult.Invalid invalid -> showErrors(invalid.errors());
            case MyAccountService.EmailResult.TooSoon tooSoon -> {
                showErrors(Map.of());
                Notification.show(getTranslation("auth.pleaseWait"));
            }
            case MyAccountService.EmailResult.MailFailed failed -> {
                showErrors(Map.of());
                Notification.show(getTranslation("auth.mailFailed"));
            }
        }
    }

    private void showPending(String pending) {
        emailStatus.setVisible(pending != null);
        emailStatus.setText(pending == null ? "" : getTranslation("account.emailPending", pending));
    }

    private void showErrors(Map<MyAccountService.Field, String> errors) {
        show(currentPassword, errors.get(MyAccountService.Field.CURRENT_PASSWORD));
        show(newPassword, errors.get(MyAccountService.Field.NEW_PASSWORD));
        show(repeatedPassword, errors.get(MyAccountService.Field.REPEATED_PASSWORD));
        show(newEmail, errors.get(MyAccountService.Field.NEW_EMAIL));
        show(emailPassword, errors.get(MyAccountService.Field.EMAIL_PASSWORD));
    }

    private static void show(TextFieldBase<?, ?> field, String error) {
        field.setInvalid(error != null);
        field.setErrorMessage(error);
    }

    private static Div section(String title, Component... content) {
        for (Component component : content) {
            if (component instanceof TextFieldBase<?, ?> field) {
                field.setManualValidation(true);
                field.setWidthFull();
            }
        }
        Div form = new Div(content);
        form.addClassName("public-page-form");
        Div section = new Div(new H2(title), form);
        section.addClassName("my-account-section");
        return section;
    }

    /** Main Flow step 4: this UI and the session read in the new language from now on. */
    private void switchTo(Locale chosen) {
        VaadinSession.getCurrent().setLocale(chosen);
        UI ui = UI.getCurrent();
        ui.setLocale(chosen);
        ui.refreshCurrentRoute(true);
        Notification.show(getTranslation("account.languageSaved", Languages.nameOf(chosen)));
    }

    private static Paragraph fact(String label, String value) {
        Span name = new Span(label);
        name.addClassName("my-account-label");
        Span content = new Span(value);
        content.addClassName("public-page-emphasis");
        return new Paragraph(name, content);
    }
}
