package com.nassoman.aoe.profile;

import com.nassoman.aoe.i18n.Languages;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

/**
 * The user's own account settings (UC-036): for now the language.
 */
@Service
public class MyAccountService {

    private static final Logger log = LoggerFactory.getLogger(MyAccountService.class);

    private final AppUserRepository users;

    public MyAccountService(AppUserRepository users) {
        this.users = users;
    }

    /** What the account page shows. */
    public record Account(String username, String email, Locale language) {
    }

    /**
     * Main Flow step 2.
     *
     * @param inEffect the language the user is reading in, shown when the account has none (BR-04)
     */
    @Transactional(readOnly = true)
    public Optional<Account> account(String username, Locale inEffect) {
        return users.findByUsernameKey(AppUser.usernameKey(username)).map(u -> new Account(u.getUsername(), u.getEmail(),
                Optional.ofNullable(Languages.of(u.getLanguage())).orElse(Languages.supported(inEffect))));
    }

    /** Main Flow step 4, BR-05: stored at once. */
    @Transactional
    public void setLanguage(String username, Locale language) {
        Locale offered = Languages.supported(language);
        users.findByUsernameKey(AppUser.usernameKey(username)).ifPresent(user -> {
            user.setLanguage(offered.getLanguage());
            log.info("User {} reads in {} now", user.getUsername(), offered.getLanguage());
        });
    }
}
