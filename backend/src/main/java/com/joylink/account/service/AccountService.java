package com.joylink.account.service;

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

    /** 在调用方事务内共享锁定账户，阻止改密后的旧会话继续写入。 */
    void checkSessionForOperation(long accountId, long authVersion);

    /** 在发货事务内共享锁定账户，读取本次通知使用的邮箱。 */
    String getEmailForShipment(long customerId);

    void initializeAdmin(@Valid RegisterRequest request);
}
