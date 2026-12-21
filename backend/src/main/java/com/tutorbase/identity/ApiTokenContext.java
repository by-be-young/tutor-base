package com.tutorbase.identity;

/**
 * 当前请求若由教师接入令牌认证，记录对应令牌 ID；网页会话请求为 {@code null}。
 *
 * <p>由 {@link ApiTokenAuthenticationFilter} 在请求进入时设置、结束时清理；
 * 课件服务的操作日志据此写入 {@code course_operation_log.api_token_id}，区分网页与 Agent 操作。
 */
public final class ApiTokenContext {
    private static final ThreadLocal<Long> CURRENT_TOKEN_ID = new ThreadLocal<>();

    private ApiTokenContext() {
    }

    public static Long currentTokenId() {
        return CURRENT_TOKEN_ID.get();
    }

    static void set(long tokenId) {
        CURRENT_TOKEN_ID.set(tokenId);
    }

    static void clear() {
        CURRENT_TOKEN_ID.remove();
    }
}