package com.tutorbase.assistant;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** AI 助教配置与任务记录的持久化（表 {@code ai_assistant_config} / {@code ai_assistant_job}，迁移 V28）。 */
@Component
final class JdbcAiAssistantStore {

    private final JdbcClient jdbc;

    JdbcAiAssistantStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<ConfigRow> findConfig(long accountId) {
        return jdbc.sql("""
                SELECT account_id, provider, base_url, model, api_key_ciphertext, api_key_hint, enabled,
                       last_verified_at, last_verify_ok, last_verify_message, created_at, updated_at
                FROM public.ai_assistant_config
                WHERE account_id = :accountId
                """)
                .param("accountId", accountId)
                .query(JdbcAiAssistantStore::mapConfig)
                .optional();
    }

    /**
     * 新建或更新配置。
     *
     * @param replaceKey 是否用 {@code ciphertext}/{@code hint} 覆盖 API Key
     * @param clearKey   是否清空 API Key（与 {@code replaceKey} 互斥）
     */
    void upsertConfig(long accountId, String provider, String baseUrl, String model,
                      boolean replaceKey, byte[] ciphertext, String hint, boolean clearKey,
                      boolean enabled, Instant now) {
        OffsetDateTime timestamp = dbTime(now);
        jdbc.sql("""
                INSERT INTO public.ai_assistant_config
                    (account_id, provider, base_url, model, api_key_ciphertext, api_key_hint, enabled,
                     created_at, updated_at)
                VALUES (:accountId, :provider, :baseUrl, :model, :ciphertext, :hint, :enabled, :now, :now)
                ON CONFLICT (account_id) DO UPDATE
                    SET provider = EXCLUDED.provider,
                        base_url = EXCLUDED.base_url,
                        model = EXCLUDED.model,
                        enabled = EXCLUDED.enabled,
                        api_key_ciphertext = CASE
                            WHEN :replaceKey THEN EXCLUDED.api_key_ciphertext
                            WHEN :clearKey THEN NULL
                            ELSE public.ai_assistant_config.api_key_ciphertext
                        END,
                        api_key_hint = CASE
                            WHEN :replaceKey THEN EXCLUDED.api_key_hint
                            WHEN :clearKey THEN NULL
                            ELSE public.ai_assistant_config.api_key_hint
                        END,
                        last_verified_at = CASE
                            WHEN :replaceKey OR :clearKey THEN NULL
                            ELSE public.ai_assistant_config.last_verified_at
                        END,
                        last_verify_ok = CASE
                            WHEN :replaceKey OR :clearKey THEN NULL
                            ELSE public.ai_assistant_config.last_verify_ok
                        END,
                        last_verify_message = CASE
                            WHEN :replaceKey OR :clearKey THEN NULL
                            ELSE public.ai_assistant_config.last_verify_message
                        END,
                        updated_at = EXCLUDED.updated_at
                """)
                .param("accountId", accountId)
                .param("provider", provider)
                .param("baseUrl", baseUrl)
                .param("model", model)
                .param("ciphertext", replaceKey ? ciphertext : null)
                .param("hint", replaceKey ? hint : null)
                .param("replaceKey", replaceKey)
                .param("clearKey", clearKey)
                .param("enabled", enabled)
                .param("now", timestamp)
                .update();
    }

    void recordVerification(long accountId, boolean ok, String message, Instant now) {
        jdbc.sql("""
                UPDATE public.ai_assistant_config
                SET last_verified_at = :now,
                    last_verify_ok = :ok,
                    last_verify_message = :message,
                    updated_at = :now
                WHERE account_id = :accountId
                """)
                .param("accountId", accountId)
                .param("ok", ok)
                .param("message", truncate(message, 300))
                .param("now", dbTime(now))
                .update();
    }

    long insertJob(long accountId, String taskType, String status, String provider, String model,
                   String title, String summary, int promptTokens, int completionTokens,
                   int durationMs, String errorCode, String errorMessage, Instant now) {
        return jdbc.sql("""
                INSERT INTO public.ai_assistant_job
                    (account_id, task_type, status, provider, model, title, summary,
                     prompt_tokens, completion_tokens, duration_ms, error_code, error_message, created_at)
                VALUES (:accountId, :taskType, :status, :provider, :model, :title, :summary,
                        :promptTokens, :completionTokens, :durationMs, :errorCode, :errorMessage, :now)
                RETURNING id
                """)
                .param("accountId", accountId)
                .param("taskType", taskType)
                .param("status", status)
                .param("provider", provider)
                .param("model", model)
                .param("title", truncate(title, 200))
                .param("summary", truncate(summary, 1000))
                .param("promptTokens", Math.max(0, promptTokens))
                .param("completionTokens", Math.max(0, completionTokens))
                .param("durationMs", Math.max(0, durationMs))
                .param("errorCode", errorCode)
                .param("errorMessage", truncate(errorMessage, 500))
                .param("now", dbTime(now))
                .query(Long.class)
                .single();
    }

