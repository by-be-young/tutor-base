package com.tutorbase.assistant;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.tutorbase.assistant.AiChatClient.ChatRequest;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 用 JDK 自带 HttpServer 验证 OpenAI 兼容协议请求与错误映射（不访问外网）。 */
class OpenAiCompatibleChatClientTest {

    private static final String API_KEY = "sk-test-1234567890abcdef";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void sendsOpenAiCompatibleRequestAndParsesUsage() throws IOException {
        AtomicReference<CapturedRequest> captured = new AtomicReference<>();
        HttpServer server = start(200, """
                {"id":"chatcmpl-1","model":"deepseek-flash","choices":[{"index":0,"message":{"role":"assistant","content":"连接成功"}}],
                 "usage":{"prompt_tokens":12,"completion_tokens":4,"total_tokens":16}}
                """, captured);
        try {
            ChatRequest request = new ChatRequest(url(server, "/v1"), API_KEY, "deepseek-flash",
                    "系统提示", "用户提示", 512, 0.2, true);
            AiChatClient.ChatResult result = client().complete(request);

            assertEquals("连接成功", result.content());
            assertEquals(12, result.promptTokens());
            assertEquals(4, result.completionTokens());
            assertEquals("deepseek-flash", result.model());
            assertTrue(result.durationMs() >= 0);

            CapturedRequest actual = captured.get();
            assertEquals("POST", actual.method());
            assertEquals("/v1/chat/completions", actual.path());
            assertEquals("Bearer " + API_KEY, actual.authorization());
            assertTrue(actual.contentType().startsWith("application/json"));
            JsonNode body = objectMapper.readTree(actual.body());
            assertEquals("deepseek-flash", body.path("model").asString());
            assertEquals("system", body.path("messages").get(0).path("role").asString());
            assertEquals("用户提示", body.path("messages").get(1).path("content").asString());
            assertEquals(512, body.path("max_tokens").asInt());
            assertFalse(body.path("stream").asBoolean());
            assertEquals("json_object", body.path("response_format").path("type").asString());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void appendsChatCompletionsPathAndSkipsJsonModeForReasoner() throws IOException {
        AtomicReference<CapturedRequest> captured = new AtomicReference<>();
        HttpServer server = start(200, """
                {"model":"o3-mini","choices":[{"message":{"content":"OK"}}],"usage":{}}
                """, captured);
        try {
            ChatRequest request = new ChatRequest("http://127.0.0.1:" + server.getAddress().getPort() + "/",
                    API_KEY, "o3-mini", "s", "u", 128, 0.0, true);
            AiChatClient.ChatResult result = client().complete(request);
            assertEquals("OK", result.content());
            assertEquals(0, result.promptTokens());
            assertTrue(captured.get().path().equals("/chat/completions"));
            JsonNode body = objectMapper.readTree(captured.get().body());
            assertNull(body.get("response_format"));
            assertNull(body.get("thinking"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void officialDeepSeekRequestDisablesThinkingButThirdPartyGatewaysDoNotReceiveIt() {
        ChatRequest deepseekRequest = new ChatRequest("https://api.deepseek.com", API_KEY, "deepseek-flash",
                "系统提示", "用户提示", 700, 0.1, true);
        var deepseekBody = OpenAiCompatibleChatClient.buildRequestBody(deepseekRequest);
        assertEquals("disabled", ((java.util.Map<?, ?>) deepseekBody.get("thinking")).get("type"));
        assertEquals("json_object", ((java.util.Map<?, ?>) deepseekBody.get("response_format")).get("type"));
        assertEquals(700, deepseekBody.get("max_tokens"));
        assertEquals(0.1, deepseekBody.get("temperature"));

        ChatRequest gatewayRequest = new ChatRequest("https://gateway.example.com/v1", API_KEY, "deepseek-flash",
                "s", "u", 700, 0.1, true);
        var gatewayBody = OpenAiCompatibleChatClient.buildRequestBody(gatewayRequest);
        assertFalse(gatewayBody.containsKey("thinking"));

        assertTrue(OpenAiCompatibleChatClient.isOfficialDeepSeekHost("https://api.deepseek.com/"));
        assertTrue(OpenAiCompatibleChatClient.isOfficialDeepSeekHost("https://api.deepseek.com/v1"));
        assertFalse(OpenAiCompatibleChatClient.isOfficialDeepSeekHost("https://api.deepseek.com.evil.example"));
        assertFalse(OpenAiCompatibleChatClient.isOfficialDeepSeekHost("https://api.openai.com/v1"));
        assertFalse(OpenAiCompatibleChatClient.isOfficialDeepSeekHost(null));
    }

    @Test
    void mapsUnauthorizedWithoutLeakingApiKey() throws IOException {
        HttpServer server = start(401, """
                {"error":{"message":"Authentication Fails, Your api key: %s is invalid","type":"authentication_error"}}
                """.formatted(API_KEY), new AtomicReference<>());
        try {
            ChatRequest request = new ChatRequest(baseUrl(server), API_KEY, "deepseek-flash", "s", "u", 16, 0.0, false);
            AssistantFailures.Upstream exception = assertThrows(AssistantFailures.Upstream.class,
                    () -> client().complete(request));
            assertEquals("ai_upstream_auth_failed", exception.code());
            assertEquals(502, exception.status().value());
            assertFalse(exception.getMessage().contains(API_KEY));
            assertTrue(exception.getMessage().contains("API Key 无效"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsRateLimitAndServerErrors() throws IOException {
        HttpServer limited = start(429, "{\"error\":{\"message\":\"Rate limit reached\"}}", new AtomicReference<>());
        HttpServer broken = start(503, "upstream overloaded", new AtomicReference<>());
        HttpServer missing = start(400, "{\"error\":{\"message\":\"Model Not Exist\"}}", new AtomicReference<>());
        try {
            AssistantFailures.Upstream rateLimited = assertThrows(AssistantFailures.Upstream.class,
                    () -> client().complete(new ChatRequest(baseUrl(limited), API_KEY, "deepseek-flash", "s", "u", 16, 0.0, false)));
            assertEquals("ai_upstream_rate_limited", rateLimited.code());

            AssistantFailures.Upstream unavailable = assertThrows(AssistantFailures.Upstream.class,
                    () -> client().complete(new ChatRequest(baseUrl(broken), API_KEY, "deepseek-flash", "s", "u", 16, 0.0, false)));
            assertEquals("ai_upstream_error", unavailable.code());
            assertTrue(unavailable.getMessage().contains("503"));

            AssistantFailures.Upstream rejected = assertThrows(AssistantFailures.Upstream.class,
                    () -> client().complete(new ChatRequest(baseUrl(missing), API_KEY, "deepseek-flash", "s", "u", 16, 0.0, false)));
            assertEquals("ai_upstream_error", rejected.code());
            assertTrue(rejected.getMessage().contains("Model Not Exist"));
        } finally {
            limited.stop(0);
            broken.stop(0);
            missing.stop(0);
        }
    }

    @Test
    void rejectsEmptyOrMalformedSuccessBodies() throws IOException {
        HttpServer emptyChoices = start(200, "{\"choices\":[]}", new AtomicReference<>());
        HttpServer malformed = start(200, "<html>not json</html>", new AtomicReference<>());
        HttpServer blankContent = start(200, "{\"choices\":[{\"message\":{\"content\":\"   \"}}]}", new AtomicReference<>());
        HttpServer truncated = start(200,
                "{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"\"}}]}", new AtomicReference<>());
        try {
            assertEquals("ai_upstream_error", assertThrows(AssistantFailures.Upstream.class,
                    () -> client().complete(new ChatRequest(baseUrl(emptyChoices), API_KEY, "m", "s", "u", 16, 0.0, false))).code());
            assertEquals("ai_upstream_error", assertThrows(AssistantFailures.Upstream.class,
                    () -> client().complete(new ChatRequest(baseUrl(malformed), API_KEY, "m", "s", "u", 16, 0.0, false))).code());
            assertEquals("ai_upstream_error", assertThrows(AssistantFailures.Upstream.class,
                    () -> client().complete(new ChatRequest(baseUrl(blankContent), API_KEY, "m", "s", "u", 16, 0.0, false))).code());
            AssistantFailures.Upstream cut = assertThrows(AssistantFailures.Upstream.class,
                    () -> client().complete(new ChatRequest(baseUrl(truncated), API_KEY, "m", "s", "u", 16, 0.0, false)));
            assertTrue(cut.getMessage().contains("长度上限"));
        } finally {
            emptyChoices.stop(0);
            malformed.stop(0);
            blankContent.stop(0);
            truncated.stop(0);
        }
    }

    @Test
    void mapsUnreachableEndpoint() {
        // 127.0.0.1:9 通常未监听，连接会被立即拒绝
        ChatRequest request = new ChatRequest("http://127.0.0.1:9/v1", API_KEY, "m", "s", "u", 16, 0.0, false);
        AssistantFailures.Upstream exception = assertThrows(AssistantFailures.Upstream.class,
                () -> client().complete(request));
        assertEquals("ai_upstream_unreachable", exception.code());
    }

    @Test
    void buildsChatCompletionsUrl() {
        assertEquals("https://api.deepseek.com/chat/completions",
                OpenAiCompatibleChatClient.chatCompletionsUrl("https://api.deepseek.com/"));
        assertEquals("https://api.openai.com/v1/chat/completions",
                OpenAiCompatibleChatClient.chatCompletionsUrl("https://api.openai.com/v1"));
        assertEquals("https://example.com/v1/chat/completions",
                OpenAiCompatibleChatClient.chatCompletionsUrl("https://example.com/v1/chat/completions"));
    }

    private OpenAiCompatibleChatClient client() {
        return new OpenAiCompatibleChatClient(
                new AssistantProperties("secret", Duration.ofSeconds(5), 4096, 20000, 10), objectMapper);
    }

    private static String baseUrl(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static String url(HttpServer server, String path) {
        return baseUrl(server) + path;
    }

    private HttpServer start(int status, String responseBody, AtomicReference<CapturedRequest> captured)
            throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            captured.set(new CapturedRequest(
                    exchange.getRequestMethod(),
                    exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders().getFirst("Authorization"),
                    exchange.getRequestHeaders().getFirst("Content-Type"),
                    body));
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return server;
    }

    private record CapturedRequest(String method, String path, String authorization, String contentType, String body) {
    }
}