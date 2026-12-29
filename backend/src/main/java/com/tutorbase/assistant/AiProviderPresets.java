package com.tutorbase.assistant;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 内置模型服务商预设：一键配置 DeepSeek 等 OpenAI 兼容服务。
 *
 * <p>服务端保存的 baseUrl 会被后端主动请求，属于服务端出站访问：这里只允许 http(s)、
 * 禁止内嵌账号、拒绝指向内网/链路本地/云元数据地址的 IP 字面量（回环地址仅用于本机部署模型）。
 */
final class AiProviderPresets {

    static final String CUSTOM = "custom";

    record ModelOption(String id, String label, String note) {
    }

    record Preset(
            String key,
            String label,
            String baseUrl,
            String defaultModel,
            List<ModelOption> models,
            String description,
            String apiKeyUrl,
            boolean custom) {

        Preset {
            models = List.copyOf(models);
        }
    }

    private static final List<Preset> PRESETS = List.of(
            new Preset(
                    "deepseek",
                    "DeepSeek",
                    "https://api.deepseek.com",
                    "deepseek-flash",
                    List.of(
                            new ModelOption("deepseek-flash", "DeepSeek-V4.1-Flash-1214",
                                    "快速、便宜，适合课件整理、自动批改、参考答案与学情点评；1M 上下文"),
                            new ModelOption("deepseek-v4-pro", "DeepSeek-V4-Pro-0813",
                                    "旗舰模型，复杂长材料整理与难题推理更稳，单价更高")),
                    "深度求索官方 API，OpenAI 兼容格式；当前模型为 DeepSeek-V4.1-Flash-1214（deepseek-flash）与 DeepSeek-V4-Pro-0813（deepseek-v4-pro），注册后在开放平台创建 API Key 即可一键接入",
                    "https://platform.deepseek.com/api_keys",
                    false),
            new Preset(
                    "openai",
                    "OpenAI",
                    "https://api.openai.com/v1",
                    "gpt-4o-mini",
                    List.of(
                            new ModelOption("gpt-4o-mini", "GPT-4o mini", "均衡速度与质量"),
                            new ModelOption("gpt-4o", "GPT-4o", "质量更高，费用更高")),
                    "OpenAI 官方 API",
                    "https://platform.openai.com/api-keys",
                    false),
            new Preset(
                    "moonshot",
                    "Moonshot（Kimi）",
                    "https://api.moonshot.cn/v1",
                    "moonshot-v1-8k",
                    List.of(
                            new ModelOption("moonshot-v1-8k", "Moonshot v1 8K", "适合短讲义与逐题批改"),
                            new ModelOption("moonshot-v1-32k", "Moonshot v1 32K", "适合长讲义整理")),
                    "月之暗面 Kimi 开放平台，OpenAI 兼容格式",
                    "https://platform.moonshot.cn/console/api-keys",
                    false),
            new Preset(
                    "dashscope",
                    "通义千问（阿里云百炼）",
                    "https://dashscope.aliyuncs.com/compatible-mode/v1",
                    "qwen-plus",
                    List.of(
                            new ModelOption("qwen-plus", "Qwen Plus", "均衡速度与质量"),
                            new ModelOption("qwen-turbo", "Qwen Turbo", "速度最快，价格最低"),
                            new ModelOption("qwen-max", "Qwen Max", "质量最高")),
                    "阿里云百炼 OpenAI 兼容模式",
                    "https://bailian.console.aliyun.com/",
                    false),
            new Preset(
                    "zhipu",
                    "智谱 GLM",
                    "https://open.bigmodel.cn/api/paas/v4",
                    "glm-4-flash",
                    List.of(
                            new ModelOption("glm-4-flash", "GLM-4 Flash", "免费/低价，速度快"),
                            new ModelOption("glm-4-air", "GLM-4 Air", "均衡"),
                            new ModelOption("glm-4-plus", "GLM-4 Plus", "质量最高")),
                    "智谱开放平台，OpenAI 兼容格式",
                    "https://open.bigmodel.cn/usercenter/apikeys",
                    false),
            new Preset(
                    CUSTOM,
                    "自定义（OpenAI 兼容）",
                    "",
                    "",
                    List.of(),
                    "任何兼容 OpenAI /chat/completions 协议的服务（如本地 Ollama、vLLM、OneAPI 网关）",
                    "",
                    true));

