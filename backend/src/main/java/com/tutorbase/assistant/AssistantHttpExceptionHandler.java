package com.tutorbase.assistant;

import com.tutorbase.shared.http.ApiProblem;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** AI 助教的 Problem Details 映射；只作用于 {@link AdminAiAssistantController}。 */
@RestControllerAdvice(assignableTypes = AdminAiAssistantController.class)
final class AssistantHttpExceptionHandler {

    @ExceptionHandler(AssistantFailures.InvalidInput.class)
    ProblemDetail invalidInput(AssistantFailures.InvalidInput exception, HttpServletRequest request) {
        ProblemDetail problem = ApiProblem.create(
                HttpStatus.BAD_REQUEST,
                "assistant_validation_failed",
                "AI 助教请求校验失败",
                exception.getMessage(),
                request);
        problem.setProperty("errors", exception.errors());
        return problem;
    }

    @ExceptionHandler(AssistantFailures.NotConfigured.class)
    ProblemDetail notConfigured(AssistantFailures.NotConfigured exception, HttpServletRequest request) {
        return ApiProblem.create(
                HttpStatus.CONFLICT,
                "ai_assistant_not_configured",
                "AI 助教尚未配置",
                exception.getMessage(),
                request);
    }

    @ExceptionHandler(AssistantFailures.NotFound.class)
    ProblemDetail notFound(AssistantFailures.NotFound exception, HttpServletRequest request) {
        return ApiProblem.create(
                HttpStatus.NOT_FOUND,
                "ai_assistant_not_found",
                "AI 助教目标资源不存在",
                exception.getMessage(),
                request);
    }

    @ExceptionHandler(AssistantFailures.NoQuestions.class)
    ProblemDetail noQuestions(AssistantFailures.NoQuestions exception, HttpServletRequest request) {
        return ApiProblem.create(
                HttpStatus.BAD_REQUEST,
                "assistant_no_questions",
                "没有可处理的题目",
                exception.getMessage(),
                request);
    }

    @ExceptionHandler(AssistantFailures.InvalidModelOutput.class)
    ProblemDetail invalidModelOutput(AssistantFailures.InvalidModelOutput exception, HttpServletRequest request) {
        return ApiProblem.create(
                HttpStatus.BAD_GATEWAY,
                "ai_output_invalid",
                "AI 返回内容无法使用",
                exception.getMessage(),
                request);
    }

    @ExceptionHandler(AssistantFailures.Upstream.class)
    ProblemDetail upstream(AssistantFailures.Upstream exception, HttpServletRequest request) {
        return ApiProblem.create(
                exception.status(),
                exception.code(),
                "AI 服务调用失败",
                exception.getMessage(),
                request);
    }
}