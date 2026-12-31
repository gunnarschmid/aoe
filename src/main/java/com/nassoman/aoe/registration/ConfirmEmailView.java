package com.nassoman.aoe.registration;

import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.auth.AnonymousAllowed;

import java.util.List;

/**
 * Opens a confirmation link (UC-028 Main Flow steps 9–10, AF-8, AF-9).
 */
@Route(value = "register/confirm", autoLayout = false)
@AnonymousAllowed
public class ConfirmEmailView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    private final RegistrationService registration;

    final H1 heading = new H1();
    final Paragraph message = new Paragraph();
    final Paragraph status = new Paragraph();

    public ConfirmEmailView(RegistrationService registration) {
        this.registration = registration;
        status.getElement().setAttribute("role", "status");
        status.setVisible(false);
    }

    @Override
    public String getPageTitle() {
        return getTranslation("auth.confirm.pageTitle");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        String token = event.getLocation().getQueryParameters().getParameters()
                .getOrDefault("token", List.of()).stream().findFirst().orElse(null);
        clearContent();
        addContent(heading, message);
        switch (registration.confirm(token)) {
            case CONFIRMED -> {
                heading.setText(getTranslation("auth.confirm.confirmed"));
                message.setText(getTranslation("auth.confirm.confirmedText"));
                addContent(loginButton());
            }
            case ALREADY_CONFIRMED -> {
                heading.setText(getTranslation("auth.confirm.already"));
                message.setText(getTranslation("auth.confirm.alreadyText"));
                addContent(loginButton());
            }
            case EXPIRED -> {
                heading.setText(getTranslation("auth.confirm.expired"));
                message.setText(getTranslation("auth.confirm.expiredText"));
                Button sendNew = new Button(getTranslation("auth.confirm.sendNew"));
                sendNew.addThemeVariants(ButtonVariant.PRIMARY);
                sendNew.addClickListener(e -> sendNewLink(token, sendNew));
                addContent(sendNew, status);
            }
            case INVALID -> {
                heading.setText(getTranslation("auth.confirm.invalid"));
                message.setText(getTranslation("auth.confirm.invalidText"));
                addContent(new Paragraph(new RouterLink(getTranslation("auth.confirm.createAccount"), RegisterView.class)));
            }
        }
    }

    private void sendNewLink(String token, Button sendNew) {
        status.setVisible(true);
        switch (registration.resendForToken(token)) {
            case SENT -> {
                status.setText(getTranslation("auth.confirm.newLinkSent"));
                sendNew.setVisible(false);
            }
            case RATE_LIMITED -> status.setText(getTranslation("auth.pleaseWait"));
            case MAIL_FAILED -> status.setText(getTranslation("auth.mailFailed"));
        }
    }

    private Button loginButton() {
        Button login = new Button(getTranslation("auth.goToLogin"), e -> getUI().ifPresent(ui -> ui.navigate(LoginView.class)));
        login.addThemeVariants(ButtonVariant.PRIMARY);
        return login;
    }
}
