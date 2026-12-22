package com.nassoman.aoe.registration;

import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.auth.AnonymousAllowed;

import java.util.List;

/**
 * Opens a confirmation link (UC-028 Main Flow steps 9–10, AF-8, AF-9).
 */
@Route(value = "register/confirm", autoLayout = false)
@PageTitle("Confirm email | Ashes of Empire")
@AnonymousAllowed
public class ConfirmEmailView extends PublicPage implements BeforeEnterObserver {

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
    public void beforeEnter(BeforeEnterEvent event) {
        String token = event.getLocation().getQueryParameters().getParameters()
                .getOrDefault("token", List.of()).stream().findFirst().orElse(null);
        clearContent();
        addContent(heading, message);
        switch (registration.confirm(token)) {
            case CONFIRMED -> {
                heading.setText("Account confirmed");
                message.setText("Your account is ready. You can log in now.");
                addContent(loginButton());
            }
            case ALREADY_CONFIRMED -> {
                heading.setText("Already confirmed");
                message.setText("Your account is already confirmed.");
                addContent(loginButton());
            }
            case EXPIRED -> {
                heading.setText("Link expired");
                message.setText("This link has expired.");
                Button sendNew = new Button("Send a new link");
                sendNew.addThemeVariants(ButtonVariant.PRIMARY);
                sendNew.addClickListener(e -> sendNewLink(token, sendNew));
                addContent(sendNew, status);
            }
            case INVALID -> {
                heading.setText("Link not valid");
                message.setText("This link is not valid. It may be incomplete or replaced by a newer one.");
                addContent(new Paragraph(new RouterLink("Create an account", RegisterView.class)));
            }
        }
    }

    private void sendNewLink(String token, Button sendNew) {
        status.setVisible(true);
        switch (registration.resendForToken(token)) {
            case SENT -> {
                status.setText("We have sent a new link. Please check your inbox.");
                sendNew.setVisible(false);
            }
            case RATE_LIMITED -> status.setText("Please wait before requesting another email.");
            case MAIL_FAILED -> status.setText("We could not send the email. Please try again later.");
        }
    }

    private Button loginButton() {
        Button login = new Button("Go to login", e -> getUI().ifPresent(ui -> ui.navigate(LoginView.class)));
        login.addThemeVariants(ButtonVariant.PRIMARY);
        return login;
    }
}
