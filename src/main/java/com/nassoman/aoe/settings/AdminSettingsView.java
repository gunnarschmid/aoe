package com.nassoman.aoe.settings;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Switch;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.RolesAllowed;

/**
 * Admin settings (UC-028 AF-10): whether visitors may create accounts.
 */
@Route(value = "admin/settings", autoLayout = false)
@PageTitle("Settings | Ashes of Empire")
@RolesAllowed("ADMIN")
public class AdminSettingsView extends PublicPage {

    final Switch registrationOpen = new Switch("Registration open");
    final Button save = new Button("Save");

    public AdminSettingsView(ApplicationSettingsService settings, AuthenticationContext authentication) {
        registrationOpen.setValue(settings.isRegistrationOpen());
        registrationOpen.setHelperText("When on, visitors can create player accounts themselves.");
        save.addThemeVariants(ButtonVariant.PRIMARY);
        save.addClickListener(e -> {
            settings.setRegistrationOpen(registrationOpen.getValue(), authentication.getPrincipalName().orElseThrow());
            Notification.show("Settings saved");
        });
        Div actions = new Div(save);
        actions.addClassName("public-page-actions");
        // UC-009 BR-03: every page for logged-in users offers "Log out".
        Button logout = new Button("Log out", e -> authentication.logout());
        Div footer = new Div(new RouterLink("Back to start", StartView.class), logout);
        footer.addClassName("public-page-footer");
        addContent(new H1("Settings"), registrationOpen, actions, footer);
    }
}
