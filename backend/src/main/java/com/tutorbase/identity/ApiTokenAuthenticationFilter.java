package com.tutorbase.identity;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.tutorbase.shared.http.ApiProblem;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * 教师接入令牌认证过滤器。
 *
 * <p>带 {@code Authorization: Bearer ...} 的请求只按令牌认证：令牌无效直接 401（不回退会话或匿名），
 * 有效但请求路径不在课件接口白名单内返回 403。认证成功后与网页管理员会话使用相同的
 * {@link AccountPrincipal} 与角色权限，并标记请求属性让 CSRF 过滤器放行。
 */
@Component
public final class ApiTokenAuthenticationFilter extends OncePerRequestFilter {
    /** 请求属性：本请求已由令牌认证（CSRF 过滤器据此放行）。 */
    static final String AUTHENTICATED_ATTRIBUTE = ApiTokenAuthenticationFilter.class.getName() + ".authenticated";

    private static final String BEARER = "Bearer ";
    private static final List<String> ALLOWED_PREFIXES = List.of(
            "/api/v1/admin/courseware/workspace/",
            "/api/v1/admin/courseware/articles",
            "/api/v1/admin/courseware/drafts",
            "/api/v1/admin/courseware/folders",
            "/api/v1/admin/courseware/media",
            "/api/v1/admin/courseware/templates",
            "/api/v1/admin/courseware/layouts",
            "/api/v1/admin/courseware/import",
            "/api/v1/admin/courseware/export",
            "/api/v1/admin/courseware/releases",
            "/api/v1/admin/courseware/overview");
    private static final Pattern ANSWER_KEYS_PATTERN = Pattern.compile("^/api/v1/admin/articles/\\d+/answer-keys$");

    private final ApiTokenService tokens;
    private final ObjectMapper objectMapper;

    ApiTokenAuthenticationFilter(ApiTokenService tokens, ObjectMapper objectMapper) {
        this.tokens = tokens;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            chain.doFilter(request, response);
            return;
        }
        String rawToken = header.substring(BEARER.length()).trim();
        if (rawToken.isEmpty()) {
            writeProblem(request, response, HttpStatus.UNAUTHORIZED, "invalid_api_token",
                    "令牌无效", "请使用有效的教师接入令牌。");
            return;
        }

        ApiTokenService.Authenticated authenticated;
        try {
            authenticated = tokens.authenticate(rawToken).orElse(null);
        } catch (ApiTokenRateLimiter.RateLimited rateLimited) {
            long retryAfter = Math.max(1, rateLimited.retryAfter().toSeconds());
            response.setHeader("Retry-After", Long.toString(retryAfter));
            writeProblem(request, response, HttpStatus.TOO_MANY_REQUESTS, "rate_limited",
                    "请求过于频繁", "令牌请求超过频率上限，请稍后重试。");
            return;
        }
        if (authenticated == null) {
            writeProblem(request, response, HttpStatus.UNAUTHORIZED, "invalid_api_token",
                    "令牌无效", "令牌无效、已过期、已吊销，或账户不可用。");
            return;
        }
        if (!allowed(request)) {
            writeProblem(request, response, HttpStatus.FORBIDDEN, "api_token_scope_forbidden",
                    "令牌无权访问该接口", "教师接入令牌只能访问课件上传相关接口。");
            return;
        }

        AccountPrincipal principal = authenticated.principal();
        String authority = "ROLE_" + principal.role().toUpperCase(Locale.ROOT);
        List<SimpleGrantedAuthority> authorities = principal.superAdmin()
                ? List.of(new SimpleGrantedAuthority(authority), new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))
                : List.of(new SimpleGrantedAuthority(authority));
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, authorities));
        request.setAttribute(AUTHENTICATED_ATTRIBUTE, Boolean.TRUE);
        ApiTokenContext.set(authenticated.tokenId());
        try {
            chain.doFilter(request, response);
        } finally {
            ApiTokenContext.clear();
        }
    }

    private static boolean allowed(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        return isAllowedPath(path);
    }

    /** 令牌可访问的路径白名单（仅课件上传相关接口）。 */
    static boolean isAllowedPath(String path) {
        if (ANSWER_KEYS_PATTERN.matcher(path).matches()) {
            return true;
        }
        return ALLOWED_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private void writeProblem(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String code,
            String title,
            String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(),
                ApiProblem.create(status, code, title, detail, request));
    }
}