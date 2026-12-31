package com.nassoman.aoe.i18n;

import com.vaadin.flow.i18n.I18NProvider;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * The framework's translation provider (UC-036), so that components can use
 * {@code getTranslation}. The texts come from {@link Texts}.
 */
@Component
public class Translations implements I18NProvider {

    @Override
    public List<Locale> getProvidedLocales() {
        return Languages.OFFERED;
    }

    @Override
    public String getTranslation(String key, Locale locale, Object... params) {
        return Texts.t(locale, key, params);
    }
}
