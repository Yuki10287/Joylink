package com.joylink.account.security;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joylink.account.entity.Account;
import com.joylink.account.mapper.AccountMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AccountUserDetailsService implements UserDetailsService {
    private final AccountMapper accounts;

    @Override
    public UserDetails loadUserByUsername(String username) {
        var account = accounts.selectOne(Wrappers.<Account>lambdaQuery().eq(Account::getUsername, username));
        if (account == null) {
            throw new UsernameNotFoundException("Account not found");
        }
        return new AccountPrincipal(account);
    }
}
