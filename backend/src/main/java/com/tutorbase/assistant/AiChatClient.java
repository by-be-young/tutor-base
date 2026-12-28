package com.tutorbase.assistant;

/** 大模型对话补全端口；生产实现为 OpenAI 兼容的 {@link OpenAiCompatibleChatClient}，测试可替换。 */
interface AiChatClient {

    ChatResult complete(ChatRequest request);

    /**
     * 一次 chat completion 请求。
     *
     * @param baseUrl  服务地址（已通过 {@link AiProviderPresets#normalizeBaseUrl} 校验）
     * @param apiKey   明文 API Key，只用于本次请求的 Authorization 头
     * @param model    模型名
     * @param systemPrompt 系统提示词
     * @param userPrompt   用户提示词
     * @param maxTokens 最大输出 token
     * @param temperature 采样温度
     * @param jsonMode 是否要求返回 JSON 对象（推理模型不支持 response_format，会自动跳过）
     */
    record ChatRequest(
            String baseUrl,
            String apiKey,
            String model,
            String systemPrompt,
            String userPrompt,
            int maxTokens,
            double temperature,
            boolean jsonMode) {
    }

    record ChatResult(
            String content,
            int promptTokens,
            int completionTokens,
            String model,
            long durationMs) {
    }
}