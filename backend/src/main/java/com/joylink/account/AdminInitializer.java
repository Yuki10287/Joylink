package com.joylink.account;

import com.joylink.account.dto.RegisterRequest;
import com.joylink.account.service.AccountService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class AdminInitializer implements ApplicationRunner {
    private final AccountService accounts;
    private final RegisterRequest input = new RegisterRequest();

    public AdminInitializer(AccountService accounts,
            @Value("${joylink.admin.username:}") String username,
            @Value("${joylink.admin.password:}") String password,
            @Value("${joylink.admin.email:}") String email) {
        this.accounts = accounts;
        input.setUsername(username);
        input.setPassword(password);
        input.setEmail(email);
    }

    @Override
    public void run(ApplicationArguments args) {
        if (StringUtils.hasText(input.getUsername())) {
            accounts.initializeAdmin(input);
        }
    }
}
