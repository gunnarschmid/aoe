package com.nassoman.aoe.profile;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.i18n.Languages;
import com.nassoman.aoe.ui.PublicPage;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.router.BeforeEnterEvent;
import com.vaadin.flow.router.BeforeEnterObserver;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import com.vaadin.flow.spring.security.AuthenticationContext;
import jakarta.annotation.security.PermitAll;

import java.util.Locale;

/**
 * "My account" (UC-036): the user's username and email, and the language they read in.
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
    }

    @Override
    public String getPageTitle() {
        return getTranslation("account.pageTitle");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        clearContent();
        String username = authentication.getPrincipalName().orElseThrow();
        MyAccountService.Account account = accounts.account(username, getLocale()).orElseThrow();

        Div facts = new Div(fact(getTranslation("account.username"), account.username()),
                fact(getTranslation("account.email"), account.email()));
        facts.addClassName("my-account-facts");

        language.setLabel(getTranslation("account.language"));
        language.setItems(Languages.OFFERED); // BR-10
        language.setItemLabelGenerator(Languages::nameOf);
        language.setValue(account.language()); // BR-04: the language in effect
        language.setHelperText(getTranslation("account.languageHelp"));
        language.addValueChangeListener(e -> {
            if (e.getValue() == null || e.getValue().equals(e.getOldValue())) {
                return;
            }
            accounts.setLanguage(username, e.getValue()); // BR-05: at once
            switchTo(e.getValue());
        });

        // UC-009 BR-03: every page for logged-in users offers "Log out".
        Button logout = new Button(getTranslation("common.logOut"), e -> authentication.logout());
        Div footer = new Div(new RouterLink(getTranslation("common.backToStart"), StartView.class), logout);
        footer.addClassName("public-page-footer");
        addContent(new H1(getTranslation("account.title")), facts, language, footer);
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
