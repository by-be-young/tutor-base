package com.tutorbase.assistant;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * AI 助教配置。
 *
 * @param encryptionKey  API Key 落库加密密钥；为空时回退到 {@code tutor.identity.csrf-secret}
 * @param requestTimeout 单次调用大模型的超时时间
 * @param maxOutputTokens 单次回答的最大输出 token 上限（请求里还会按任务收紧）
 * @param maxInputChars 单次任务允许提交的原始材料最大字符数
 * @param maxBatchSize 自动批改单次最多处理的待批题数
 */
@ConfigurationProperties("tutor.assistant")
public record AssistantProperties(
        @DefaultValue("") String encryptionKey,
        @DefaultValue("PT90S") Duration requestTimeout,
        @DefaultValue("4096") int maxOutputTokens,
        @DefaultValue("20000") int maxInputChars,
        @DefaultValue("10") int maxBatchSize) {

    public AssistantProperties {
        if (requestTimeout == null || requestTimeout.isNegative() || requestTimeout.isZero()) {
            requestTimeout = Duration.ofSeconds(90);
        }
        if (maxOutputTokens <= 0) {
            maxOutputTokens = 4096;
        }
        if (maxInputChars <= 0) {
            maxInputChars = 20000;
        }
        if (maxBatchSize <= 0 || maxBatchSize > 20) {
            maxBatchSize = 10;
        }
    }
}