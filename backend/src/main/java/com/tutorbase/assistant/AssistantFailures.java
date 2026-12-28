package com.tutorbase.assistant;

import java.util.List;

import org.springframework.http.HttpStatus;

/** AI 助教的失败类型；由 {@link AssistantHttpExceptionHandler} 映射为稳定 Problem Details code。 */
public final class AssistantFailures {

    private AssistantFailures() {
    }

    /** 400 assistant_validation_failed：输入不合法。 */
    public static final class InvalidInput extends RuntimeException {
        private final List<String> errors;

        public InvalidInput(String message) {
            this(List.of(message));
        }

        public InvalidInput(List<String> errors) {
            super(errors.isEmpty() ? "请求参数不合法" : errors.get(0));
            this.errors = List.copyOf(errors);
        }

        public List<String> errors() {
            return errors;
        }
    }

    /** 409 ai_assistant_not_configured：老师尚未配置可用的 API Key。 */
    public static final class NotConfigured extends RuntimeException {
        public NotConfigured() {
            super("尚未配置 AI 助教：请先填写 API Key 或使用 DeepSeek 一键配置");
        }
    }

    /** 404 ai_assistant_not_found：目标课件、学员等资源不存在或在授权范围外。 */
    public static final class NotFound extends RuntimeException {
        public NotFound(String message) {
            super(message);
        }
    }

    /** 400 assistant_no_questions：课件正文里没有可识别题目。 */
    public static final class NoQuestions extends RuntimeException {
        public NoQuestions() {
            super("课件正文里没有识别到题目（需要【题干N】与【@N】占位符）");
        }
    }

    /** 大模型调用失败：保留稳定 code 与给老师看的简短说明，不暴露上游原始响应。 */
    public static final class Upstream extends RuntimeException {
        private final String code;
        private final HttpStatus status;

        public Upstream(String code, HttpStatus status, String message) {
            super(message);
            this.code = code;
            this.status = status;
        }

        public String code() {
            return code;
        }

        public HttpStatus status() {
            return status;
        }
    }

    /** 大模型返回了无法解析的内容（不是合法 JSON / 缺少必需字段）。 */
    public static final class InvalidModelOutput extends RuntimeException {
        public InvalidModelOutput(String message) {
            super(message);
        }
    }
}