package com.nassoman.aoe.i18n;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.server.ServiceInitEvent;
import com.vaadin.flow.server.VaadinRequest;
import com.vaadin.flow.server.VaadinServiceInitListener;
import com.vaadin.flow.server.VaadinSession;
import org.springframework.stereotype.Component;

import java.util.Locale;

/** Sets the language of every new UI and its session (UC-036), as {@link LanguageResolver} decides. */
@Component
class LanguageSetup implements VaadinServiceInitListener {

    private final LanguageResolver resolver;

    LanguageSetup(LanguageResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public void serviceInit(ServiceInitEvent event) {
        event.getSource().addUIInitListener(init -> apply(init.getUI(), VaadinRequest.getCurrent()));
    }

    private void apply(UI ui, VaadinRequest request) {
        Locale language = resolver.resolve(request == null ? null : request.getHeader("Accept-Language"));
        ui.setLocale(language);
        VaadinSession session = ui.getSession();
        if (session != null) {
            session.setLocale(language);
        }
    }
}