    private static final List<String> BLOCKED_HOSTS = List.of(
            "metadata.google.internal",
            "metadata.goog",
            "instance-data",
            "instance-data.ec2.internal");

    private AiProviderPresets() {
    }

    static List<Preset> all() {
        return PRESETS;
    }

    static Optional<Preset> find(String key) {
        if (key == null) {
            return Optional.empty();
        }
        String normalized = key.strip().toLowerCase(Locale.ROOT);
        return PRESETS.stream().filter(preset -> preset.key().equals(normalized)).findFirst();
    }

    /** 校验收到的 provider 必须是内置预设之一，返回规范的小写 key。 */
    static String normalizeProvider(String provider) {
        return find(provider)
                .map(Preset::key)
                .orElseThrow(() -> new IllegalArgumentException("不支持的服务商：" + provider));
    }

    /**
     * 校验并规范化 Base URL（去掉末尾斜杠）。不合法时抛出带中文说明的 {@link IllegalArgumentException}。
     */
    static String normalizeBaseUrl(String raw, boolean allowLoopbackHttp) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Base URL 不能为空");
        }
        String value = raw.strip();
        if (value.length() > 500) {
            throw new IllegalArgumentException("Base URL 过长（最多 500 字符）");
        }
        if (value.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("Base URL 不能包含空白字符");
        }
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Base URL 格式不正确");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("Base URL 缺少主机名");
        }
        if (uri.getUserInfo() != null) {
            throw new IllegalArgumentException("Base URL 不能内嵌账号密码");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Base URL 不能带查询参数或锚点");
        }
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        if (path.contains("..")) {
            throw new IllegalArgumentException("Base URL 路径不允许包含 ..");
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);
        boolean loopback = isLoopbackHost(lowerHost);
        if ("http".equals(scheme)) {
            if (!(allowLoopbackHttp && loopback)) {
                throw new IllegalArgumentException("Base URL 必须使用 https（仅本机回环地址允许 http）");
            }
        } else if (!"https".equals(scheme)) {
            throw new IllegalArgumentException("Base URL 只支持 http/https 协议");
        }
        if (BLOCKED_HOSTS.contains(lowerHost)) {
            throw new IllegalArgumentException("Base URL 指向不允许访问的内部地址");
        }
        if (!loopback && isPrivateOrReservedHost(lowerHost)) {
            throw new IllegalArgumentException("Base URL 不能指向内网或保留地址，请使用公网服务地址");
        }
        String normalized = value;
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private static boolean isLoopbackHost(String host) {
        return "localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host) || "[::1]".equals(host)
                || host.startsWith("127.");
    }

    private static boolean isPrivateOrReservedHost(String host) {
        String unwrapped = host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
        if (unwrapped.contains(":")) {
            // IPv6 字面量只接受公网可路由前缀（2xxx/3xxx），其余（ULA fc00::/7、链路本地 fe80::/10 等）一律拒绝
            return !(unwrapped.startsWith("2") || unwrapped.startsWith("3"));
        }
        String[] parts = unwrapped.split("\\.");
        if (parts.length != 4) {
            return false;
        }
        int[] octets = new int[4];
        for (int i = 0; i < 4; i++) {
            if (parts[i].isEmpty() || parts[i].length() > 3 || !parts[i].chars().allMatch(Character::isDigit)) {
                return false;
            }
            octets[i] = Integer.parseInt(parts[i]);
            if (octets[i] > 255) {
                return false;
            }
        }
        int first = octets[0];
        int second = octets[1];
        if (first == 0 || first == 10 || first == 127 || first >= 224) {
            return true;
        }
        if (first == 100 && second >= 64 && second <= 127) {
            return true;
        }
        if (first == 169 && second == 254) {
            return true;
        }
        if (first == 172 && second >= 16 && second <= 31) {
            return true;
        }
        return first == 192 && second == 168;
    }
}