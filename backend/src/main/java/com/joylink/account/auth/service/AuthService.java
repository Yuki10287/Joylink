package com.joylink.account.auth.service;

import com.joylink.account.auth.dto.AuthUserResponse;
import com.joylink.account.auth.dto.LoginRequest;
import com.joylink.account.auth.dto.RegisterRequest;
import com.joylink.account.auth.model.UserAccount;
import java.util.Optional;

/** Public business contract. */
public interface AuthService {
    String emailForUser(long userId);
    AuthUserResponse register(RegisterRequest request);
    Optional<UserAccount> authenticate(LoginRequest request);
    Optional<AuthUserResponse> findActiveUser(long id);
    AuthUserResponse toResponse(UserAccount account);
}
