package com.nassoman.aoe.i18n;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * The language a new page is shown in (UC-036): the logged-in user's own language (BR-04),
 * otherwise the browser's (BR-03, AF-1), and English as the fallback. It never uses the
 * server's own default locale, which the servlet request reports when the browser sends no
 * preference.
 */
@Component
public class LanguageResolver {

    private final AppUserRepository users;

    LanguageResolver(AppUserRepository users) {
        this.users = users;
    }

    /** @param acceptLanguage the browser's Accept-Language header, or null */
    @Transactional(readOnly = true)
    public Locale resolve(String acceptLanguage) {
        Locale own = accountLanguage();
        return own != null ? own : Languages.fromAcceptLanguage(acceptLanguage);
    }

    private Locale accountLanguage() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return users.findByUsernameKey(AppUser.usernameKey(authentication.getName()))
                .map(AppUser::getLanguage).map(Languages::of).orElse(null);
    }
}
