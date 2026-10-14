package com.joylink.account.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.joylink.account.auth.dto.LoginRequest;
import com.joylink.account.auth.dto.RegisterRequest;
import com.joylink.account.auth.exception.EmailAlreadyRegisteredException;
import com.joylink.account.auth.exception.InvalidAuthInputException;
import com.joylink.account.auth.mapper.UserAccountMapper;
import com.joylink.account.auth.model.AccountRole;
import com.joylink.account.auth.model.AccountStatus;
import com.joylink.account.auth.model.UserAccount;
import com.joylink.account.auth.service.impl.AuthServiceImpl;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
// AI 辅助：认证服务测试经 Codex 协助整理，密码和账户边界由项目使用者复核。
class AuthServiceTest {

    @Mock
    private UserAccountMapper mapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    void registerNormalizesEmailCreatesCustomerAndStoresOnlyHash() {
        when(mapper.findByEmail("alice@example.com")).thenReturn(null);
        when(passwordEncoder.encode("Secret!123")).thenReturn("$2a$10$hashed-value");
        when(mapper.insert(any(UserAccount.class))).thenAnswer(invocation -> {
            UserAccount account = invocation.getArgument(0);
            account.setId(17L);
            return 1;
        });

        var result = new AuthServiceImpl(mapper, passwordEncoder)
                .register(new RegisterRequest(" Alice@Example.COM ", " Alice ", "Secret!123"));

        ArgumentCaptor<UserAccount> captor = ArgumentCaptor.forClass(UserAccount.class);
        verify(mapper).insert(captor.capture());
        UserAccount account = captor.getValue();
        assertThat(account.getId()).isEqualTo(17L);
        assertThat(account.getEmail()).isEqualTo("alice@example.com");
        assertThat(account.getNickname()).isEqualTo("Alice");
        assertThat(account.getRole()).isEqualTo(AccountRole.CUSTOMER);
        assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(account.getPasswordHash()).isEqualTo("$2a$10$hashed-value");
        assertThat(account.getPasswordHash()).doesNotContain("Secret!123");
        assertThat(result.id()).isEqualTo(17L);
        assertThat(result.role()).isEqualTo(AccountRole.CUSTOMER);
    }

    @Test
    void registerUsesUtf8ByteLengthForMultibytePassword() {
        when(mapper.findByEmail("multi@example.com")).thenReturn(null);
        when(passwordEncoder.encode("密码啊")).thenReturn("$2a$10$hashed-value");
        when(mapper.insert(any(UserAccount.class))).thenAnswer(invocation -> {
            UserAccount account = invocation.getArgument(0);
            account.setId(18L);
            return 1;
        });

        var result = new AuthServiceImpl(mapper, passwordEncoder)
                .register(new RegisterRequest("multi@example.com", "多字节", "密码啊"));

        assertThat(result.id()).isEqualTo(18L);
        verify(passwordEncoder).encode("密码啊");
    }

    @Test
    void registerRejectsPasswordBelowUtf8ByteBoundary() {
        assertThatThrownBy(() -> new AuthServiceImpl(mapper, passwordEncoder)
                .register(new RegisterRequest("short@example.com", "Alice", "short")))
                .isInstanceOf(InvalidAuthInputException.class);
        verify(mapper, never()).findByEmail(any());
    }

    @Test
    void registerRejectsPasswordAboveUtf8ByteBoundary() {
        String tooLong = "a".repeat(73);

        assertThatThrownBy(() -> new AuthServiceImpl(mapper, passwordEncoder)
                .register(new RegisterRequest("long@example.com", "Alice", tooLong)))
                .isInstanceOf(InvalidAuthInputException.class);
        verify(mapper, never()).findByEmail(any());
    }

    @Test
    void registerMapsDuplicateEmailToBusinessConflict() {
        UserAccount existing = new UserAccount();
        existing.setId(1L);
        when(mapper.findByEmail("alice@example.com")).thenReturn(existing);

        assertThatThrownBy(() -> new AuthServiceImpl(mapper, passwordEncoder)
                .register(new RegisterRequest("alice@example.com", "Alice", "Secret!123")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        verify(passwordEncoder, never()).encode(any());
        verify(mapper, never()).insert(any(UserAccount.class));
    }

    @Test
    void concurrentDuplicateIsAlsoMappedToConflict() {
        when(mapper.findByEmail("alice@example.com")).thenReturn(null);
        when(passwordEncoder.encode("Secret!123")).thenReturn("hash");
        when(mapper.insert(any(UserAccount.class))).thenThrow(new DuplicateKeyException("uk"));

        assertThatThrownBy(() -> new AuthServiceImpl(mapper, passwordEncoder)
                .register(new RegisterRequest("alice@example.com", "Alice", "Secret!123")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

    @Test
    void authenticateReturnsActiveAccountOnlyWhenPasswordMatches() {
        UserAccount account = account(9L, "alice@example.com", "hash", AccountStatus.ACTIVE);
        when(mapper.findByEmail("alice@example.com")).thenReturn(account);
        when(passwordEncoder.matches("Secret!123", "hash")).thenReturn(true);

        Optional<UserAccount> result = new AuthServiceImpl(mapper, passwordEncoder)
                .authenticate(new LoginRequest(" Alice@Example.COM ", "Secret!123"));

        assertThat(result).containsSame(account);
    }

    @Test
    void unknownEmailStillPerformsDummyPasswordComparison() {
        when(mapper.findByEmail("missing@example.com")).thenReturn(null);
        when(passwordEncoder.matches("Secret!123",
                "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy"))
                .thenReturn(false);

        assertThat(new AuthServiceImpl(mapper, passwordEncoder)
                .authenticate(new LoginRequest("missing@example.com", "Secret!123")))
                .isEmpty();
        verify(passwordEncoder).matches("Secret!123",
                "$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy");
    }

    @Test
    void dummyHashIsAValidBcryptHashForUnknownEmailPath() {
        when(mapper.findByEmail("missing@example.com")).thenReturn(null);

        assertThat(new AuthServiceImpl(mapper, new BCryptPasswordEncoder())
                .authenticate(new LoginRequest("missing@example.com", "Secret!123")))
                .isEmpty();
    }

    @Test
    void disabledAccountCannotAuthenticateOrBecomeCurrentUser() {
        UserAccount account = account(9L, "alice@example.com", "hash", AccountStatus.DISABLED);
        when(mapper.findByEmail("alice@example.com")).thenReturn(account);
        when(mapper.selectById(9L)).thenReturn(account);
        when(passwordEncoder.matches("Secret!123", "hash")).thenReturn(true);

        assertThat(new AuthServiceImpl(mapper, passwordEncoder)
                .authenticate(new LoginRequest("alice@example.com", "Secret!123")))
                .isEmpty();
        assertThat(new AuthServiceImpl(mapper, passwordEncoder).findActiveUser(9L)).isEmpty();
        verify(passwordEncoder).matches("Secret!123", "hash");
    }

    private UserAccount account(long id, String email, String hash, AccountStatus status) {
        UserAccount account = new UserAccount();
        account.setId(id);
        account.setEmail(email);
        account.setPasswordHash(hash);
        account.setNickname("Alice");
        account.setRole(AccountRole.CUSTOMER);
        account.setStatus(status);
        return account;
    }
}
