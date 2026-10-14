package com.joylink.account.auth.service.impl;

import com.joylink.account.auth.dto.AuthUserResponse;
import com.joylink.account.auth.dto.LoginRequest;
import com.joylink.account.auth.dto.RegisterRequest;
import com.joylink.account.auth.exception.EmailAlreadyRegisteredException;
import com.joylink.account.auth.exception.InvalidAuthInputException;
import com.joylink.account.auth.mapper.UserAccountMapper;
import com.joylink.account.auth.model.AccountRole;
import com.joylink.account.auth.model.AccountStatus;
import com.joylink.account.auth.model.UserAccount;
import com.joylink.account.auth.service.AuthService;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 顾客账户注册、认证和当前用户查询。
 *
 * AI 辅助：规范化、哈希和错误边界经 Codex 协助整理，邮箱唯一性与 CUSTOMER 固定
 * 角色由项目使用者复核。服务不保存明文密码，也不把密码哈希放进响应。
 */
@Service
public class AuthServiceImpl implements AuthService {

    // 用于未知邮箱的恒定成本比较，避免仅凭响应时间暴露账户是否存在。
    private static final String DUMMY_PASSWORD_HASH =
            "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy";
    private static final int MIN_PASSWORD_BYTES = 8;
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserAccountMapper mapper;
    private final PasswordEncoder passwordEncoder;

    public AuthServiceImpl(UserAccountMapper mapper, PasswordEncoder passwordEncoder) {
        this.mapper = mapper;
        this.passwordEncoder = passwordEncoder;
    }

    public String emailForUser(long userId) {
        UserAccount account = mapper.findById(userId);
        if (account == null) throw new com.joylink.account.auth.exception.AuthenticationRequiredException();
        return account.getEmail();
    }

    public AuthUserResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        String nickname = normalizeNickname(request.nickname());
        validatePasswordBytes(request.password());

        if (mapper.findByEmail(email) != null) {
            throw new EmailAlreadyRegisteredException();
        }

        UserAccount account = new UserAccount();
        account.setEmail(email);
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setNickname(nickname);
        account.setRole(AccountRole.CUSTOMER);
        account.setStatus(AccountStatus.ACTIVE);

        try {
            mapper.insert(account);
        } catch (DuplicateKeyException exception) {
            // 并发注册可能绕过前置查询，仍统一为可理解的业务冲突。
            throw new EmailAlreadyRegisteredException();
        }
        return toResponse(account);
    }

    public Optional<UserAccount> authenticate(LoginRequest request) {
        String email = normalizeEmail(request.email());
        validatePasswordBytes(request.password());
        UserAccount account = mapper.findByEmail(email);
        if (account == null) {
            passwordEncoder.matches(request.password(), DUMMY_PASSWORD_HASH);
            return Optional.empty();
        }
        boolean passwordMatches = passwordEncoder.matches(request.password(), account.getPasswordHash());
        if (!AccountStatus.ACTIVE.equals(account.getStatus()) || !passwordMatches) {
            return Optional.empty();
        }
        return Optional.of(account);
    }

    public Optional<AuthUserResponse> findActiveUser(long id) {
        if (id <= 0) {
            return Optional.empty();
        }
        UserAccount account = mapper.findById(id);
        if (account == null || !AccountStatus.ACTIVE.equals(account.getStatus())) {
            return Optional.empty();
        }
        return Optional.of(toResponse(account));
    }

    public AuthUserResponse toResponse(UserAccount account) {
        return new AuthUserResponse(account.getId(), account.getEmail(), account.getNickname(),
                account.getRole());
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new InvalidAuthInputException("email is required");
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > 254) {
            throw new InvalidAuthInputException("email length is invalid");
        }
        return normalized;
    }

    private String normalizeNickname(String nickname) {
        if (nickname == null || nickname.isBlank()) {
            throw new InvalidAuthInputException("nickname is required");
        }
        String normalized = nickname.trim();
        if (normalized.isEmpty() || normalized.length() > 50) {
            throw new InvalidAuthInputException("nickname length is invalid");
        }
        return normalized;
    }

    private void validatePasswordBytes(String password) {
        if (password == null) {
            throw new InvalidAuthInputException("password is required");
        }
        int length = password.getBytes(StandardCharsets.UTF_8).length;
        if (length < MIN_PASSWORD_BYTES || length > MAX_PASSWORD_BYTES) {
            throw new InvalidAuthInputException("password length is invalid");
        }
    }
}
