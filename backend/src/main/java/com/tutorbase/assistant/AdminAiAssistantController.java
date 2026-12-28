package com.tutorbase.assistant;

import com.tutorbase.assistant.AiAssistantService.AnswerKeysCommand;
import com.tutorbase.assistant.AiAssistantService.AnswerKeysResult;
import com.tutorbase.assistant.AiAssistantService.AutoGradeCommand;
import com.tutorbase.assistant.AiAssistantService.ConfigView;
import com.tutorbase.assistant.AiAssistantService.CoursewareCommand;
import com.tutorbase.assistant.AiAssistantService.CoursewareResult;
import com.tutorbase.assistant.AiAssistantService.GradeBatchResult;
import com.tutorbase.assistant.AiAssistantService.JobsView;
import com.tutorbase.assistant.AiAssistantService.LearnerReportResult;
import com.tutorbase.assistant.AiAssistantService.QuickSetupCommand;
import com.tutorbase.assistant.AiAssistantService.QuickSetupResult;
import com.tutorbase.assistant.AiAssistantService.ReviewQueueView;
import com.tutorbase.assistant.AiAssistantService.SaveConfigCommand;
import com.tutorbase.assistant.AiAssistantService.TestResult;
import com.tutorbase.identity.AccountPrincipal;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端 AI 助教接口（仅登录的管理员 / 老师本人可用）。
 *
 * <p>所有接口都以当前会话账户为隔离键；API Key 只写不读，返回体只含脱敏 hint。
 */
@RestController
@RequestMapping("/api/v1/admin/ai-assistant")
final class AdminAiAssistantController {

    private final AiAssistantService assistant;

    AdminAiAssistantController(AiAssistantService assistant) {
        this.assistant = assistant;
    }

    @GetMapping("/config")
    ResponseEntity<ConfigView> config(@AuthenticationPrincipal AccountPrincipal principal) {
        return noStore(assistant.config(principal.accountId()));
    }

    @PutMapping("/config")
    ResponseEntity<ConfigView> saveConfig(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestBody SaveConfigCommand request) {
        return noStore(assistant.saveConfig(principal.accountId(), request));
    }

    @DeleteMapping("/config/key")
    ResponseEntity<ConfigView> clearApiKey(@AuthenticationPrincipal AccountPrincipal principal) {
        return noStore(assistant.clearApiKey(principal.accountId()));
    }

    @PostMapping("/config/test")
    ResponseEntity<TestResult> testConnection(@AuthenticationPrincipal AccountPrincipal principal) {
        return noStore(assistant.testConnection(principal.accountId()));
    }

    @PostMapping("/config/presets/{presetKey}/quick-setup")
    ResponseEntity<QuickSetupResult> quickSetup(
            @AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable String presetKey,
            @RequestBody(required = false) QuickSetupRequest request) {
        QuickSetupRequest body = request == null ? new QuickSetupRequest(null, null, null) : request;
        String provider = body.provider() == null || body.provider().isBlank() ? presetKey : body.provider();
        if (!provider.equalsIgnoreCase(presetKey)) {
            throw new AssistantFailures.InvalidInput("预设标识与请求体不一致");
        }
        return noStore(assistant.quickSetup(principal.accountId(),
                new QuickSetupCommand(provider, body.model(), body.apiKey())));
    }

    @PostMapping("/tasks/courseware")
    ResponseEntity<CoursewareResult> organizeCourseware(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestBody CoursewareCommand request) {
        return noStore(assistant.organizeCourseware(principal.accountId(), request));
    }

    @GetMapping("/review-queue")
    ResponseEntity<ReviewQueueView> reviewQueue(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam(required = false) Long learnerId,
            @RequestParam(required = false) Integer limit) {
        return noStore(assistant.reviewQueue(principal.accountId(), learnerId, limit));
    }

    @PostMapping("/tasks/auto-grade")
    ResponseEntity<GradeBatchResult> autoGrade(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestBody AutoGradeCommand request) {
        return noStore(assistant.autoGrade(principal.accountId(), request));
    }

    @PostMapping("/tasks/answer-keys")
    ResponseEntity<AnswerKeysResult> answerKeys(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestBody AnswerKeysCommand request) {
        return noStore(assistant.generateAnswerKeys(principal.accountId(), request));
    }

    @PostMapping("/tasks/learner-report")
    ResponseEntity<LearnerReportResult> learnerReport(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestBody LearnerReportRequest request) {
        if (request == null || request.learnerId() == null) {
            throw new AssistantFailures.InvalidInput("请选择要生成学情点评的学员");
        }
        return noStore(assistant.learnerReport(principal.accountId(), request.learnerId()));
    }

    @GetMapping("/jobs")
    ResponseEntity<JobsView> jobs(
            @AuthenticationPrincipal AccountPrincipal principal,
            @RequestParam(required = false) Integer limit) {
        return noStore(assistant.jobs(principal.accountId(), limit));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(body);
    }

    record QuickSetupRequest(String provider, String model, String apiKey) {
    }

    record LearnerReportRequest(Long learnerId) {
    }
}