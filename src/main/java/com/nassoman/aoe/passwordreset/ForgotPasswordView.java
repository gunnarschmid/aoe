package com.nassoman.aoe.passwordreset;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.textfield.Autocomplete;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.server.auth.AnonymousAllowed;
import com.vaadin.flow.spring.security.AuthenticationContext;
import org.apache.commons.lang3.StringUtils;

/**
 * Request form for a password reset link (UC-030 Main Flow steps 2–3, AF-1, AF-2).
 */
@Route(value = "forgot-password", autoLayout = false)
@AnonymousAllowed
public class ForgotPasswordView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    private final AuthenticationContext authentication;
    private final PasswordResetService passwordReset;

    final TextField usernameOrEmail = new TextField();
    final Button sendLink = new Button();

    public ForgotPasswordView(AuthenticationContext authentication, PasswordResetService passwordReset) {
        this.authentication = authentication;
        this.passwordReset = passwordReset;

        usernameOrEmail.setLabel(getTranslation("auth.usernameOrEmail"));
        sendLink.setText(getTranslation("auth.forgot.send"));
        usernameOrEmail.setAutocomplete(Autocomplete.USERNAME);
        usernameOrEmail.setRequiredIndicatorVisible(true);
        usernameOrEmail.setManualValidation(true);
        usernameOrEmail.setWidthFull();
        sendLink.addThemeVariants(ButtonVariant.PRIMARY);
        sendLink.setWidthFull();
        sendLink.addClickShortcut(Key.ENTER);
        sendLink.addClickListener(e -> submit());

        Div form = new Div(usernameOrEmail, sendLink);
        form.addClassName("public-page-form");
        addContent(new H1(getTranslation("auth.forgot.title")),
                new Paragraph(getTranslation("auth.forgot.intro")),
                form,
                new Paragraph(new RouterLink(getTranslation("auth.backToLogin"), LoginView.class)));
    }

    @Override
    public String getPageTitle() {
        return getTranslation("auth.forgot.pageTitle");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        if (authentication.isAuthenticated()) {
            // AF-1. The player dashboard (UC-005) does not exist yet; the start page stands in.
            event.forwardTo(StartView.class);
            return;
        }
        usernameOrEmail.focus();
    }

    private void submit() {
        String input = StringUtils.trim(usernameOrEmail.getValue());
        if (StringUtils.isEmpty(input)) {
            // AF-2
            usernameOrEmail.setErrorMessage(getTranslation("auth.forgot.enter"));
            usernameOrEmail.setInvalid(true);
            usernameOrEmail.focus();
            return;
        }
        passwordReset.requestReset(input);
        VaadinSession.getCurrent().setAttribute(PasswordResetRequest.class, new PasswordResetRequest(input));
        getUI().ifPresent(ui -> ui.navigate(PasswordResetSentView.class));
    }
}
