package com.joylink.account.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joylink.account.AccountRole;
import com.joylink.account.dto.AccountProfile;
import com.joylink.account.dto.ChangePasswordRequest;
import com.joylink.account.dto.RegisterRequest;
import com.joylink.account.dto.UpdateProfileRequest;
import com.joylink.account.entity.Account;
import com.joylink.account.mapper.AccountMapper;
import com.joylink.account.service.AccountService;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

@Service
@Validated
@RequiredArgsConstructor
public class DefaultAccountService implements AccountService {
    private final AccountMapper accounts;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public AccountProfile register(RegisterRequest request) {
        return createAccount(request, AccountRole.CUSTOMER);
    }

    @Override
    public AccountProfile getProfile(long accountId) {
        var account = accounts.selectById(accountId);
        if (account == null) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }
        return AccountProfile.from(account);
    }

    @Override
    @Transactional
    public AccountProfile updateProfile(long accountId, long authVersion, UpdateProfileRequest request) {
        var account = lockCurrentAccount(accountId, authVersion);
        accounts.update(Wrappers.<Account>lambdaUpdate().eq(Account::getId, accountId)
                .set(Account::getNickname, request.getNickname()).set(Account::getEmail, request.getEmail()));
        account.setNickname(request.getNickname());
        account.setEmail(request.getEmail());
        return AccountProfile.from(account);
    }

    @Override
    @Transactional
    public void changePassword(long accountId, long authVersion, ChangePasswordRequest request) {
        var account = lockCurrentAccount(accountId, authVersion);
        if (!passwordEncoder.matches(request.getCurrentPassword(), account.getPasswordHash())) {
            throw new BusinessException(ErrorCode.CURRENT_PASSWORD_INCORRECT);
        }
        accounts.update(Wrappers.<Account>lambdaUpdate().eq(Account::getId, accountId)
                .set(Account::getPasswordHash, passwordEncoder.encode(request.getNewPassword()))
                .set(Account::getAuthVersion, authVersion + 1));
    }

    @Override
    public boolean isSessionCurrent(long accountId, long authVersion) {
        var account = accounts.selectOne(Wrappers.<Account>lambdaQuery()
                .select(Account::getAuthVersion).eq(Account::getId, accountId));
        return account != null && account.getAuthVersion() == authVersion;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void checkSessionForOperation(long accountId, long authVersion) {
        var account = accounts.selectOne(Wrappers.<Account>lambdaQuery()
                .select(Account::getAuthVersion).eq(Account::getId, accountId).last("FOR SHARE"));
        if (account == null || account.getAuthVersion() != authVersion) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }
    }

    @Override
    @Transactional
    public void initializeAdmin(RegisterRequest request) {
        if (!accounts.exists(Wrappers.<Account>lambdaQuery().eq(Account::getRole, AccountRole.ADMIN))) {
            createAccount(request, AccountRole.ADMIN);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public String getEmailForShipment(long customerId) {
        return accounts.selectOne(Wrappers.<Account>lambdaQuery()
                .select(Account::getEmail).eq(Account::getId, customerId).last("FOR SHARE")).getEmail();
    }

    private AccountProfile createAccount(RegisterRequest request, AccountRole role) {
        var account = new Account();
        account.setUsername(request.getUsername());
        account.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        account.setAuthVersion(0L);
        account.setNickname(StringUtils.hasText(request.getNickname()) ? request.getNickname() : request.getUsername());
        account.setEmail(request.getEmail());
        account.setRole(role);
        try {
            accounts.insert(account);
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ErrorCode.USERNAME_ALREADY_EXISTS);
        }
        return AccountProfile.from(accounts.selectById(account.getId()));
    }

    private Account lockCurrentAccount(long accountId, long authVersion) {
        // 账户修改先锁行，再核对版本；等待锁的旧会话不能覆盖改密后的账户。
        var account = accounts.selectOne(Wrappers.<Account>lambdaQuery()
                .eq(Account::getId, accountId).last("FOR UPDATE"));
        if (account == null || account.getAuthVersion() != authVersion) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }
        return account;
    }
}
