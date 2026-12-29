package com.tutorbase.assistant;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpStatus;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * OpenAI 兼容的 {@code POST {baseUrl}/chat/completions} 客户端（DeepSeek、OpenAI、Moonshot、
 * 通义千问兼容模式、智谱 等均使用该协议）。
 *
 * <p>只读取 {@code choices[0].message.content} 与 {@code usage}；上游错误响应只提取
 * {@code error.message} 的前 200 字符作为提示，绝不回显 API Key 或完整请求体。
 */
final class OpenAiCompatibleChatClient implements AiChatClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_ERROR_DETAIL_CHARS = 200;

    private final AssistantProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient http;

    OpenAiCompatibleChatClient(AssistantProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.http = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public ChatResult complete(ChatRequest request) {
        String url = chatCompletionsUrl(request.baseUrl());
        Map<String, Object> body = buildRequestBody(request);

        String payload;
        try {
            payload = objectMapper.writeValueAsString(body);
        } catch (JacksonException exception) {
            throw new IllegalStateException("无法序列化 AI 请求体", exception);
        }

        HttpRequest httpRequest;
        try {
            httpRequest = HttpRequest.newBuilder(URI.create(url))
                    .timeout(properties.requestTimeout())
                    .header("Authorization", "Bearer " + request.apiKey())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
        } catch (IllegalArgumentException exception) {
            throw new AssistantFailures.Upstream("ai_upstream_unreachable", HttpStatus.BAD_GATEWAY,
                    "AI 服务地址不合法，请检查 Base URL");
        }

        long startedNanos = System.nanoTime();
        HttpResponse<String> response;
        try {
            response = http.send(httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException exception) {
            throw new AssistantFailures.Upstream("ai_upstream_timeout", HttpStatus.GATEWAY_TIMEOUT,
                    "AI 服务响应超时，请稍后重试或换用更快的模型");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssistantFailures.Upstream("ai_upstream_unreachable", HttpStatus.BAD_GATEWAY,
                    "AI 请求被中断，请重试");
        } catch (IOException exception) {
            throw new AssistantFailures.Upstream("ai_upstream_unreachable", HttpStatus.BAD_GATEWAY,
                    "无法连接 AI 服务，请检查 Base URL 与服务器网络");
        }
        long durationMs = Math.max(0, (System.nanoTime() - startedNanos) / 1_000_000);

        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            throw mapUpstreamError(status, response.body(), request.apiKey());
        }
        return parseSuccess(response.body(), durationMs, request.model(), request.apiKey());
    }

    static String chatCompletionsUrl(String baseUrl) {
        String normalized = baseUrl == null ? "" : baseUrl.strip();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (normalized.endsWith("/chat/completions")) {
            return normalized;
        }
        return normalized + "/chat/completions";
    }

    /** 构造 OpenAI 兼容的请求体；单独拆出便于在不发网络请求的情况下断言请求字段。 */
    static Map<String, Object> buildRequestBody(ChatRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", request.model());
        body.put("messages", List.of(
                Map.of("role", "system", "content", request.systemPrompt()),
                Map.of("role", "user", "content", request.userPrompt())));
        // DeepSeek V4 系列默认开启思考模式（effort=high）：思维链会占用 max_tokens、
        // 让 temperature 失效并显著拖慢逐题批改，本平台的 JSON 任务统一显式关闭思考模式
        if (isOfficialDeepSeekHost(request.baseUrl())) {
            body.put("thinking", Map.of("type", "disabled"));
        }
        body.put("temperature", request.temperature());
        body.put("max_tokens", request.maxTokens());
        body.put("stream", false);
        // DeepSeek reasoner / o1 / o3 等推理模型不支持 response_format，跳过以避免 400
        if (request.jsonMode() && !isReasoningModel(request.model())) {
            body.put("response_format", Map.of("type", "json_object"));
        }
        return body;
    }

    /** 只有请求发往 DeepSeek 官方域名时才附带其专有参数，避免第三方网关因未知字段拒绝请求。 */
    static boolean isOfficialDeepSeekHost(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return false;
        }
        try {
            String host = URI.create(baseUrl.strip()).getHost();
            if (host == null) {
                return false;
            }
            String lower = host.toLowerCase(Locale.ROOT);
            return lower.equals("deepseek.com") || lower.endsWith(".deepseek.com");
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static boolean isReasoningModel(String model) {
        if (model == null) {
            return false;
        }
        String lower = model.toLowerCase(Locale.ROOT);
        return lower.contains("reasoner") || lower.startsWith("o1") || lower.startsWith("o3");
    }

    private ChatResult parseSuccess(String responseBody, long durationMs, String requestedModel, String apiKey) {
        JsonNode root;
        try {
            root = objectMapper.readTree(responseBody == null ? "" : responseBody);
        } catch (JacksonException exception) {
            throw new AssistantFailures.Upstream("ai_upstream_error", HttpStatus.BAD_GATEWAY,
                    "AI 服务返回了无法解析的响应");
        }
        JsonNode choices = root == null ? null : root.path("choices");
        if (choices == null || !choices.isArray() || choices.isEmpty()) {
            throw new AssistantFailures.Upstream("ai_upstream_error", HttpStatus.BAD_GATEWAY,
                    "AI 服务没有返回任何回答");
        }
        String content = choices.get(0).path("message").path("content").asString("").strip();
        if (content.isEmpty()) {
            if ("length".equals(choices.get(0).path("finish_reason").asString(""))) {
                throw new AssistantFailures.Upstream("ai_upstream_error", HttpStatus.BAD_GATEWAY,
                        "AI 输出达到长度上限被截断，请重试或换用更快的模型");
            }
            throw new AssistantFailures.Upstream("ai_upstream_error", HttpStatus.BAD_GATEWAY,
                    "AI 服务返回了空回答，请重试或更换模型");
        }
        JsonNode usage = root.path("usage");
        int promptTokens = Math.max(0, usage.path("prompt_tokens").asInt(0));
        int completionTokens = Math.max(0, usage.path("completion_tokens").asInt(0));
        String model = root.path("model").asString(requestedModel);
        if (model == null || model.isBlank()) {
            model = requestedModel;
        }
        if (content.contains(apiKey)) {
            content = content.replace(apiKey, "***");
        }
        return new ChatResult(content, promptTokens, completionTokens,
                model.length() > 120 ? model.substring(0, 120) : model, durationMs);
    }

    private AssistantFailures.Upstream mapUpstreamError(int status, String responseBody, String apiKey) {
        String detail = extractErrorMessage(responseBody, apiKey);
        if (status == 401 || status == 403) {
            return new AssistantFailures.Upstream("ai_upstream_auth_failed", HttpStatus.BAD_GATEWAY,
                    "API Key 无效或没有调用权限，请检查密钥是否正确" + suffix(detail));
        }
        if (status == 429) {
            return new AssistantFailures.Upstream("ai_upstream_rate_limited", HttpStatus.BAD_GATEWAY,
                    "AI 服务请求过于频繁或账户余额不足，请稍后重试" + suffix(detail));
        }
        if (status == 404) {
            return new AssistantFailures.Upstream("ai_upstream_error", HttpStatus.BAD_GATEWAY,
                    "AI 服务地址或模型不存在，请检查 Base URL 与模型名" + suffix(detail));
        }
        if (status >= 500) {
            return new AssistantFailures.Upstream("ai_upstream_error", HttpStatus.BAD_GATEWAY,
                    "AI 服务暂时不可用（HTTP " + status + "），请稍后重试");
        }
        return new AssistantFailures.Upstream("ai_upstream_error", HttpStatus.BAD_GATEWAY,
                "AI 服务拒绝了请求（HTTP " + status + "）" + suffix(detail));
    }

    private String extractErrorMessage(String responseBody, String apiKey) {
        if (responseBody == null || responseBody.isBlank()) {
            return "";
        }
        String message = "";
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            if (root != null) {
                message = root.path("error").path("message").asString("");
                if (message.isBlank()) {
                    message = root.path("message").asString("");
                }
            }
        } catch (JacksonException ignored) {
            message = responseBody;
        }
        String cleaned = message.replaceAll("\\s+", " ").strip();
        if (apiKey != null && !apiKey.isBlank()) {
            cleaned = cleaned.replace(apiKey, "***");
        }
        if (cleaned.length() > MAX_ERROR_DETAIL_CHARS) {
            cleaned = cleaned.substring(0, MAX_ERROR_DETAIL_CHARS) + "…";
        }
        return cleaned;
    }

    private static String suffix(String detail) {
        return detail == null || detail.isBlank() ? "" : "（" + detail + "）";
    }
}