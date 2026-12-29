package com.tutorbase.assistant;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiProviderPresetsTest {

    @Test
    void deepseekPresetIsAvailableForOneClickSetup() {
        AiProviderPresets.Preset deepseek = AiProviderPresets.find(" DeepSeek ").orElseThrow();
        assertEquals("deepseek", deepseek.key());
        assertEquals("https://api.deepseek.com", deepseek.baseUrl());
        assertEquals("deepseek-flash", deepseek.defaultModel());
        assertTrue(deepseek.models().stream().anyMatch(model -> model.id().equals("deepseek-flash")));
        assertTrue(deepseek.models().stream().anyMatch(model -> model.id().equals("deepseek-v4-pro")));
        // deepseek-chat / deepseek-reasoner 已于 2026-07-24 停止服务，不能再出现在预设里
        assertTrue(deepseek.models().stream().noneMatch(model -> model.id().equals("deepseek-chat")
                || model.id().equals("deepseek-reasoner")));
        assertNotNull(deepseek.apiKeyUrl());
    }

    @Test
    void listsAllSupportedProvidersIncludingCustom() {
        assertTrue(AiProviderPresets.all().size() >= 5);
        assertTrue(AiProviderPresets.all().stream().anyMatch(AiProviderPresets.Preset::custom));
        assertEquals("deepseek", AiProviderPresets.normalizeProvider("DEEPSEEK"));
        assertThrows(IllegalArgumentException.class, () -> AiProviderPresets.normalizeProvider("unknown-vendor"));
    }

    @Test
    void normalizesBaseUrlTrailingSlashes() {
        assertEquals("https://api.deepseek.com",
                AiProviderPresets.normalizeBaseUrl("  https://api.deepseek.com///  ", false));
        assertEquals("https://api.openai.com/v1",
                AiProviderPresets.normalizeBaseUrl("https://api.openai.com/v1/", false));
        assertEquals("https://dashscope.aliyuncs.com/compatible-mode/v1",
                AiProviderPresets.normalizeBaseUrl("https://dashscope.aliyuncs.com/compatible-mode/v1", false));
    }

    @Test
    void rejectsInsecureOrUnsafeBaseUrls() {
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("http://api.deepseek.com", false));
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("ftp://api.deepseek.com", false));
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("https://user:pass@api.deepseek.com", false));
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("https://api.deepseek.com?x=1", false));
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("https://api.deepseek.com/v1#frag", false));
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("https://api.deepseek.com/../../secret", false));
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("https://169.254.169.254/latest", false));
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("https://10.0.0.8/v1", false));
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("https://192.168.1.10:8000/v1", false));
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("https://metadata.google.internal", false));
        assertThrows(IllegalArgumentException.class, () -> AiProviderPresets.normalizeBaseUrl("", false));
        assertThrows(IllegalArgumentException.class, () -> AiProviderPresets.normalizeBaseUrl(null, false));
    }

    @Test
    void allowsLoopbackHttpOnlyForLocalDevelopment() {
        assertEquals("http://127.0.0.1:11434/v1",
                AiProviderPresets.normalizeBaseUrl("http://127.0.0.1:11434/v1/", true));
        assertEquals("http://localhost:8000/v1",
                AiProviderPresets.normalizeBaseUrl("http://localhost:8000/v1", true));
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("http://127.0.0.1:11434/v1", false));
        assertThrows(IllegalArgumentException.class,
                () -> AiProviderPresets.normalizeBaseUrl("http://192.168.1.2:8000/v1", true));
    }
}