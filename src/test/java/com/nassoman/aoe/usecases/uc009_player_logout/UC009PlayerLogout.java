package com.nassoman.aoe.usecases.uc009_player_logout;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.user.EmailConfirmationRepository;
import com.nassoman.aoe.repository.user.PasswordResetRepository;
import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.settings.AdminSettingsView;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.router.RouteConfiguration;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import com.vaadin.flow.spring.security.AuthenticationContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * UC-009: Player Logout (spec/use-cases/use-case-009-player-logout.md).
 */
@SpringBootTest
@WithAnonymousUser
class UC009PlayerLogout extends SpringBrowserlessTest {

    private static final String PASSWORD = "correct-horse-battery";
    private static final String NOTE = "You have been logged out.";

    @Autowired AppUserRepository users;
    @Autowired EmailConfirmationRepository confirmations;
    @Autowired PasswordResetRepository resets;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired WebApplicationContext context;
    /** The real logout needs a servlet request, which browserless tests lack; see the MockMvc tests. */
    @MockitoSpyBean AuthenticationContext authentication;

    @BeforeEach
    void setUp() {
        resets.deleteAll();
        confirmations.deleteAll();
        users.deleteAll();
        users.save(account("Boss", "boss@example.org", Role.ADMIN));
        users.save(account("Sunfire", "sunfire@example.org", Role.USER));
        doNothing().when(authentication).logout();
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    @WithMockUser(username = "Sunfire", roles = "USER")
    void mainFlow_clickLogOut_endsTheSessionInTheUi() {
        navigate(StartView.class);

        test($(Button.class).withText("Log out").single()).click();

        verify(authentication).logout();
    }

    @Test
    void mainFlow_logoutEndsSessionAndShowsLoginPageWithNote() throws Exception {
        MockHttpSession session = logIn("Sunfire");

        MvcResult logout = mvc().perform(withCookie(post("/logout").with(csrf()), session)).andReturn();

        assertThat(logout.getResponse().getRedirectedUrl()).isEqualTo("/login?logout");
        assertThat(session.isInvalid()).isTrue();

        navigate("login?logout", LoginView.class);
        assertThat(noteShown()).isTrue();
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_sessionAlreadyEnded_protectedPageLeadsToPlainLogin() throws Exception {
        MockHttpSession session = logIn("Boss");
        session.invalidate(); // expired, or ended by a password reset

        MvcResult result = mvc().perform(get("/admin/settings").session(new MockHttpSession())).andReturn();
        assertThat(result.getResponse().getRedirectedUrl()).endsWith("/login").doesNotContain("logout");

        navigate(LoginView.class);
        assertThat(noteShown()).isFalse();
    }

    @Test
    void af1_sessionAlreadyEnded_publicPageShownAsForAVisitor() {
        navigate(StartView.class);

        assertThat($(Button.class).withText("Log out").exists()).isFalse();
        assertThat($(Button.class).withText("Log in").exists()).isTrue();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_logoutEndsThisBrowserOnly() throws Exception {
        MockHttpSession thisBrowser = logIn("Boss");
        MockHttpSession otherDevice = logIn("Boss");

        mvc().perform(withCookie(post("/logout").with(csrf()), thisBrowser));

        // All tabs of this browser share the ended session.
        assertThat(thisBrowser.isInvalid()).isTrue();
        // The other device is still logged in.
        assertThat(otherDevice.isInvalid()).isFalse();
        assertThat(loggedInAs(otherDevice)).isEqualTo("Boss");
    }

    @Test
    void br02_afterLogoutProtectedPagesLeadToLogin() throws Exception {
        // Pages are not cached, so going back in the browser history asks the server again.
        MvcResult page = mvc().perform(get("/")).andReturn();
        assertThat(page.getResponse().getHeader("Cache-Control")).contains("no-store");

        MockHttpSession session = logIn("Boss");

        mvc().perform(withCookie(post("/logout").with(csrf()), session));

        // The browser still sends the cookie of the ended session.
        MvcResult after = mvc().perform(get("/admin/settings")
                .cookie(new jakarta.servlet.http.Cookie("JSESSIONID", session.getId()))).andReturn();
        assertThat(after.getResponse().getRedirectedUrl()).endsWith("/login");
    }

    @Test
    @WithMockUser(username = "Boss", roles = "ADMIN")
    void br03_everyAdminPageOffersLogOut() {
        List<Class<? extends Component>> pages = pagesAnnotated(RolesAllowed.class);
        assertThat(pages).contains(AdminSettingsView.class);

        for (Class<? extends Component> page : pages) {
            navigate(page);
            assertThat($(Button.class).withText("Log out").exists()).as(page.getSimpleName()).isTrue();
        }
        // The start page is public but offers "Log out" to logged-in users.
        navigate(StartView.class);
        assertThat($(Button.class).withText("Log out").exists()).isTrue();
    }

    @Test
    @WithMockUser(username = "Sunfire", roles = "USER")
    void br03_everyPageForUsersOffersLogOut() {
        List<Class<? extends Component>> pages = pagesAnnotated(PermitAll.class);
        assertThat(pages).isNotEmpty();

        for (Class<? extends Component> page : pages) {
            navigate(page);
            assertThat($(Button.class).withText("Log out").exists()).as(page.getSimpleName()).isTrue();
        }
        navigate(StartView.class);
        assertThat($(Button.class).withText("Log out").exists()).isTrue();
    }

    private static List<Class<? extends Component>> pagesAnnotated(Class<? extends java.lang.annotation.Annotation> access) {
        // Pages with a route parameter, such as a game number, are checked by their own use case.
        return RouteConfiguration.forApplicationScope().getAvailableRoutes().stream()
                .filter(route -> !route.getTemplate().contains(":"))
                .<Class<? extends Component>>map(route -> route.getNavigationTarget())
                .filter(target -> target.isAnnotationPresent(access))
                .distinct()
                .toList();
    }

    @Test
    @WithMockUser(username = "Boss", roles = "ADMIN")
    void br04_oneClickNoConfirmation() {
        navigate(AdminSettingsView.class);

        test($(Button.class).withText("Log out").single()).click();

        verify(authentication).logout();
        assertThat($(Dialog.class).exists()).isFalse();
    }

    @Test
    void br05_otherWebsitesCannotLogTheUserOut() throws Exception {
        MockHttpSession session = logIn("Sunfire");

        // A link (GET) and a form without the application's CSRF token.
        mvc().perform(withCookie(get("/logout"), session));
        MvcResult forgedForm = mvc().perform(withCookie(post("/logout"), session)).andReturn();

        assertThat(forgedForm.getResponse().getStatus()).isEqualTo(403);
        assertThat(session.isInvalid()).isFalse();
        assertThat(loggedInAs(session)).isEqualTo("Sunfire");
    }

    @Test
    void br06_noteOnlyRightAfterLogout() {
        navigate("login?logout", LoginView.class);
        assertThat(noteShown()).as("after logout").isTrue();

        navigate(LoginView.class);
        assertThat(noteShown()).as("plain login page").isFalse();
        navigate("login?error", LoginView.class);
        assertThat(noteShown()).as("failed login").isFalse();
    }

    // --- Helpers ----------------------------------------------------------------------------

    private AppUser account(String username, String email, Role role) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(email);
        user.setRole(role);
        user.setEnabled(true);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setCreatedAt(Instant.now());
        user.setEmailConfirmedAt(Instant.now());
        return user;
    }

    private boolean noteShown() {
        return $(Paragraph.class).withCondition(p -> p.isVisible() && NOTE.equals(p.getText())).exists();
    }

    /** Logs in by form, as a browser does; returns the logged-in session. */
    private MockHttpSession logIn(String username) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc().perform(withCookie(post("/login").param("username", username).param("password", PASSWORD).with(csrf()),
                session));
        assertThat(loggedInAs(session)).isEqualTo(username);
        return session;
    }

    /** A request with the session's cookie, as a browser sends it. */
    private static RequestBuilder withCookie(MockHttpServletRequestBuilder request, MockHttpSession session) {
        return request.session(session).with(r -> {
            r.setRequestedSessionId(session.getId());
            r.setRequestedSessionIdValid(true);
            return r;
        });
    }

    private static String loggedInAs(MockHttpSession session) {
        Object securityContext = session.getAttribute("SPRING_SECURITY_CONTEXT");
        return securityContext == null ? null : ((SecurityContext) securityContext).getAuthentication().getName();
    }

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
}
