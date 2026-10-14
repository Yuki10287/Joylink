package com.joylink.shared.security;

import com.joylink.account.auth.dto.AuthUserResponse;
import com.joylink.account.auth.exception.AdminRequiredException;
import com.joylink.account.auth.exception.AuthenticationRequiredException;
import com.joylink.account.auth.model.AccountRole;
import com.joylink.account.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;

/** 所有受保护接口共用的会话检查；每次请求重新确认账户有效。 */
@Component
public class CurrentUser {
    private final AuthService authService;

    public CurrentUser(AuthService authService) {
        this.authService = authService;
    }

    public long requireId(HttpServletRequest request) {
        return requireUser(request).id();
    }

    public long requireAdminId(HttpServletRequest request) {
        AuthUserResponse user = requireUser(request);
        if (AccountRole.ADMIN != user.role()) {
            throw new AdminRequiredException();
        }
        return user.id();
    }

    private AuthUserResponse requireUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            Object value = session.getAttribute(SessionKeys.USER_ID);
            if (value instanceof Long id && id > 0) {
                var user = authService.findActiveUser(id);
                if (user.isPresent()) {
                    return user.get();
                }
            }
            session.invalidate();
        }
        throw new AuthenticationRequiredException();
    }
}
