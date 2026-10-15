package com.joylink.account.security;

import com.joylink.account.AccountRole;
import com.joylink.account.entity.Account;
import java.util.Collection;
import java.util.List;
import lombok.Getter;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

@Getter
public class AccountPrincipal implements UserDetails, CredentialsContainer {
    private static final long serialVersionUID = 1L;

    private final long accountId;
    private final String username;
    private final long authVersion;
    private final AccountRole role;
    private String password;

    public AccountPrincipal(Account account) {
        accountId = account.getId();
        username = account.getUsername();
        authVersion = account.getAuthVersion();
        role = account.getRole();
        password = account.getPasswordHash();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public void eraseCredentials() {
        password = null;
    }
}
