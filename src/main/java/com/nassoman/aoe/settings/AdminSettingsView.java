package com.nassoman.aoe.settings;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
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

    public static final String SAVED_OPEN = "Registration is open: visitors can create accounts.";
    public static final String SAVED_CLOSED = "Registration is closed: visitors cannot create accounts.";

    final Switch registrationOpen = new Switch("Registration open");

    public AdminSettingsView(ApplicationSettingsService settings, AuthenticationContext authentication) {
        registrationOpen.setValue(settings.isRegistrationOpen());
        registrationOpen.setHelperText("When on, visitors can create accounts themselves. Takes effect as soon as you switch it.");
        // Saved at once: a separate Save button let the switch show "off" while registration stayed open.
        registrationOpen.addValueChangeListener(e -> {
            settings.setRegistrationOpen(e.getValue(), authentication.getPrincipalName().orElseThrow());
            Notification.show(e.getValue() ? SAVED_OPEN : SAVED_CLOSED);
        });
        // UC-009 BR-03: every page for logged-in users offers "Log out".
        Button logout = new Button("Log out", e -> authentication.logout());
        Div footer = new Div(new RouterLink("Back to start", StartView.class), logout);
        footer.addClassName("public-page-footer");
        addContent(new H1("Settings"), registrationOpen, footer);
    }
}
