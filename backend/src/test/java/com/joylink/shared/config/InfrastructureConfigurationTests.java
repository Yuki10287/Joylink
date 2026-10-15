package com.joylink.shared.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.security.AccountUserDetailsService;
import com.joylink.account.service.AddressService;
import com.joylink.catalog.service.CatalogService;
import com.joylink.catalog.service.InventoryService;
import com.joylink.notification.MailProperties;
import com.joylink.order.service.CartService;
import com.joylink.order.service.OrderService;
import com.joylink.shared.audit.OperationLogService;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest(properties = {
        "spring.config.import=", "joylink.mail.from=notice@example.invalid",
        "spring.mail.host=127.0.0.1", "spring.mail.port=1"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(InfrastructureConfigurationTests.ProbeController.class)
@MockitoBean(types = {AddressService.class, CatalogService.class, InventoryService.class, OperationLogService.class,
        CartService.class, OrderService.class})
class InfrastructureConfigurationTests {
    @MockitoBean AccountMapper accounts;
    @Autowired MockMvc mvc;
    @Autowired ApplicationContext context;
    @Autowired ObjectMapper mapper;
    @Autowired PasswordEncoder encoder;
    @Autowired SecurityContextRepository contextRepository;
    @Autowired SessionAuthenticationStrategy sessionStrategy;

    @Test
    void bootSuppliesMailAndMetadataWithoutConnectingToSmtp() throws Exception {
        assertThat(context.getBean(JavaMailSender.class)).isNotNull();
        assertThat(context.getBean(MailProperties.class).from()).isEqualTo("notice@example.invalid");
        assertThat(context.getBean(Clock.class).getZone()).isEqualTo(ZoneOffset.UTC);
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("JoyLink API"))
                .andExpect(jsonPath("$.components.schemas.AccountProfile.properties.id.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.AddressView.properties.id.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.CategoryView.properties.id.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.GameView.properties.id.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.GameView.properties.dailyRent.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.OrderView.properties.id.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.OrderView.properties.totalAmount.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.CheckoutRequest.properties.gameIds.items.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.CheckoutRequest.properties.addressId.type").value("string"));
    }

    @Test
    void enumOrdinalsAndUnknownValuesAreRejectedWhileIsoTimeIsPreserved() throws Exception {
        assertThat(mapper.readValue("\"READY\"", TestState.class)).isEqualTo(TestState.READY);
        assertThatThrownBy(() -> mapper.readValue("0", TestState.class)).isInstanceOf(InvalidFormatException.class);
        assertThatThrownBy(() -> mapper.readValue("\"UNKNOWN\"", TestState.class)).isInstanceOf(InvalidFormatException.class);
        assertThat(mapper.writeValueAsString(Instant.parse("2026-10-14T00:00:00Z")))
                .isEqualTo("\"2026-10-14T00:00:00Z\"");
    }

    @Test
    void bcryptHashesAreSaltedAndInvalidPasswordsFail() {
        String encoded = encoder.encode("test-password");
        assertThat(encoded).isNotEqualTo("test-password").isNotEqualTo(encoder.encode("test-password"));
        assertThat(encoder.matches("test-password", encoded)).isTrue();
        assertThat(encoder.matches("incorrect", encoded)).isFalse();
    }

    @Test
    void onlyDatabaseAccountsAreUsedForAuthentication() {
        assertThat(context.getBeansOfType(UserDetailsService.class).values())
                .singleElement().isInstanceOf(AccountUserDetailsService.class);
        assertThatThrownBy(() -> context.getBean(AuthenticationManager.class).authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("user", "password")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void registeredAuthenticationProviderIsUsedAndCredentialsAreErased() {
        var users = new InMemoryUserDetailsManager(User.withUsername("test-user")
                .password(encoder.encode("test-password")).authorities("TEST_CUSTOMER").build());
        var manager = new SecurityConfiguration().authenticationManager(users, encoder);
        var result = manager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("test-user", "test-password"));
        assertThat(result.isAuthenticated()).isTrue();
        assertThat(result.getName()).isEqualTo("test-user");
        assertThat(result.getCredentials()).isNull();
        assertThatThrownBy(() -> manager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("test-user", "incorrect")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void secureCookieSettingAlsoAppliesToCsrfCookie() {
        var server = new ServerProperties();
        server.getServlet().getSession().getCookie().setSecure(true);
        var repository = new SecurityConfiguration().csrfTokenRepository(server);
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        repository.saveToken(repository.generateToken(request), request, response);
        assertThat(response.getCookie("XSRF-TOKEN").getSecure()).isTrue();
    }

    @Test
    void nativeSessionRestoresIdentityAndMethodSecurityEnforcesPermissions() throws Exception {
        mvc.perform(get("/__config-test/protected")).andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Location")).andExpect(header().doesNotExist("WWW-Authenticate"));
        mvc.perform(get("/__config-test/protected").session(session("TEST_CUSTOMER")))
                .andExpect(status().isOk()).andExpect(content().string("ok"));
        mvc.perform(get("/__config-test/admin").session(session("TEST_CUSTOMER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/__config-test/admin").session(session("TEST_ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(get("/login")).andExpect(status().isUnauthorized());
    }

    @Test
    void spaCookieAndRawHeaderRoundTripAndMissingOrWrongTokensFail() throws Exception {
        Cookie token = csrfCookie();
        assertThat(token.isHttpOnly()).isFalse();
        assertThat(token.getPath()).isEqualTo("/");
        assertThat(token.getAttribute("SameSite")).isEqualTo("Lax");
        MockHttpSession session = session("TEST_CUSTOMER");
        mvc.perform(post("/__config-test/protected").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/__config-test/protected").session(session).cookie(token)
                .header("X-XSRF-TOKEN", "wrong")).andExpect(status().isForbidden());
        mvc.perform(post("/__config-test/protected").session(session).cookie(token)
                .header("X-XSRF-TOKEN", token.getValue())).andExpect(status().isOk());
    }

    @Test
    void successfulAuthenticationStrategyChangesSessionIdAndRefreshesCsrf() throws Exception {
        Cookie oldToken = csrfCookie();
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var session = new MockHttpSession();
        String previousId = session.getId();
        request.setSession(session);
        request.setCookies(oldToken);
        sessionStrategy.onAuthentication(authentication("TEST_CUSTOMER"), request, response);
        assertThat(session.getId()).isNotEqualTo(previousId);
        assertThat(Arrays.stream(response.getCookies())
                .filter(cookie -> cookie.getName().equals("XSRF-TOKEN") && cookie.getMaxAge() != 0)
                .map(Cookie::getValue).toList()).hasSize(1).doesNotContain(oldToken.getValue());
    }

    private Cookie csrfCookie() throws Exception {
        Cookie cookie = mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(cookie).isNotNull();
        return cookie;
    }

    private MockHttpSession session(String authority) {
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(authentication(authority));
        contextRepository.saveContext(securityContext, request, response);
        return (MockHttpSession) request.getSession(false);
    }

    private UsernamePasswordAuthenticationToken authentication(String authority) {
        return UsernamePasswordAuthenticationToken.authenticated(
                "configuration-test-user", null, List.of(new SimpleGrantedAuthority(authority)));
    }

    enum TestState { READY, FINISHED }

    @RestController
    public static class ProbeController {
        @GetMapping("/__config-test/protected")
        public String read() { return "ok"; }

        @PostMapping("/__config-test/protected")
        public String write() { return "ok"; }

        @GetMapping("/__config-test/admin")
        @PreAuthorize("hasAuthority('TEST_ADMIN')")
        public String admin() { return "ok"; }
    }
}
