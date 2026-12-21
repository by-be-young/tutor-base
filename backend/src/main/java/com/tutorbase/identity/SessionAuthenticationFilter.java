package com.tutorbase.identity;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public final class SessionAuthenticationFilter extends OncePerRequestFilter {
    private final IdentityService identity;
    private final IdentityProperties properties;

    SessionAuthenticationFilter(IdentityService identity, IdentityProperties properties) {
        this.identity = identity;
        this.properties = properties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (Boolean.TRUE.equals(request.getAttribute(ApiTokenAuthenticationFilter.AUTHENTICATED_ATTRIBUTE))) {
            // 已由教师接入令牌认证：以令牌身份为准，不再读取会话 Cookie。
            chain.doFilter(request, response);
            return;
        }
        String token = cookie(request);
        identity.findSession(token).ifPresent(session -> {
            request.setAttribute(IdentityService.SESSION_ATTRIBUTE, session);
            AccountPrincipal principal = session.principal();
            if (principal != null) {
                String authority = "ROLE_" + principal.role().toUpperCase(java.util.Locale.ROOT);
                List<SimpleGrantedAuthority> authorities = principal.superAdmin()
                        ? List.of(
                                new SimpleGrantedAuthority(authority),
                                new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))
                        : List.of(new SimpleGrantedAuthority(authority));
                SecurityContextHolder.getContext().setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities));
            }
        });
        chain.doFilter(request, response);
    }

    String cookie(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        return Arrays.stream(request.getCookies())
                .filter(cookie -> properties.cookieName().equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    String cookieName() {
        return properties.cookieName();
    }
}
