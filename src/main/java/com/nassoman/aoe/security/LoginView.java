package com.nassoman.aoe.security;

import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.orderedlayout.FlexComponent;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;

/**
 * Login page (UC-001). Spring Security processes the form POST to {@code /login};
 * after a failed attempt it redirects back with {@code ?error}.
 * <p>
 * Minimal version: the messages of UC-001 AF-1/AF-2 and the "Create account" link of
 * UC-028 are added when those use cases are implemented.
 */
@Route(value = "login", autoLayout = false)
@PageTitle("Login | Ashes of Empire")
public class LoginView extends Main implements BeforeEnterObserver {

    private final LoginForm login = new LoginForm();

    public LoginView() {
        login.setAction("login");
        login.setForgotPasswordButtonVisible(false); // no password reset yet

        VerticalLayout layout = new VerticalLayout(login);
        layout.setAlignItems(FlexComponent.Alignment.CENTER);
        layout.setJustifyContentMode(FlexComponent.JustifyContentMode.CENTER);
        layout.setSizeFull();

        add(layout);
        setSizeFull();
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        login.setError(event.getLocation().getQueryParameters().getParameters().containsKey("error"));
    }
}
