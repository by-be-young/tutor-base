package com.tutorbase.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 教师接入令牌（Teacher API Token）：签发、列表、吊销与认证。
 *
 * <p>明文形如 {@code tbt_pat_<43 位 Base64URL>}，只在创建时返回一次；库里只存 SHA-256 哈希与
 * 用于辨认的 hint。令牌绑定单一管理员账户，认证成功后与该账户的网页会话具有相同的
 * {@link AccountPrincipal}，由过滤器再做课件接口白名单校验。
 */
@Service
class ApiTokenService {
    static final String TOKEN_PREFIX = "tbt_pat_";
    static final int DEFAULT_EXPIRY_DAYS = 30;
    static final int MAX_EXPIRY_DAYS = 90;
    static final int NAME_MAX_LENGTH = 60;

    private static final int TOKEN_BYTES = 32;
    private static final int HINT_PREFIX_LENGTH = 12;
    private static final int HINT_SUFFIX_LENGTH = 4;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ApiTokenStore store;
    private final ApiTokenRateLimiter rateLimiter;
    private final Clock clock;

    ApiTokenService(ApiTokenStore store, ApiTokenRateLimiter rateLimiter, Clock clock) {
        this.store = store;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    @Transactional
    Created create(long accountId, String name, Integer expiresInDays) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.length() > NAME_MAX_LENGTH) {
            throw new InvalidRequest("令牌名称不能为空，且不超过 " + NAME_MAX_LENGTH + " 个字符。");
        }
        int days = expiresInDays == null ? DEFAULT_EXPIRY_DAYS : expiresInDays;
        if (days < 1 || days > MAX_EXPIRY_DAYS) {
            throw new InvalidRequest("有效期必须在 1 到 " + MAX_EXPIRY_DAYS + " 天之间。");
        }
        String token = newToken();
        Instant now = clock.instant();
        Instant expiresAt = now.plus(days, ChronoUnit.DAYS);
        String hint = hintOf(token);
        long id = store.insert(accountId, trimmed, hash(token), hint, expiresAt, now);
        return new Created(id, trimmed, token, hint, List.of("courseware"), expiresAt, now);
    }

    @Transactional(readOnly = true)
    List<Summary> list(long accountId) {
        Instant now = clock.instant();
        return store.list(accountId).stream()
                .map(row -> new Summary(
                        row.id(),
                        row.name(),
                        row.tokenHint(),
                        row.scopes(),
                        row.createdAt(),
                        row.expiresAt(),
                        row.lastUsedAt(),
                        row.revokedAt(),
                        statusOf(row, now)))
                .toList();
    }

    @Transactional
    void revoke(long accountId, long tokenId) {
        if (!store.revoke(accountId, tokenId, clock.instant())) {
            throw new NotFound();
        }
    }

    /**
     * 认证 Bearer 令牌。格式合法才进入限流与查库；无效、过期、吊销、账号不可用一律返回 empty，
     * 调用方统一回 401，不向外界区分具体原因。
     */
    Optional<Authenticated> authenticate(String rawToken) {
        if (rawToken == null || !rawToken.startsWith(TOKEN_PREFIX)
                || rawToken.length() < TOKEN_PREFIX.length() + 16 || rawToken.length() > 128) {
            return Optional.empty();
        }
        byte[] tokenHash = hash(rawToken);
        rateLimiter.check(HexFormat.of().formatHex(tokenHash));
        Instant now = clock.instant();
        Optional<ApiTokenStore.AuthenticatedRow> row = store.findByHash(tokenHash, now);
        if (row.isEmpty()) {
            return Optional.empty();
        }
        ApiTokenStore.AuthenticatedRow found = row.get();
        store.touchLastUsed(found.tokenId(), now);
        return Optional.of(new Authenticated(found.principal(), found.tokenId(), found.scopes()));
    }

    static String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hintOf(String token) {
        return token.substring(0, Math.min(HINT_PREFIX_LENGTH, token.length()))
                + "…" + token.substring(Math.max(0, token.length() - HINT_SUFFIX_LENGTH));
    }

    static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("缺少 SHA-256 实现", exception);
        }
    }

    private static String statusOf(ApiTokenStore.TokenRow row, Instant now) {
        if (row.revokedAt() != null) {
            return "revoked";
        }
        return row.expiresAt().isAfter(now) ? "active" : "expired";
    }

    record Created(
            long id,
            String name,
            String token,
            String hint,
            List<String> scopes,
            Instant expiresAt,
            Instant createdAt) {
    }

    record Summary(
            long id,
            String name,
            String hint,
            List<String> scopes,
            Instant createdAt,
            Instant expiresAt,
            Instant lastUsedAt,
            Instant revokedAt,
            String status) {
    }

    record Authenticated(AccountPrincipal principal, long tokenId, List<String> scopes) {
    }

    static final class InvalidRequest extends RuntimeException {
        InvalidRequest(String message) {
            super(message);
        }
    }

    static final class NotFound extends RuntimeException {
        NotFound() {
            super("令牌不存在或不属于当前账户。");
        }
    }
}