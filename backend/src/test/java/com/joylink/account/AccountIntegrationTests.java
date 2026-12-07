package com.joylink.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.joylink.account.dto.ChangePasswordRequest;
import com.joylink.account.dto.RegisterRequest;
import com.joylink.account.dto.UpdateProfileRequest;
import com.joylink.account.entity.Account;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.account.security.AccountUserDetailsService;
import com.joylink.account.service.AccountService;
import com.joylink.shared.config.MockMvcContextConfiguration;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import jakarta.servlet.http.Cookie;
import jakarta.validation.ConstraintViolationException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.Hidden;

@EnabledIfEnvironmentVariable(named = "JOYLINK_PERSISTENCE_TEST_DB_URL",
        matches = "jdbc:mysql://127\\.0\\.0\\.1:[0-9]+/joylink_persistence_test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.config.import=",
        "spring.datasource.url=${JOYLINK_PERSISTENCE_TEST_DB_URL}?connectionTimeZone=Asia/Shanghai&sslMode=DISABLED&allowPublicKeyRetrieval=true",
        "spring.datasource.username=${JOYLINK_TEST_DB_USERNAME:root}",
        "spring.datasource.password=${JOYLINK_TEST_DB_PASSWORD:}",
        "joylink.admin.username=bootstrap_admin",
        "joylink.admin.password=Bootstrap_Test9!",
        "joylink.admin.email=admin@example.invalid"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({AccountIntegrationTests.RoleProbe.class, MockMvcContextConfiguration.class})
class AccountIntegrationTests {
    private static final String PASSWORD = "Initial_Test9!";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountMapper accounts;
    @Autowired AccountService service;
    @Autowired PasswordEncoder encoder;
    @Autowired PlatformTransactionManager transactions;
    @MockitoSpyBean AccountUserDetailsService users;
    @MockitoSpyBean com.joylink.shared.audit.OperationLogService audit;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @LocalServerPort int port;

    @Test
    void realHttpCookiesMaintainAndEndTheNativeSession() throws Exception {
        var cookies = new java.net.CookieManager(null, java.net.CookiePolicy.ACCEPT_ALL);
        var client = java.net.http.HttpClient.newBuilder().cookieHandler(cookies)
                .connectTimeout(java.time.Duration.ofSeconds(5)).build();
        String base = "http://127.0.0.1:" + port;
        var csrfRequest = java.net.http.HttpRequest.newBuilder(java.net.URI.create(base + "/api/auth/csrf")).GET().build();
        assertThat(client.send(csrfRequest, java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode())
                .isEqualTo(200);
        String username = uniqueName();
        assertThat(httpPost(client, cookies, base, "/api/auth/register", registration(username)).statusCode())
                .isEqualTo(201);
        var login = httpPost(client, cookies, base, "/api/auth/login",
                Map.of("username", username, "password", PASSWORD));
        assertThat(login.statusCode()).isEqualTo(200);
        String sessionCookie = login.headers().allValues("Set-Cookie").stream()
                .filter(value -> value.startsWith("JSESSIONID=")).findFirst().orElseThrow();
        assertThat(sessionCookie.contains("HttpOnly")).isTrue();
        assertThat(sessionCookie.contains("SameSite=Lax")).isTrue();
        var profile = java.net.http.HttpRequest.newBuilder(java.net.URI.create(base + "/api/account")).GET().build();
        assertThat(client.send(profile, java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode())
                .isEqualTo(200);
        assertThat(httpPost(client, cookies, base, "/api/auth/logout", Map.of()).statusCode()).isEqualTo(200);
        assertThat(client.send(profile, java.net.http.HttpResponse.BodyHandlers.discarding()).statusCode())
                .isEqualTo(401);
    }

    @Test
    void loginThatReadOldPasswordBeforeChangeCannotRetainAnAuthorizedSession() throws Exception {
        String username = register();
        long id = account(username).getId();
        var loaded = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        doAnswer(invocation -> {
            var principal = invocation.callRealMethod();
            loaded.countDown();
            if (!resume.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Login test timed out");
            return principal;
        }).when(users).loadUserByUsername(username);
        var executor = Executors.newSingleThreadExecutor();
        try {
            var pendingLogin = executor.submit(() -> login(username, PASSWORD));
            assertThat(loaded.await(10, TimeUnit.SECONDS)).isTrue();
            service.changePassword(id, 0, passwordChange("Updated_Test9!"));
            resume.countDown();
            var old = pendingLogin.get(10, TimeUnit.SECONDS);
            mvc.perform(get("/api/account").session(old)).andExpect(status().isUnauthorized());
            assertThat(old.isInvalid()).isTrue();
            mvc.perform(get("/api/account").session(login(username, "Updated_Test9!")))
                    .andExpect(status().isOk());
        } finally {
            resume.countDown();
            executor.shutdownNow();
        }
    }

    private java.net.http.HttpResponse<Void> httpPost(java.net.http.HttpClient client,
            java.net.CookieManager cookies, String base, String path, Object body) throws Exception {
        String csrf = cookies.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals("XSRF-TOKEN")).findFirst().orElseThrow().getValue();
        var request = java.net.http.HttpRequest.newBuilder(java.net.URI.create(base + path))
                .timeout(java.time.Duration.ofSeconds(5)).header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", csrf)
                .POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body))).build();
        return client.send(request, java.net.http.HttpResponse.BodyHandlers.discarding());
    }

    @Test
    void registrationCreatesCustomerWithoutLoggingInOrExposingCredentials() throws Exception {
        String username = uniqueName();
        var body = registration(username);
        body.put("role", "ADMIN");
        body.put("id", "1");
        body.put("authVersion", 99);
        var result = write(post("/api/auth/register"), body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.nickname").value(username))
                .andReturn();
        var data = data(result);
        assertThat(data.get("id").isTextual()).isTrue();
        assertThat(data.get("createdAt").asText()).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(\\.\\d{1,6})?");
        assertThat(data.properties()).hasSize(6);
        assertThat(result.getRequest().getSession(false)).isNull();
        var account = account(username);
        assertThat(account.getAuthVersion()).isZero();
        assertThat(encoder.matches(PASSWORD, account.getPasswordHash())).isTrue();
        mvc.perform(get("/api/account")).andExpect(status().isUnauthorized());
    }

    @Test
    void usernameIsCaseInsensitiveAndEmailCanBeShared() throws Exception {
        String username = register();
        write(post("/api/auth/register"), registration(username.toUpperCase(Locale.ROOT)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("USERNAME_ALREADY_EXISTS"));
        write(post("/api/auth/register"), registration(uniqueName())).andExpect(status().isCreated());
        var session = login(username.toUpperCase(Locale.ROOT), PASSWORD);
        mvc.perform(get("/api/account").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username));
    }

    @Test
    void registrationValidatesRequiredFieldsAndBounds() throws Exception {
        for (var entry : List.of(Map.entry("username", "ab"), Map.entry("username", "a".repeat(31)),
                Map.entry("username", "bad-name"), Map.entry("password", "a".repeat(7)),
                Map.entry("password", "a".repeat(33)), Map.entry("password", "contains space"),
                Map.entry("nickname", "a".repeat(31)), Map.entry("email", "not-an-email"))) {
            var body = registration(uniqueName());
            body.put(entry.getKey(), entry.getValue());
            write(post("/api/auth/register"), body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.errors[0].field").value(entry.getKey()));
        }
        for (String required : List.of("username", "password", "email")) {
            var body = registration(uniqueName());
            body.remove(required);
            write(post("/api/auth/register"), body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        var minimum = registration("z9_");
        minimum.put("password", "a".repeat(8));
        minimum.put("nickname", "字");
        write(post("/api/auth/register"), minimum).andExpect(status().isCreated());
        var maximum = registration(uniqueName() + "x".repeat(5));
        maximum.put("password", "A9!".repeat(10) + "a_");
        write(post("/api/auth/register"), maximum).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.nickname").value(maximum.get("username")));
    }

    @Test
    void loginUsesUniformCredentialErrorsRotatesSessionAndErasesStoredCredentials() throws Exception {
        String username = register();
        write(post("/api/auth/login"), Map.of("username", username, "password", "wrong"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        write(post("/api/auth/login"), Map.of("username", uniqueName(), "password", PASSWORD))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        var session = new MockHttpSession();
        String oldId = session.getId();
        var result = write(post("/api/auth/login").session(session),
                Map.of("username", username, "password", PASSWORD)).andExpect(status().isOk()).andReturn();
        assertThat(session.getId()).isNotEqualTo(oldId);
        var context = (SecurityContext) session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertThat(context.getAuthentication().getCredentials()).isNull();
        var principal = (AccountPrincipal) context.getAuthentication().getPrincipal();
        assertThat(principal.getPassword()).isNull();
        assertThat(principal.getAuthorities()).extracting("authority").containsExactly("ROLE_CUSTOMER");
        assertThat(data(result).has("passwordHash")).isFalse();
        assertThat(data(result).has("authVersion")).isFalse();
        mvc.perform(get("/api/account").session(session)).andExpect(status().isOk());
    }

    @Test
    void csrfGuardsPublicAndAuthenticatedWrites() throws Exception {
        var body = registration(uniqueName());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(body)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsBytes(Map.of("username", "someone", "password", PASSWORD))))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
        var session = login(register(), PASSWORD);
        mvc.perform(post("/api/auth/logout").session(session)).andExpect(status().isForbidden());
        mvc.perform(put("/api/account/password").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/account").session(session)).andExpect(status().isOk());
    }

    @Test
    void logoutInvalidatesOnlyCurrentSessionAndClearsCookies() throws Exception {
        String username = register();
        var first = login(username, PASSWORD);
        var second = login(username, PASSWORD);
        var response = write(post("/api/auth/logout").session(first), Map.of())
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty())
                .andReturn().getResponse();
        assertThat(first.isInvalid()).isTrue();
        assertThat(response.getCookie("JSESSIONID").getMaxAge()).isZero();
        assertThat(response.getCookie("XSRF-TOKEN").getMaxAge()).isZero();
        mvc.perform(get("/api/account").session(second)).andExpect(status().isOk());
    }

    @Test
    void profileEditsOnlyOwnNicknameAndEmailAndKeepsSessionsValid() throws Exception {
        String username = register();
        String otherName = register();
        var before = account(username);
        var other = account(otherName);
        var session = login(username, PASSWORD);
        var body = new HashMap<String, Object>();
        body.put("nickname", "新的昵称");
        body.put("email", other.getEmail());
        body.put("id", other.getId());
        body.put("username", otherName);
        body.put("role", "ADMIN");
        body.put("createdAt", "2000-01-01T00:00:00Z");
        write(put("/api/account/profile").session(session), body).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(before.getId().toString()))
                .andExpect(jsonPath("$.data.nickname").value("新的昵称"))
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.role").value("CUSTOMER"));
        var after = account(username);
        assertThat(after.getCreatedAt()).isEqualTo(before.getCreatedAt());
        assertThat(after.getPasswordHash()).isEqualTo(before.getPasswordHash());
        assertThat(after.getAuthVersion()).isZero();
        assertThat(account(otherName).getNickname()).isEqualTo(other.getNickname());
        mvc.perform(get("/api/account").session(session)).andExpect(status().isOk());
    }

    @Test
    void invalidProfileLeavesPersistedProfileUnchanged() throws Exception {
        String username = register();
        var session = login(username, PASSWORD);
        for (var body : List.of(Map.of("nickname", "", "email", "valid@example.invalid"),
                Map.of("nickname", "a".repeat(31), "email", "valid@example.invalid"),
                Map.of("nickname", "有效昵称", "email", ""),
                Map.of("nickname", "有效昵称", "email", "invalid"))) {
            write(put("/api/account/profile").session(session), body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        assertThat(account(username).getNickname()).isEqualTo(username);
        write(put("/api/account/profile").session(session),
                Map.of("nickname", "字".repeat(30), "email", "valid@example.invalid"))
                .andExpect(status().isOk());
    }

    @Test
    void failedPasswordChangesPreservePasswordAndBothSessions() throws Exception {
        String username = register();
        var first = login(username, PASSWORD);
        var second = login(username, PASSWORD);
        String hash = account(username).getPasswordHash();
        write(put("/api/account/password").session(first),
                Map.of("currentPassword", "wrong", "newPassword", "Updated_Test9!"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_INCORRECT"));
        write(put("/api/account/password").session(first),
                Map.of("currentPassword", PASSWORD, "newPassword", "short"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(account(username).getPasswordHash()).isEqualTo(hash);
        assertThat(account(username).getAuthVersion()).isZero();
        mvc.perform(get("/api/account").session(first)).andExpect(status().isOk());
        mvc.perform(get("/api/account").session(second)).andExpect(status().isOk());
    }

    @Test
    void successfulPasswordChangeInvalidatesEveryOldSession() throws Exception {
        String username = register();
        var first = login(username, PASSWORD);
        var second = login(username, PASSWORD);
        write(put("/api/account/password").session(first),
                Map.of("currentPassword", PASSWORD, "newPassword", "Updated_Test9!"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").isEmpty());
        assertThat(first.isInvalid()).isTrue();
        assertThat(account(username).getAuthVersion()).isEqualTo(1L);
        mvc.perform(get("/api/account").session(second)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
        assertThat(second.isInvalid()).isTrue();
        write(post("/api/auth/login"), Map.of("username", username, "password", PASSWORD))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        var fresh = login(username, "Updated_Test9!");
        mvc.perform(get("/api/account").session(fresh)).andExpect(status().isOk());
    }

    @Test
    void simultaneousCaseVariantRegistrationsCreateExactlyOneAccount() throws Exception {
        String username = uniqueName();
        var results = concurrently(
                () -> write(post("/api/auth/register"), registration(username)).andReturn().getResponse().getStatus(),
                () -> write(post("/api/auth/register"), registration(username.toUpperCase(Locale.ROOT)))
                        .andReturn().getResponse().getStatus());
        assertThat(results).containsExactlyInAnyOrder(201, 409);
        assertThat(accounts.selectCount(Wrappers.<Account>lambdaQuery().eq(Account::getUsername, username)))
                .isEqualTo(1L);
    }

    @Test
    void simultaneousPasswordChangesAcceptOnlyOneOriginalVersion() throws Exception {
        String username = register();
        long id = account(username).getId();
        var results = concurrently(
                () -> changePasswordResult(id, "Concurrent_One9!"),
                () -> changePasswordResult(id, "Concurrent_Two9!"));
        assertThat(results).containsExactlyInAnyOrder("SUCCESS", "AUTHENTICATION_REQUIRED");
        var saved = account(username);
        assertThat(saved.getAuthVersion()).isEqualTo(1L);
        boolean firstWon = encoder.matches("Concurrent_One9!", saved.getPasswordHash());
        boolean secondWon = encoder.matches("Concurrent_Two9!", saved.getPasswordHash());
        assertThat(firstWon ^ secondWon).isTrue();
    }

    @Test
    void staleAccountWriteCannotOverwritePasswordChange() throws Exception {
        String username = register();
        long id = account(username).getId();
        service.changePassword(id, 0, passwordChange("Updated_Test9!"));
        var profile = new UpdateProfileRequest();
        profile.setNickname("旧会话修改");
        profile.setEmail("changed@example.invalid");
        assertThatThrownBy(() -> service.updateProfile(id, 0, profile))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getCode()).isEqualTo(ErrorCode.AUTHENTICATION_REQUIRED));
        assertThat(account(username).getNickname()).isEqualTo(username);
        assertThat(account(username).getAuthVersion()).isEqualTo(1L);
    }

    @Test
    void transactionRollbackRestoresPasswordAndVersionTogether() throws Exception {
        String username = register();
        var before = account(username);
        var session = login(username, PASSWORD);
        var transaction = new TransactionTemplate(transactions);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            service.changePassword(before.getId(), 0, passwordChange("Rollback_Test9!"));
            throw new IllegalStateException("Simulated transaction failure");
        })).isInstanceOf(IllegalStateException.class);
        var after = account(username);
        assertThat(after.getPasswordHash()).isEqualTo(before.getPasswordHash());
        assertThat(after.getAuthVersion()).isZero();
        mvc.perform(get("/api/account").session(session)).andExpect(status().isOk());
    }

    @Test
    void administratorIsInitializedOnceAndRolePermissionsComeFromDatabase() throws Exception {
        var admin = account("bootstrap_admin");
        assertThat(admin.getRole()).isEqualTo(AccountRole.ADMIN);
        var input = new RegisterRequest();
        input.setUsername("another_admin");
        input.setPassword("Different_Test9!");
        input.setEmail("other@example.invalid");
        service.initializeAdmin(input);
        assertThat(accounts.selectCount(Wrappers.<Account>lambdaQuery().eq(Account::getRole, AccountRole.ADMIN)))
                .isEqualTo(1L);
        assertThat(account("bootstrap_admin").getPasswordHash()).isEqualTo(admin.getPasswordHash());
        mvc.perform(get("/api/__account-test/admin").session(login("bootstrap_admin", "Bootstrap_Test9!")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/__account-test/admin").session(login(register(), PASSWORD)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void serviceEntryValidatesRequestsOutsideHttp() {
        var invalid = new RegisterRequest();
        invalid.setUsername(uniqueName());
        invalid.setPassword("short");
        invalid.setEmail("invalid");
        assertThatThrownBy(() -> service.register(invalid)).isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> service.initializeAdmin(invalid)).isInstanceOf(ConstraintViolationException.class);
        assertThat(account(invalid.getUsername())).isNull();
    }

    @Test
    void customerManagementIsAdminOnlyAndNeverReturnsSecrets() throws Exception {
        var name = register();
        long id = account(name).getId();
        var customer = login(name, PASSWORD);
        for (var path : List.of("/api/admin/customers", "/api/admin/customers/" + id,
                "/api/admin/customers/" + id + "/visits")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).session(customer)).andExpect(status().isForbidden());
        }
        write(put("/api/admin/customers/" + id + "/profile").session(customer),
                Map.of("nickname", "其他昵称", "email", "other@example.invalid")).andExpect(status().isForbidden());
        var admin = login("bootstrap_admin", "Bootstrap_Test9!");
        mvc.perform(get("/api/admin/customers").session(admin).param("keyword", name))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].id").value(Long.toString(id)))
                .andExpect(jsonPath("$.data.list[0].role").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.list[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.list[0].authVersion").doesNotExist());
        mvc.perform(get("/api/admin/customers").session(admin).param("keyword", "bootstrap_admin"))
                .andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/admin/customers/" + account("bootstrap_admin").getId()).session(admin))
                .andExpect(status().isNotFound());
    }

    @Test
    void customerSearchSupportsAllFieldsAndLiteralUnderscoresWithPhysicalPagination() throws Exception {
        var prefix = uniqueName();
        for (var suffix : List.of("_x", "ax")) {
            write(post("/api/auth/register"), registration(prefix + suffix)).andExpect(status().isCreated());
        }
        var admin = login("bootstrap_admin", "Bootstrap_Test9!");
        mvc.perform(get("/api/admin/customers").session(admin).param("keyword", prefix + "_"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].username").value(prefix + "_x"));
        mvc.perform(get("/api/admin/customers").session(admin).param("keyword", prefix).param("pageSize", "1").param("page", "2"))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.list.length()").value(1))
                .andExpect(jsonPath("$.data.list[0].username").value(prefix + "_x"));
        long id = account(prefix + "_x").getId();
        write(put("/api/admin/customers/" + id + "/profile").session(admin),
                Map.of("nickname", "客户" + prefix, "email", prefix + "@example.invalid")).andExpect(status().isOk());
        for (var keyword : List.of("客户" + prefix, prefix + "@example.invalid")) {
            mvc.perform(get("/api/admin/customers").session(admin).param("keyword", keyword))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                    .andExpect(jsonPath("$.data.list[0].id").value(Long.toString(id)));
        }
        mvc.perform(get("/api/admin/customers").session(admin).param("page", "0")).andExpect(status().isBadRequest());
    }

    @Test
    void adminProfileUpdateChangesOnlyNicknameAndEmailAndAuditsTheSameTransaction() throws Exception {
        var name = register();
        var before = account(name);
        long id = before.getId();
        var admin = login("bootstrap_admin", "Bootstrap_Test9!");
        var input = Map.of("nickname", "新的昵称", "email", "new@example.invalid", "role", "ADMIN",
                "username", "stolen_name", "password", "Another_Test9!");
        write(put("/api/admin/customers/" + id + "/profile").session(admin), input)
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nickname").value("新的昵称"));
        var after = account(name);
        assertThat(after.getEmail()).isEqualTo("new@example.invalid");
        assertThat(after.getRole()).isEqualTo(AccountRole.CUSTOMER);
        assertThat(after.getPasswordHash()).isEqualTo(before.getPasswordHash());
        assertThat(after.getAuthVersion()).isEqualTo(before.getAuthVersion());
        write(put("/api/admin/customers/" + id + "/profile").session(admin), input).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operation_log WHERE action='CUSTOMER_PROFILE_UPDATED' AND entity_id=?", Long.class, id)).isEqualTo(1);
        var detail = jdbc.queryForObject("SELECT CAST(detail AS CHAR) FROM operation_log WHERE action='CUSTOMER_PROFILE_UPDATED' AND entity_id=?", String.class, id);
        assertThat(detail).contains("nickname", "email").doesNotContain("new@example.invalid", "新的昵称", before.getPasswordHash());
        mvc.perform(put("/api/admin/customers/" + id + "/profile").session(admin)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(input))).andExpect(status().isForbidden());
    }

    @Test
    void invalidCustomerEditsAndFailedAuditLeaveTheStoredProfileUnchanged() throws Exception {
        var name = register();
        var before = account(name);
        var admin = login("bootstrap_admin", "Bootstrap_Test9!");
        var path = "/api/admin/customers/" + before.getId() + "/profile";
        write(put(path).session(admin), Map.of("nickname", "", "email", "invalid")).andExpect(status().isBadRequest());
        com.joylink.shared.audit.OperationLogService target = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(audit);
        org.mockito.Mockito.doThrow(new IllegalStateException("Simulated audit failure"))
                .when(target).append(org.mockito.ArgumentMatchers.argThat(entry ->
                        entry.action() == com.joylink.shared.audit.enums.OperationAction.CUSTOMER_PROFILE_UPDATED));
        write(put(path).session(admin), Map.of("nickname", "未提交的昵称", "email", "rollback@example.invalid"))
                .andExpect(status().isInternalServerError());
        assertThat(account(name).getNickname()).isEqualTo(before.getNickname());
        assertThat(account(name).getEmail()).isEqualTo(before.getEmail());
    }

    @Test
    void browsingUsesSessionIdentityAndServerSnapshotsAndDoesNotFloodDefaultOperationLog() throws Exception {
        var name = register();
        long customerId = account(name).getId();
        long gameId = browsingGame();
        var customer = login(name, PASSWORD);
        var admin = login("bootstrap_admin", "Bootstrap_Test9!");
        String path = "/api/games/" + gameId + "/visits";
        write(post(path), Map.of()).andExpect(status().isUnauthorized());
        write(post(path).session(admin), Map.of()).andExpect(status().isForbidden());
        mvc.perform(post(path).session(customer)).andExpect(status().isForbidden());
        write(post(path).session(customer), Map.of("customerId", account("bootstrap_admin").getId(),
                "gameName", "伪造名称", "occurredAt", "2000-01-01T00:00:00")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/customers/" + customerId + "/visits").session(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].gameName").value("浏览测试卡带"))
                .andExpect(jsonPath("$.data.list[0].gameId").value(Long.toString(gameId)));
        assertThat(jdbc.queryForObject("SELECT actor_id FROM operation_log WHERE action='GAME_VIEWED' AND entity_id=?", Long.class, gameId))
                .isEqualTo(customerId);
        mvc.perform(get("/api/admin/operation-logs").session(admin).param("entityId", Long.toString(gameId)).param("entityType", "GAME"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get("/api/admin/operation-logs").session(admin).param("action", "GAME_VIEWED").param("entityId", Long.toString(gameId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1));
        jdbc.update("UPDATE game SET name='改名后的游戏', published=FALSE WHERE id=?", gameId);
        mvc.perform(get("/api/admin/customers/" + customerId + "/visits").session(admin))
                .andExpect(jsonPath("$.data.list[0].gameName").value("浏览测试卡带"));
        write(post(path).session(customer), Map.of()).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operation_log WHERE action='GAME_VIEWED' AND entity_id=?", Long.class, gameId)).isEqualTo(1);
    }

    @Test
    void browsingDateRangeIncludesEndDayAndIsolatesCustomers() throws Exception {
        var name = register();
        long id = account(name).getId();
        var customer = login(name, PASSWORD);
        var admin = login("bootstrap_admin", "Bootstrap_Test9!");
        long gameId = browsingGame();
        for (int i = 0; i < 3; i++) write(post("/api/games/" + gameId + "/visits").session(customer), Map.of()).andExpect(status().isOk());
        var ids = jdbc.queryForList("SELECT id FROM operation_log WHERE actor_id=? AND action='GAME_VIEWED' ORDER BY id", Long.class, id);
        var day = java.time.LocalDate.now().minusDays(2);
        jdbc.update("UPDATE operation_log SET occurred_at=? WHERE id=?", day.atStartOfDay(), ids.get(0));
        jdbc.update("UPDATE operation_log SET occurred_at=? WHERE id=?", day.atTime(23, 59, 59), ids.get(1));
        jdbc.update("UPDATE operation_log SET occurred_at=? WHERE id=?", day.plusDays(1).atStartOfDay(), ids.get(2));
        var path = "/api/admin/customers/" + id + "/visits";
        mvc.perform(get(path).session(admin).param("startDate", day.toString()).param("endDate", day.toString()).param("pageSize", "1"))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.list[0].id").value(ids.get(1).toString()));
        mvc.perform(get(path).session(admin).param("startDate", day.toString()).param("endDate", day.minusDays(1).toString()))
                .andExpect(status().isBadRequest());
        long other = account(register()).getId();
        mvc.perform(get("/api/admin/customers/" + other + "/visits").session(admin))
                .andExpect(jsonPath("$.data.total").value(0));
    }

    private long browsingGame() {
        var name = "browse-" + UUID.randomUUID();
        jdbc.update("INSERT INTO category(name,enabled) VALUES(?,TRUE)", name);
        long categoryId = jdbc.queryForObject("SELECT id FROM category WHERE name=?", Long.class, name);
        jdbc.update("INSERT INTO game(category_id,name,languages,min_players,max_players,daily_rent,deposit,total_stock,published) VALUES(?,'浏览测试卡带',JSON_ARRAY('zh-CN'),1,2,1,100,2,TRUE)", categoryId);
        return jdbc.queryForObject("SELECT id FROM game WHERE category_id=?", Long.class, categoryId);
    }

    private org.springframework.test.web.servlet.ResultActions write(
            MockHttpServletRequestBuilder request, Object body) throws Exception {
        Cookie csrf = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getCookie("XSRF-TOKEN");
        return mvc.perform(request.cookie(csrf).header("X-XSRF-TOKEN", csrf.getValue())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)));
    }

    private String register() throws Exception {
        String username = uniqueName();
        write(post("/api/auth/register"), registration(username)).andExpect(status().isCreated());
        return username;
    }

    private Map<String, Object> registration(String username) {
        var input = new HashMap<String, Object>();
        input.put("username", username);
        input.put("password", PASSWORD);
        input.put("email", "shared@example.invalid");
        return input;
    }

    private MockHttpSession login(String username, String password) throws Exception {
        return (MockHttpSession) write(post("/api/auth/login"), Map.of("username", username, "password", password))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
    }

    private Account account(String username) {
        return accounts.selectOne(Wrappers.<Account>lambdaQuery().eq(Account::getUsername, username));
    }

    private JsonNode data(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray()).get("data");
    }

    private String uniqueName() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
    }

    private ChangePasswordRequest passwordChange(String newPassword) {
        var input = new ChangePasswordRequest();
        input.setCurrentPassword(PASSWORD);
        input.setNewPassword(newPassword);
        return input;
    }

    private String changePasswordResult(long id, String newPassword) {
        try {
            service.changePassword(id, 0, passwordChange(newPassword));
            return "SUCCESS";
        } catch (BusinessException error) {
            return error.getCode().name();
        }
    }

    private <T> List<T> concurrently(Callable<T> first, Callable<T> second) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var barrier = new CyclicBarrier(2);
        try {
            var one = executor.submit(() -> { barrier.await(10, TimeUnit.SECONDS); return first.call(); });
            var two = executor.submit(() -> { barrier.await(10, TimeUnit.SECONDS); return second.call(); });
            return List.of(one.get(20, TimeUnit.SECONDS), two.get(20, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    @Hidden
    @RestController
    static class RoleProbe {
        @GetMapping("/__account-test/admin")
        @PreAuthorize("hasRole('ADMIN')")
        public String admin() {
            return "ok";
        }
    }
}
