package com.joylink.account;

import com.joylink.account.dto.AccountProfile;
import com.joylink.account.dto.ChangePasswordRequest;
import com.joylink.account.dto.RegisterRequest;
import com.joylink.account.dto.UpdateProfileRequest;
import jakarta.validation.Valid;

public interface AccountService {
    AccountProfile register(@Valid RegisterRequest request);

    AccountProfile getProfile(long accountId);

    AccountProfile updateProfile(long accountId, long authVersion, @Valid UpdateProfileRequest request);

    void changePassword(long accountId, long authVersion, @Valid ChangePasswordRequest request);

    boolean isSessionCurrent(long accountId, long authVersion);

    void initializeAdmin(@Valid RegisterRequest request);
}
