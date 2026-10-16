package com.joylink.account.security;

import com.joylink.account.service.AccountService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor
public class AccountSessionFilter extends OncePerRequestFilter {
    private final AccountService accounts;
    private final LogoutHandler logoutHandler;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return ("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()))
                && request.getServletPath().startsWith("/media/covers/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AccountPrincipal principal
                && !accounts.isSessionCurrent(principal.getAccountId(), principal.getAuthVersion())) {
            logoutHandler.logout(request, response, authentication);
            throw new InsufficientAuthenticationException("Account session expired");
        }
        chain.doFilter(request, response);
    }
}
