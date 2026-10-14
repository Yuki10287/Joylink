package com.joylink.account.auth.controller;

import com.joylink.account.auth.dto.AuthUserResponse;
import com.joylink.account.auth.dto.LoginRequest;
import com.joylink.account.auth.dto.RegisterRequest;
import com.joylink.account.auth.model.UserAccount;
import com.joylink.account.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 顾客账户会话接口。
 *
 * AI 辅助：控制器骨架经 Codex 协助整理，Session 约定、状态码和不自动登录的注册
 * 行为由项目使用者确认。Session 只保存用户 ID；需要角色时从数据库刷新，避免角色
 * 变更后继续信任旧 Session 属性。Cookie 由 Servlet 容器管理。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthUserResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.register(request));
    }

    @PostMapping("/login")
    public AuthUserResponse login(@Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {
        UserAccount account = service.authenticate(request)
                .orElseThrow(com.joylink.account.auth.exception.InvalidCredentialsException::new);

        // 即使客户端已经有匿名 Session，也先轮换 ID，避免 Session fixation。
        HttpSession session = httpRequest.getSession(true);
        httpRequest.changeSessionId();
        session.setAttribute(com.joylink.shared.security.SessionKeys.USER_ID, account.getId());
        return service.toResponse(account);
    }

    @GetMapping("/me")
    public ResponseEntity<AuthUserResponse> currentUser(HttpServletRequest httpRequest) {
        HttpSession session = httpRequest.getSession(false);
        Long userId = sessionUserId(session);
        if (userId == null) {
            throw new com.joylink.account.auth.exception.AuthenticationRequiredException();
        }

        Optional<AuthUserResponse> current = service.findActiveUser(userId);
        if (current.isEmpty()) {
            session.invalidate();
            throw new com.joylink.account.auth.exception.AuthenticationRequiredException();
        }
        return ResponseEntity.ok(current.get());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {
        HttpSession session = httpRequest.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        // invalidate 不保证客户端立即丢弃旧 Cookie；显式发送过期指令，保持注销幂等。
        String cookiePath = httpRequest.getContextPath();
        if (cookiePath == null || cookiePath.isBlank()) {
            cookiePath = "/";
        }
        ResponseCookie expiredSessionCookie = ResponseCookie.from("JSESSIONID", "")
                .path(cookiePath)
                .maxAge(0)
                .httpOnly(true)
                .secure(httpRequest.isSecure())
                .sameSite("Lax")
                .build();
        httpResponse.addHeader(HttpHeaders.SET_COOKIE, expiredSessionCookie.toString());
        return ResponseEntity.noContent().build();
    }

    private Long sessionUserId(HttpSession session) {
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute(com.joylink.shared.security.SessionKeys.USER_ID);
        if (value instanceof Long id) {
            return id;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return null;
    }
}