    List<JobRow> listJobs(long accountId, int limit) {
        return jdbc.sql("""
                SELECT id, task_type, status, provider, model, title, summary,
                       prompt_tokens, completion_tokens, duration_ms, error_code, error_message, created_at
                FROM public.ai_assistant_job
                WHERE account_id = :accountId
                ORDER BY created_at DESC, id DESC
                LIMIT :limit
                """)
                .param("accountId", accountId)
                .param("limit", Math.max(1, Math.min(limit, 100)))
                .query(JdbcAiAssistantStore::mapJob)
                .list();
    }

    UsageRow usage(long accountId, Instant sevenDaysAgo) {
        return jdbc.sql("""
                SELECT count(*) AS total_jobs,
                       count(*) FILTER (WHERE status = 'succeeded') AS succeeded_jobs,
                       count(*) FILTER (WHERE status = 'failed') AS failed_jobs,
                       COALESCE(sum(prompt_tokens), 0) AS prompt_tokens,
                       COALESCE(sum(completion_tokens), 0) AS completion_tokens,
                       count(*) FILTER (WHERE created_at >= :since) AS jobs_7d
                FROM public.ai_assistant_job
                WHERE account_id = :accountId
                """)
                .param("accountId", accountId)
                .param("since", dbTime(sevenDaysAgo))
                .query((rs, rowNumber) -> new UsageRow(
                        rs.getInt("total_jobs"),
                        rs.getInt("succeeded_jobs"),
                        rs.getInt("failed_jobs"),
                        rs.getLong("prompt_tokens"),
                        rs.getLong("completion_tokens"),
                        rs.getInt("jobs_7d")))
                .single();
    }

    private static ConfigRow mapConfig(ResultSet rs, int rowNumber) throws SQLException {
        return new ConfigRow(
                rs.getLong("account_id"),
                rs.getString("provider"),
                rs.getString("base_url"),
                rs.getString("model"),
                rs.getBytes("api_key_ciphertext"),
                rs.getString("api_key_hint"),
                rs.getBoolean("enabled"),
                instantOrNull(rs.getObject("last_verified_at", OffsetDateTime.class)),
                rs.getObject("last_verify_ok", Boolean.class),
                rs.getString("last_verify_message"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }

    private static JobRow mapJob(ResultSet rs, int rowNumber) throws SQLException {
        return new JobRow(
                rs.getLong("id"),
                rs.getString("task_type"),
                rs.getString("status"),
                rs.getString("provider"),
                rs.getString("model"),
                rs.getString("title"),
                rs.getString("summary"),
                rs.getInt("prompt_tokens"),
                rs.getInt("completion_tokens"),
                rs.getInt("duration_ms"),
                rs.getString("error_code"),
                rs.getString("error_message"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static Instant instantOrNull(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime dbTime(Instant value) {
        return OffsetDateTime.ofInstant(value, ZoneOffset.UTC);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    record ConfigRow(
            long accountId,
            String provider,
            String baseUrl,
            String model,
            byte[] apiKeyCiphertext,
            String apiKeyHint,
            boolean enabled,
            Instant lastVerifiedAt,
            Boolean lastVerifyOk,
            String lastVerifyMessage,
            Instant createdAt,
            Instant updatedAt) {

        boolean hasKey() {
            return apiKeyCiphertext != null && apiKeyCiphertext.length > 0;
        }
    }

    record JobRow(
            long id,
            String taskType,
            String status,
            String provider,
            String model,
            String title,
            String summary,
            int promptTokens,
            int completionTokens,
            int durationMs,
            String errorCode,
            String errorMessage,
            Instant createdAt) {
    }

    record UsageRow(
            int totalJobs,
            int succeededJobs,
            int failedJobs,
            long promptTokens,
            long completionTokens,
            int jobs7d) {
    }
}