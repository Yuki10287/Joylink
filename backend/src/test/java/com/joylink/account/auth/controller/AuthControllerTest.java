package com.joylink.account.auth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.joylink.account.auth.dto.AuthUserResponse;
import com.joylink.account.auth.dto.LoginRequest;
import com.joylink.account.auth.dto.RegisterRequest;
import com.joylink.account.auth.exception.EmailAlreadyRegisteredException;
import com.joylink.account.auth.exception.InvalidCredentialsException;
import com.joylink.account.auth.model.AccountRole;
import com.joylink.account.auth.model.AccountStatus;
import com.joylink.account.auth.model.UserAccount;
import com.joylink.account.auth.service.AuthService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@WebMvcTest({AuthController.class, AuthExceptionHandler.class})
// AI 辅助：会话和状态码测试经 Codex 协助整理，由项目使用者复核；不连接真实数据库。
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService service;

    @Test
    void registerReturnsCreatedUserWithoutStartingSession() throws Exception {
        when(service.register(any(RegisterRequest.class)))
                .thenReturn(new AuthUserResponse(7L, "alice@example.com", "Alice", AccountRole.CUSTOMER));

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("{\"email\":\"alice@example.com\",\"nickname\":\"Alice\",\"password\":\"Secret!123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andReturn();

        org.assertj.core.api.Assertions.assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    void duplicateEmailReturnsConflict() throws Exception {
        when(service.register(any(RegisterRequest.class))).thenThrow(new EmailAlreadyRegisteredException());

        mockMvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("{\"email\":\"alice@example.com\",\"nickname\":\"Alice\",\"password\":\"Secret!123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    void loginCreatesSessionAndReturnsPublicUser() throws Exception {
        UserAccount account = account(7L, "alice@example.com", "Alice");
        when(service.authenticate(any(LoginRequest.class))).thenReturn(Optional.of(account));
        when(service.toResponse(account))
                .thenReturn(new AuthUserResponse(7L, "alice@example.com", "Alice", AccountRole.CUSTOMER));
        MockHttpSession anonymousSession = new MockHttpSession();
        String anonymousSessionId = anonymousSession.getId();

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .session(anonymousSession)
                        .contentType("application/json")
                        .content("{\"email\":\"alice@example.com\",\"password\":\"Secret!123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        org.assertj.core.api.Assertions.assertThat(session).isNotNull();
        org.assertj.core.api.Assertions.assertThat(session.getId()).isNotEqualTo(anonymousSessionId);
        org.assertj.core.api.Assertions.assertThat(session.getAttribute(com.joylink.shared.security.SessionKeys.USER_ID))
                .isEqualTo(7L);
    }

    @Test
    void invalidLoginReturnsUniformUnauthorizedResponse() throws Exception {
        when(service.authenticate(any(LoginRequest.class))).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"email\":\"missing@example.com\",\"password\":\"Secret!123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void currentUserRequiresSessionAndReturnsPublicFields() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        when(service.findActiveUser(7L))
                .thenReturn(Optional.of(new AuthUserResponse(7L, "alice@example.com", "Alice", AccountRole.CUSTOMER)));
        mockMvc.perform(get("/api/auth/me")
                        .sessionAttr(com.joylink.shared.security.SessionKeys.USER_ID, 7L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("Alice"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void logoutIsIdempotentAndInvalidatesExistingSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(com.joylink.shared.security.SessionKeys.USER_ID, 7L);

        mockMvc.perform(post("/api/auth/logout").session(session))
                .andExpect(status().isNoContent())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Set-Cookie", org.hamcrest.Matchers.containsString("JSESSIONID=")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
        org.assertj.core.api.Assertions.assertThat(session.isInvalid()).isTrue();

        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isNoContent());
        verify(service, org.mockito.Mockito.never()).findActiveUser(anyLong());
    }

    @Test
    void invalidRegistrationPayloadReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("{\"email\":\"not-an-email\",\"nickname\":\"\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void registrationAllowsMultibytePasswordWithinUtf8ByteBoundary() throws Exception {
        when(service.register(any(RegisterRequest.class)))
                .thenReturn(new AuthUserResponse(8L, "multi@example.com", "多字节", AccountRole.CUSTOMER));

        mockMvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("{\"email\":\"multi@example.com\",\"nickname\":\"多字节\",\"password\":\"密码啊\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(8));
    }

    @Test
    void loginAllowsMultibytePasswordWithinUtf8ByteBoundary() throws Exception {
        UserAccount account = account(8L, "multi@example.com", "多字节");
        when(service.authenticate(any(LoginRequest.class))).thenReturn(Optional.of(account));
        when(service.toResponse(account))
                .thenReturn(new AuthUserResponse(8L, "multi@example.com", "多字节", AccountRole.CUSTOMER));

        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"email\":\"multi@example.com\",\"password\":\"密码啊\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("多字节"));
    }

    @Test
    void malformedJsonReturnsStableBadRequestError() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("{\"email\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    private UserAccount account(long id, String email, String nickname) {
        UserAccount account = new UserAccount();
        account.setId(id);
        account.setEmail(email);
        account.setNickname(nickname);
        account.setRole(AccountRole.CUSTOMER);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }
}
