package com.tutorbase.identity;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** 教师接入令牌的持久化（表 {@code public.account_api_token}，迁移 V27）。 */
@Component
final class ApiTokenStore {
    private static final int LAST_USED_WRITE_INTERVAL_SECONDS = 60;

    private final JdbcClient jdbc;

    ApiTokenStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    long insert(long accountId, String name, byte[] tokenHash, String tokenHint, Instant expiresAt, Instant now) {
        return jdbc.sql("""
                INSERT INTO public.account_api_token
                    (account_id, name, token_hash, token_hint, expires_at, created_at)
                VALUES (:accountId, :name, :hash, :hint, :expiresAt, :now)
                RETURNING id
                """).param("accountId", accountId)
                .param("name", name)
                .param("hash", tokenHash)
                .param("hint", tokenHint)
                .param("expiresAt", dbTime(expiresAt))
                .param("now", dbTime(now))
                .query(Long.class)
                .single();
    }

    List<TokenRow> list(long accountId) {
        return jdbc.sql("""
                SELECT id, name, token_hint, scopes, expires_at, last_used_at, revoked_at, created_at
                FROM public.account_api_token
                WHERE account_id = :accountId
                ORDER BY created_at DESC, id DESC
                """).param("accountId", accountId)
                .query(ApiTokenStore::tokenRow)
                .list();
    }

    Optional<AuthenticatedRow> findByHash(byte[] tokenHash, Instant now) {
        return jdbc.sql("""
                SELECT t.id AS token_id, t.scopes,
                       a.id AS account_id, a.learner_id, a.username, a.role, a.is_super_admin
                FROM public.account_api_token t
                JOIN public.account a ON a.id = t.account_id
                WHERE t.token_hash = :hash
                  AND t.revoked_at IS NULL
                  AND t.expires_at > :now
                  AND a.status = 'active'
                  AND a.role = 'administrator'
                """).param("hash", tokenHash)
                .param("now", dbTime(now))
                .query((rs, rowNum) -> new AuthenticatedRow(
                        rs.getLong("token_id"),
                        new AccountPrincipal(
                                rs.getLong("account_id"),
                                rs.getObject("learner_id", Long.class),
                                rs.getString("username"),
                                rs.getString("role"),
                                rs.getBoolean("is_super_admin")),
                        readScopes(rs)))
                .optional();
    }

    /** 同一令牌 60 秒内最多写一次 last_used_at，避免每个请求都产生一次写放大。 */
    void touchLastUsed(long tokenId, Instant now) {
        jdbc.sql("""
                UPDATE public.account_api_token
                SET last_used_at = :now
                WHERE id = :tokenId
                  AND (last_used_at IS NULL OR last_used_at < :threshold)
                """).param("now", dbTime(now))
                .param("tokenId", tokenId)
                .param("threshold", dbTime(now.minusSeconds(LAST_USED_WRITE_INTERVAL_SECONDS)))
                .update();
    }

    /** 吊销（幂等）；返回是否找到了属于该账户的令牌。 */
    boolean revoke(long accountId, long tokenId, Instant now) {
        return jdbc.sql("""
                UPDATE public.account_api_token
                SET revoked_at = COALESCE(revoked_at, :now)
                WHERE id = :tokenId AND account_id = :accountId
                """).param("now", dbTime(now))
                .param("tokenId", tokenId)
                .param("accountId", accountId)
                .update() > 0;
    }

    private static TokenRow tokenRow(ResultSet rs, int rowNumber) throws SQLException {
        return new TokenRow(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("token_hint"),
                readScopes(rs),
                rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
                instantOrNull(rs.getObject("last_used_at", OffsetDateTime.class)),
                instantOrNull(rs.getObject("revoked_at", OffsetDateTime.class)),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static List<String> readScopes(ResultSet rs) throws SQLException {
        java.sql.Array array = rs.getArray("scopes");
        if (array == null) {
            return List.of();
        }
        Object[] values = (Object[]) array.getArray();
        return Arrays.stream(values).map(String::valueOf).toList();
    }

    private static Instant instantOrNull(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime dbTime(Instant value) {
        return OffsetDateTime.ofInstant(value, ZoneOffset.UTC);
    }

    record TokenRow(
            long id,
            String name,
            String tokenHint,
            List<String> scopes,
            Instant expiresAt,
            Instant lastUsedAt,
            Instant revokedAt,
            Instant createdAt) {
    }

    record AuthenticatedRow(long tokenId, AccountPrincipal principal, List<String> scopes) {
    }
}