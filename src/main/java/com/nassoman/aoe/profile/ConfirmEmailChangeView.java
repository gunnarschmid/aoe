package com.nassoman.aoe.profile;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.ui.PublicPage;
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
 * UC-037 Main Flow step 6, AF-5, AF-6: the link sent to the new email address. It works without
 * a login (BR-09).
 */
@Route(value = "account/confirm-email", autoLayout = false)
@AnonymousAllowed
public class ConfirmEmailChangeView extends PublicPage implements BeforeEnterObserver, HasDynamicTitle {

    private final MyAccountService accounts;

    public ConfirmEmailChangeView(MyAccountService accounts) {
        this.accounts = accounts;
    }

    @Override
    public String getPageTitle() {
        return getTranslation("account.confirm.pageTitle");
    }

    @Override
    public void beforeEnter(BeforeEnterEvent event) {
        String token = event.getLocation().getQueryParameters().getParameters()
                .getOrDefault("token", List.of()).stream().findFirst().orElse(null);
        clearContent();
        H1 heading = new H1();
        Paragraph message = new Paragraph();
        switch (accounts.confirmEmailChange(token)) {
            case MyAccountService.ConfirmResult.Changed changed -> {
                heading.setText(getTranslation("account.confirm.changed"));
                message.setText(getTranslation("account.confirm.changedText", changed.email()));
            }
            case MyAccountService.ConfirmResult.Expired expired -> {
                heading.setText(getTranslation("account.confirm.expired"));
                message.setText(getTranslation("account.confirm.expiredText"));
            }
            case MyAccountService.ConfirmResult.Invalid invalid -> {
                heading.setText(getTranslation("account.confirm.invalid"));
                message.setText(getTranslation("account.confirm.invalidText"));
            }
            case MyAccountService.ConfirmResult.Taken taken -> {
                heading.setText(getTranslation("account.confirm.taken"));
                message.setText(getTranslation("account.confirm.takenText"));
            }
        }
        addContent(heading, message, new Paragraph(new RouterLink(getTranslation("common.backToStart"), StartView.class)));
    }
}
