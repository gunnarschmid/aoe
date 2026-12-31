package com.nassoman.aoe.settings;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Switch;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.RolesAllowed;

/**
 * Admin settings (UC-028 AF-10): whether visitors may create accounts.
 */
@Route(value = "admin/settings", autoLayout = false)
@RolesAllowed("ADMIN")
public class AdminSettingsView extends PublicPage implements HasDynamicTitle {

    /** Keys of the notifications after the switch was flipped. */
    public static final String SAVED_OPEN = "auth.settings.savedOpen";
    public static final String SAVED_CLOSED = "auth.settings.savedClosed";

    final Switch registrationOpen = new Switch();

    public AdminSettingsView(ApplicationSettingsService settings, AuthenticationContext authentication) {
        registrationOpen.setLabel(getTranslation("auth.settings.registrationOpen"));
        registrationOpen.setValue(settings.isRegistrationOpen());
        registrationOpen.setHelperText(getTranslation("auth.settings.registrationHelp"));
        // Saved at once: a separate Save button let the switch show "off" while registration stayed open.
        registrationOpen.addValueChangeListener(e -> {
            settings.setRegistrationOpen(e.getValue(), authentication.getPrincipalName().orElseThrow());
            Notification.show(getTranslation(e.getValue() ? SAVED_OPEN : SAVED_CLOSED));
        });
        // UC-009 BR-03: every page for logged-in users offers "Log out".
        Button logout = new Button(getTranslation("common.logOut"), e -> authentication.logout());
        Div footer = new Div(new RouterLink(getTranslation("common.backToStart"), StartView.class), logout);
        footer.addClassName("public-page-footer");
        addContent(new H1(getTranslation("auth.settings.title")), registrationOpen, footer);
    }

    @Override
    public String getPageTitle() {
        return getTranslation("auth.settings.pageTitle");
    }
}
