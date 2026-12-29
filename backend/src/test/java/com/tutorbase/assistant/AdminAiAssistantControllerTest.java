package com.tutorbase.assistant;

import java.time.Instant;
import java.util.List;

import com.tutorbase.assistant.AiAssistantService.ConfigView;
import com.tutorbase.assistant.AiAssistantService.Limits;
import com.tutorbase.assistant.AiAssistantService.LearnerReportResult;
import com.tutorbase.assistant.AiAssistantService.QuickSetupResult;
import com.tutorbase.assistant.AiAssistantService.ReviewQueueView;
import com.tutorbase.assistant.AiAssistantService.SaveConfigCommand;
import com.tutorbase.assistant.AiAssistantService.TestResult;
import com.tutorbase.identity.AccountPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 独立 MockMvc 契约测试：不起数据库，只验证控制器参数绑定与 Problem Details 映射。 */
class AdminAiAssistantControllerTest {

    private static final long ACCOUNT_ID = 42L;

    private AiAssistantService assistant;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        assistant = mock(AiAssistantService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminAiAssistantController(assistant))
                .setControllerAdvice(new AssistantHttpExceptionHandler())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
        AccountPrincipal principal = new AccountPrincipal(ACCOUNT_ID, null, "teacher", "ADMINISTRATOR", false);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void configResponseNeverContainsApiKeyAndIsNoStore() throws Exception {
        when(assistant.config(ACCOUNT_ID)).thenReturn(configView(true));

        mockMvc.perform(get("/api/v1/admin/ai-assistant/config"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.provider").value("deepseek"))
                .andExpect(jsonPath("$.providerLabel").value("DeepSeek"))
                .andExpect(jsonPath("$.baseUrl").value("https://api.deepseek.com"))
                .andExpect(jsonPath("$.hasKey").value(true))
                .andExpect(jsonPath("$.apiKeyHint").value("sk-…cdef"))
                .andExpect(jsonPath("$.ready").value(true))
                .andExpect(jsonPath("$.presets[0].key").value("deepseek"))
                .andExpect(jsonPath("$.limits.maxBatchSize").value(10))
                .andExpect(jsonPath("$.apiKey").doesNotExist());
    }

    @Test
    void putConfigBindsBodyAndDelegates() throws Exception {
        when(assistant.saveConfig(eq(ACCOUNT_ID), any())).thenReturn(configView(true));

        mockMvc.perform(put("/api/v1/admin/ai-assistant/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"provider":"deepseek","baseUrl":"https://api.deepseek.com","model":"deepseek-flash","apiKey":"sk-new-key-123456","enabled":true}
                                """))
                .andExpect(status().isOk());

        ArgumentCaptor<SaveConfigCommand> captor = ArgumentCaptor.forClass(SaveConfigCommand.class);
        verify(assistant).saveConfig(eq(ACCOUNT_ID), captor.capture());
        assertEquals("deepseek", captor.getValue().provider());
        assertEquals("sk-new-key-123456", captor.getValue().apiKey());
        assertEquals(Boolean.TRUE, captor.getValue().enabled());
        assertNull(captor.getValue().removeApiKey());
    }

    @Test
    void validationFailureBecomesProblemWithErrors() throws Exception {
        when(assistant.saveConfig(eq(ACCOUNT_ID), any()))
                .thenThrow(new AssistantFailures.InvalidInput(List.of("Base URL 必须使用 https（仅本机回环地址允许 http）", "请填写模型名称")));

        mockMvc.perform(put("/api/v1/admin/ai-assistant/config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"custom\",\"baseUrl\":\"http://api.example.com\",\"model\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("assistant_validation_failed"))
                .andExpect(jsonPath("$.errors.length()").value(2))
                .andExpect(jsonPath("$.errors[1]").value("请填写模型名称"));
    }

    @Test
    void notConfiguredBecomesConflict() throws Exception {
        when(assistant.testConnection(ACCOUNT_ID)).thenThrow(new AssistantFailures.NotConfigured());

        mockMvc.perform(post("/api/v1/admin/ai-assistant/config/test"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ai_assistant_not_configured"));
    }

    @Test
    void upstreamFailureBecomesBadGatewayWithCode() throws Exception {
        when(assistant.autoGrade(eq(ACCOUNT_ID), any())).thenThrow(new AssistantFailures.Upstream(
                "ai_upstream_auth_failed", HttpStatus.BAD_GATEWAY, "API Key 无效或没有调用权限，请检查密钥是否正确"));

        mockMvc.perform(post("/api/v1/admin/ai-assistant/tasks/auto-grade")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"limit\":3,\"apply\":false}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("ai_upstream_auth_failed"))
                .andExpect(jsonPath("$.status").value(502));
    }

    @Test
    void validCallsAreMappedToService() throws Exception {
        when(assistant.testConnection(ACCOUNT_ID)).thenReturn(
                new TestResult(true, 321, "deepseek-flash", "连接成功：deepseek-flash", Instant.parse("2026-12-28T02:00:00Z")));
        when(assistant.quickSetup(eq(ACCOUNT_ID), any())).thenReturn(
                new QuickSetupResult(configView(true),
                        new TestResult(true, 200, "deepseek-flash", "连接成功：deepseek-flash", Instant.parse("2026-12-28T02:00:00Z"))));
        when(assistant.reviewQueue(ACCOUNT_ID, 9L, 5)).thenReturn(new ReviewQueueView(0, List.of()));
        when(assistant.learnerReport(ACCOUNT_ID, 9L)).thenReturn(
                new LearnerReportResult(7L, 9L, "小明", "## 整体表现", "deepseek-flash", 10, 20, 300));

        mockMvc.perform(post("/api/v1/admin/ai-assistant/config/test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.latencyMs").value(321));

        mockMvc.perform(post("/api/v1/admin/ai-assistant/config/presets/deepseek/quick-setup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"model\":\"deepseek-flash\",\"apiKey\":\"sk-1234567890abcdef\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.config.provider").value("deepseek"))
                .andExpect(jsonPath("$.test.ok").value(true));

        mockMvc.perform(get("/api/v1/admin/ai-assistant/review-queue")
                        .param("learnerId", "9").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(post("/api/v1/admin/ai-assistant/tasks/learner-report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":9}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.report").value("## 整体表现"));

        verify(assistant).testConnection(ACCOUNT_ID);
        verify(assistant).reviewQueue(ACCOUNT_ID, 9L, 5);
        verify(assistant).learnerReport(ACCOUNT_ID, 9L);
    }

    @Test
    void quickSetupRejectsMismatchedProviderAndMissingLearner() throws Exception {
        mockMvc.perform(post("/api/v1/admin/ai-assistant/config/presets/deepseek/quick-setup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"openai\",\"apiKey\":\"sk-1234567890abcdef\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("assistant_validation_failed"));

        mockMvc.perform(post("/api/v1/admin/ai-assistant/tasks/learner-report")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("assistant_validation_failed"));
    }

    @Test
    void clearApiKeyAndJobsDelegate() throws Exception {
        when(assistant.clearApiKey(ACCOUNT_ID)).thenReturn(configView(false));

        mockMvc.perform(delete("/api/v1/admin/ai-assistant/config/key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasKey").value(false))
                .andExpect(jsonPath("$.ready").value(false));

        mockMvc.perform(get("/api/v1/admin/ai-assistant/jobs"))
                .andExpect(status().isOk());
        verify(assistant).jobs(ACCOUNT_ID, null);
        verify(assistant).clearApiKey(ACCOUNT_ID);
    }

    private static ConfigView configView(boolean hasKey) {
        return new ConfigView("deepseek", "DeepSeek", "https://api.deepseek.com", "deepseek-flash",
                hasKey, hasKey ? "sk-…cdef" : null, true, hasKey, null, null, null,
                Instant.parse("2026-12-28T02:00:00Z"),
                List.of(new AiAssistantService.PresetView("deepseek", "DeepSeek", "https://api.deepseek.com",
                        "deepseek-flash", List.of(), "说明", "https://platform.deepseek.com/api_keys", false)),
                new Limits(20000, 10, 4096, 90, 50));
    }
}