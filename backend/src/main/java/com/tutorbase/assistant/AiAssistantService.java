package com.tutorbase.assistant;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.tutorbase.administration.analytics.AssistantLearnerBriefService;
import com.tutorbase.administration.analytics.AssistantLearnerBriefService.LearnerBrief;
import com.tutorbase.administration.analytics.AssistantLearnerBriefService.LearnerNotAvailable;
import com.tutorbase.administration.analytics.AssistantLearnerBriefService.SubjectBrief;
import com.tutorbase.administration.analytics.AssistantLearnerBriefService.SubmissionBrief;
import com.tutorbase.assistant.AiChatClient.ChatRequest;
import com.tutorbase.assistant.AiChatClient.ChatResult;
import com.tutorbase.assistant.AssistantPromptCodec.AnswerDraft;
import com.tutorbase.assistant.AssistantPromptCodec.CoursewareOutput;
import com.tutorbase.assistant.AssistantPromptCodec.CoursewarePromptInput;
import com.tutorbase.assistant.AssistantPromptCodec.GradeOutput;
import com.tutorbase.assistant.AssistantPromptCodec.GradePromptInput;
import com.tutorbase.assistant.AssistantPromptCodec.QuestionStem;
import com.tutorbase.assistant.JdbcAiAssistantStore.ConfigRow;
import com.tutorbase.assistant.JdbcAiAssistantStore.JobRow;
import com.tutorbase.assistant.JdbcAiAssistantStore.UsageRow;
import com.tutorbase.courseware.CoursewareFailures;
import com.tutorbase.courseware.edit.CoursewareArticleEditingService;
import com.tutorbase.courseware.edit.CoursewareArticleEditingService.ArticleContent;
import com.tutorbase.courseware.edit.CoursewareArticleEditingService.Created;
import com.tutorbase.courseware.publish.CoursewareValidator;
import com.tutorbase.courseware.draft.CoursewareDraftService;
import com.tutorbase.courseware.snapshot.CoursewareStemExtractor;
import com.tutorbase.learning.AssistantReviewService;
import com.tutorbase.learning.AssistantReviewService.AnswerKeyInput;
import com.tutorbase.learning.AssistantReviewService.AnswerKeyView;
import com.tutorbase.learning.AssistantReviewService.PendingReview;
import org.springframework.stereotype.Service;

/**
 * AI 助教核心服务：老师自带 API Key 的配置管理，以及四类任务（课件整理、自动批改、
 * 生成参考答案、学情点评）与任务记录。
 *
 * <p>安全边界：
 * <ul>
 *   <li>API Key 只以 AES-GCM 密文落库，任何响应都只回脱敏 hint；</li>
 *   <li>所有任务都限定在当前登录老师自己的配置与“我的课件 / 我的学员”范围内；</li>
 *   <li>每次调用大模型（含连接测试）都会写一条 {@code ai_assistant_job} 记录。</li>
 * </ul>
 */
@Service
class AiAssistantService {

    private static final String TASK_CONNECTION_TEST = "connection_test";
    private static final String TASK_COURSEWARE = "courseware";
    private static final String TASK_AUTO_GRADE = "auto_grade";
    private static final String TASK_ANSWER_KEYS = "answer_keys";
    private static final String TASK_LEARNER_REPORT = "learner_report";

    private static final int MAX_MODEL_CHARS = 120;
    private static final int MAX_TITLE_CHARS = 80;
    private static final int MAX_PATH_CHARS = 200;
    private static final int MAX_GRADE_ITEMS_PER_PAGE = 50;
    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final JdbcAiAssistantStore store;
    private final ApiKeyCipher cipher;
    private final AiChatClient chatClient;
    private final AssistantPromptCodec codec;
    private final AssistantProperties properties;
    private final CoursewareArticleEditingService editing;
    private final CoursewareDraftService drafts;
    private final AssistantReviewService reviews;
    private final AssistantLearnerBriefService learnerBriefs;
    private final Clock clock;
    private final ZoneId zone;

    AiAssistantService(
            JdbcAiAssistantStore store,
            ApiKeyCipher cipher,
            AiChatClient chatClient,
            AssistantPromptCodec codec,
            AssistantProperties properties,
            CoursewareArticleEditingService editing,
            CoursewareDraftService drafts,
            AssistantReviewService reviews,
            AssistantLearnerBriefService learnerBriefs,
            Clock clock,
            ZoneId zone) {
        this.store = store;
        this.cipher = cipher;
        this.chatClient = chatClient;
        this.codec = codec;
        this.properties = properties;
        this.editing = editing;
        this.drafts = drafts;
        this.reviews = reviews;
        this.learnerBriefs = learnerBriefs;
        this.clock = clock;
        this.zone = zone;
    }

    // ================================================================== 配置

    ConfigView config(long accountId) {
        return view(store.findConfig(accountId).orElse(null));
    }

    ConfigView saveConfig(long accountId, SaveConfigCommand command) {
        if (command == null) {
            throw new AssistantFailures.InvalidInput("请求体不能为空");
        }
        ConfigRow existing = store.findConfig(accountId).orElse(null);
        List<String> errors = new ArrayList<>();
        String provider = null;
        String baseUrl = null;
        String model = null;
        try {
            provider = AiProviderPresets.normalizeProvider(command.provider() != null ? command.provider()
                    : existing == null ? null : existing.provider());
        } catch (IllegalArgumentException exception) {
            errors.add(exception.getMessage());
        }
        try {
            baseUrl = AiProviderPresets.normalizeBaseUrl(command.baseUrl(), true);
        } catch (IllegalArgumentException exception) {
            errors.add(exception.getMessage());
        }
        model = normalizeModel(command.model(), errors);
        String apiKey = command.apiKey() == null ? "" : command.apiKey().strip();
        boolean removeKey = Boolean.TRUE.equals(command.removeApiKey());
        if (removeKey && !apiKey.isEmpty()) {
            errors.add("不能同时填写新 API Key 与清空 API Key");
        }
        if (!apiKey.isEmpty()) {
            validateApiKey(apiKey, errors);
        }
        boolean enabled = command.enabled() != null ? command.enabled() : existing == null || existing.enabled();
        if (!errors.isEmpty()) {
            throw new AssistantFailures.InvalidInput(errors);
        }
        boolean replaceKey = !apiKey.isEmpty();
        store.upsertConfig(accountId, provider, baseUrl, model,
                replaceKey, replaceKey ? cipher.encrypt(apiKey) : null, replaceKey ? ApiKeyCipher.hint(apiKey) : null,
                removeKey, enabled, clock.instant());
        return view(store.findConfig(accountId).orElseThrow());
    }

    /** 只清空已保存的 API Key，保留服务商、地址与模型设置。 */
    ConfigView clearApiKey(long accountId) {
        ConfigRow existing = store.findConfig(accountId)
                .orElseThrow(() -> new AssistantFailures.InvalidInput("尚未保存模型配置"));
        store.upsertConfig(accountId, existing.provider(), existing.baseUrl(), existing.model(),
                false, null, null, true, existing.enabled(), clock.instant());
        return view(store.findConfig(accountId).orElseThrow());
    }

    /** 一键配置内置服务商（如 DeepSeek）：写入预设地址与模型，并在有 Key 时立即测试连通性。 */
    QuickSetupResult quickSetup(long accountId, QuickSetupCommand command) {
        if (command == null || command.provider() == null || command.provider().isBlank()) {
            throw new AssistantFailures.InvalidInput("请选择要一键配置的服务商");
        }
        AiProviderPresets.Preset preset = AiProviderPresets.find(command.provider())
                .orElseThrow(() -> new AssistantFailures.InvalidInput("不支持的服务商：" + command.provider()));
        if (preset.custom()) {
            throw new AssistantFailures.InvalidInput("自定义服务商请填写 Base URL 与模型后保存");
        }
        ConfigRow existing = store.findConfig(accountId).orElse(null);
        List<String> errors = new ArrayList<>();
        String model = command.model() == null || command.model().isBlank()
                ? preset.defaultModel()
                : command.model().strip();
        validateModel(model, errors);
        String apiKey = command.apiKey() == null ? "" : command.apiKey().strip();
        if (!apiKey.isEmpty()) {
            validateApiKey(apiKey, errors);
        } else if (existing == null || !existing.hasKey()) {
            errors.add("请填写 " + preset.label() + " 的 API Key");
        }
        if (!errors.isEmpty()) {
            throw new AssistantFailures.InvalidInput(errors);
        }
        boolean replaceKey = !apiKey.isEmpty();
        store.upsertConfig(accountId, preset.key(), preset.baseUrl(), model,
                replaceKey, replaceKey ? cipher.encrypt(apiKey) : null, replaceKey ? ApiKeyCipher.hint(apiKey) : null,
                false, true, clock.instant());
        ConfigView configView = view(store.findConfig(accountId).orElseThrow());
        TestResult test = testConnection(accountId);
        return new QuickSetupResult(configView, test);
    }

    TestResult testConnection(long accountId) {
        ActiveConfig active = requireReady(accountId);
        long startedNanos = System.nanoTime();
        try {
            ChatResult result = chatClient.complete(new ChatRequest(
                    active.baseUrl(), active.apiKey(), active.model(),
                    "你是连通性测试助手。", "请只回复：连接成功", 16, 0.0, false));
            int durationMs = elapsedMs(startedNanos);
            Instant now = clock.instant();
            String message = "连接成功：" + result.model();
            store.recordVerification(accountId, true, message, now);
            store.insertJob(accountId, TASK_CONNECTION_TEST, "succeeded", active.provider(), result.model(),
                    "连接测试 · " + active.providerLabel(), message,
                    result.promptTokens(), result.completionTokens(), durationMs, null, null, now);
            return new TestResult(true, durationMs, result.model(), message, now);
        } catch (AssistantFailures.Upstream exception) {
            return recordTestFailure(accountId, active, exception.code(), exception.getMessage(), startedNanos);
        }
    }

    private TestResult recordTestFailure(long accountId, ActiveConfig active, String code, String message,
                                         long startedNanos) {
        int durationMs = elapsedMs(startedNanos);
        Instant now = clock.instant();
        store.recordVerification(accountId, false, message, now);
        store.insertJob(accountId, TASK_CONNECTION_TEST, "failed", active.provider(), active.model(),
                "连接测试 · " + active.providerLabel(), message, 0, 0, durationMs, code, message, now);
        return new TestResult(false, durationMs, active.model(), message, now);
    }

    // ================================================================== 课件整理

    CoursewareResult organizeCourseware(long accountId, CoursewareCommand command) {
        ActiveConfig active = requireReady(accountId);
        if (command == null) {
            throw new AssistantFailures.InvalidInput("请求体不能为空");
        }
        List<String> errors = new ArrayList<>();
        String mode = command.mode() == null || command.mode().isBlank()
                ? "material" : command.mode().strip().toLowerCase(Locale.ROOT);
        if (!mode.equals("material") && !mode.equals("normalize")) {
            errors.add("mode 只能是 material 或 normalize");
        }
        String sourceText = command.sourceText() == null ? "" : command.sourceText().strip();
        if (sourceText.isBlank()) {
            errors.add("请粘贴或上传讲义内容");
        } else if (sourceText.length() > properties.maxInputChars()) {
            errors.add("讲义内容过长（最多 " + properties.maxInputChars() + " 字），请拆分后分次整理");
        }
        String title = command.title() == null ? "" : command.title().strip();
        if (title.length() > MAX_TITLE_CHARS) {
            errors.add("标题最多 " + MAX_TITLE_CHARS + " 字");
        }
        if (mode.equals("material") && title.isBlank()) {
            errors.add("请填写课件标题");
        }
        String subject = command.subject() == null ? "" : command.subject().strip();
        if (subject.length() > 40) {
            errors.add("学科最多 40 字");
        }
        int questionCount = command.questionCount() == null ? 4 : command.questionCount();
        if (questionCount < 0 || questionCount > 20) {
            errors.add("练习题数量需在 0 到 20 之间");
        }
        if (mode.equals("normalize")) {
            questionCount = 0;
        }
        boolean save = Boolean.TRUE.equals(command.save());
        String logicalPath = command.logicalPath() == null ? "" : command.logicalPath().strip();
        if (save) {
            if (subject.isBlank()) {
                errors.add("保存到课件时需要填写学科");
            }
            if (logicalPath.isBlank()) {
                logicalPath = defaultLogicalPath(subject, title.isBlank() ? "AI课件" : title);
            } else {
                logicalPath = CoursewareValidator.normalizePath(logicalPath);
            }
            if (logicalPath.length() > MAX_PATH_CHARS || !logicalPath.endsWith(".md") || !logicalPath.contains("/")) {
                errors.add("课件路径格式应为 学科/文件名.md（以 .md 结尾）");
            }
        }
        if (!errors.isEmpty()) {
            throw new AssistantFailures.InvalidInput(errors);
        }

        long startedNanos = System.nanoTime();
        int promptTokens = 0;
        int completionTokens = 0;
        String model = active.model();
        try {
            ChatResult first = chatClient.complete(new ChatRequest(
                    active.baseUrl(), active.apiKey(), active.model(),
                    codec.coursewareSystemPrompt(),
                    codec.coursewareUserPrompt(new CoursewarePromptInput(
                            mode, title, subject, questionCount, sourceText, null, List.of())),
                    properties.maxOutputTokens(), 0.3, true));
            promptTokens += first.promptTokens();
            completionTokens += first.completionTokens();
            model = first.model();
            CoursewareOutput output = codec.parseCourseware(first.content(), title);
            List<String> validationErrors = drafts.precheck(accountId, output.markdown());

            if (!validationErrors.isEmpty()) {
                // 自动修复一轮：把校验错误反馈给模型重新生成
                ChatResult second = chatClient.complete(new ChatRequest(
                        active.baseUrl(), active.apiKey(), active.model(),
                        codec.coursewareSystemPrompt(),
                        codec.coursewareUserPrompt(new CoursewarePromptInput(
                                mode, title, subject, questionCount, sourceText, output.markdown(), validationErrors)),
                        properties.maxOutputTokens(), 0.2, true));
                promptTokens += second.promptTokens();
                completionTokens += second.completionTokens();
                model = second.model();
                CoursewareOutput repaired = codec.parseCourseware(second.content(), title);
                List<String> repairedErrors = drafts.precheck(accountId, repaired.markdown());
                output = repaired;
                validationErrors = repairedErrors;
            }

            List<AnswerDraft> answerDrafts = validAnswers(output.markdown(), output.answers());
            int durationMs = elapsedMs(startedNanos);

            if (!validationErrors.isEmpty()) {
                Instant now = clock.instant();
                long jobId = store.insertJob(accountId, TASK_COURSEWARE, "failed", active.provider(), model,
                        "课件整理 · " + displayTitle(output.title(), title), "未通过平台校验：" + String.join("；", validationErrors),
                        promptTokens, completionTokens, durationMs, "assistant_output_invalid",
                        String.join("；", validationErrors), now);
                return new CoursewareResult(jobId, output.title(), logicalPath, subject, output.markdown(),
                        validationErrors, false, false, null, toGeneratedAnswers(answerDrafts),
                        model, promptTokens, completionTokens, durationMs);
            }

            Long articleId = null;
            if (save) {
                String saveTitle = output.title().isBlank() ? title : output.title();
                try {
                    Created created = editing.create(accountId, subject, saveTitle, logicalPath, output.markdown());
                    articleId = created.articleId();
                    if (!answerDrafts.isEmpty()) {
                        reviews.replaceAnswerKeys(accountId, articleId, toAnswerInputs(answerDrafts));
                        // 答案键入库后再发布一次，让版本清单里的 answer_hash 与答案键一致
                        editing.update(accountId, articleId, output.markdown());
                    }
                } catch (CoursewareFailures.Validation exception) {
                    throw new AssistantFailures.InvalidInput(exception.errors());
                } catch (CoursewareFailures.QuotaExceeded | CoursewareFailures.StorageUnavailable exception) {
                    throw new AssistantFailures.InvalidInput("保存课件失败：" + exception.getMessage());
                }
            }

            Instant now = clock.instant();
            String summary = "生成课件《" + displayTitle(output.title(), title) + "》"
                    + (articleId != null ? "，已保存为课件 #" + articleId : "，仅预览未保存")
                    + (answerDrafts.isEmpty() ? "" : "，附 " + answerDrafts.size() + " 题参考答案");
            long jobId = store.insertJob(accountId, TASK_COURSEWARE, "succeeded", active.provider(), model,
                    "课件整理 · " + displayTitle(output.title(), title), summary,
                    promptTokens, completionTokens, durationMs, null, null, now);
            return new CoursewareResult(jobId, output.title(), logicalPath, subject, output.markdown(),
                    List.of(), true, articleId != null, articleId, toGeneratedAnswers(answerDrafts),
                    model, promptTokens, completionTokens, durationMs);
        } catch (AssistantFailures.Upstream | AssistantFailures.InvalidModelOutput exception) {
            recordFailure(accountId, TASK_COURSEWARE, active, model, "课件整理",
                    promptTokens, completionTokens, startedNanos, exception);
            throw exception;
        }
    }

    private List<AnswerDraft> validAnswers(String markdown, List<AnswerDraft> raw) {
        Set<String> questionIds = new LinkedHashSet<>(CoursewareValidator.answerIds(markdown));
        Map<String, AnswerDraft> byId = new LinkedHashMap<>();
        for (AnswerDraft draft : raw) {
            if (draft.answer() == null || draft.answer().isBlank()) {
                continue;
            }
            if (questionIds.contains(draft.questionId())) {
                byId.putIfAbsent(draft.questionId(), draft);
            }
        }
        List<AnswerDraft> ordered = new ArrayList<>();
        for (String id : questionIds) {
            AnswerDraft draft = byId.get(id);
            if (draft != null) {
                ordered.add(draft);
            }
        }
        return ordered;
    }

    // ================================================================== 自动批改

    ReviewQueueView reviewQueue(long accountId, Long learnerId, Integer limit) {
        if (learnerId != null && learnerId <= 0) {
            throw new AssistantFailures.InvalidInput("learnerId 不合法");
        }
        int size = limit == null ? 30 : limit;
        if (size < 1 || size > MAX_GRADE_ITEMS_PER_PAGE) {
            throw new AssistantFailures.InvalidInput("limit 需在 1 到 " + MAX_GRADE_ITEMS_PER_PAGE + " 之间");
        }
        List<PendingReview> items = reviews.pendingReviews(accountId, learnerId, size);
        int total = reviews.pendingReviewCount(accountId, learnerId);
        return new ReviewQueueView(total, items);
    }

    GradeBatchResult autoGrade(long accountId, AutoGradeCommand command) {
        ActiveConfig active = requireReady(accountId);
        if (command == null) {
            throw new AssistantFailures.InvalidInput("请求体不能为空");
        }
        Long learnerId = command.learnerId();
        int limit = command.limit() == null ? 3 : command.limit();
        if (learnerId != null && learnerId <= 0) {
            throw new AssistantFailures.InvalidInput("learnerId 不合法");
        }
        if (limit < 1 || limit > properties.maxBatchSize()) {
            throw new AssistantFailures.InvalidInput("单次批改题数需在 1 到 " + properties.maxBatchSize() + " 之间");
        }
        boolean apply = Boolean.TRUE.equals(command.apply());
        List<PendingReview> pending = reviews.pendingReviews(accountId, learnerId, limit);
        if (pending.isEmpty()) {
            throw new AssistantFailures.InvalidInput("当前没有待批阅的作答");
        }

        long startedNanos = System.nanoTime();
        int promptTokens = 0;
        int completionTokens = 0;
        String model = active.model();
        List<GradeItem> items = new ArrayList<>();
        AssistantFailures.Upstream abortedBy = null;
        int gradedCount = 0;
        int correct = 0;
        int partial = 0;
        int wrong = 0;

        for (int index = 0; index < pending.size(); index++) {
            PendingReview item = pending.get(index);
            if (abortedBy != null) {
                items.add(GradeItem.skipped(item, "前序 AI 调用失败，已跳过"));
                continue;
            }
            try {
                ChatResult result = chatClient.complete(new ChatRequest(
                        active.baseUrl(), active.apiKey(), active.model(),
                        codec.gradeSystemPrompt(),
                        codec.gradeUserPrompt(new GradePromptInput(item.articleTitle(), item.questionId(),
                                item.stem(), item.referenceAnswer(), item.learnerAnswer())),
                        Math.min(properties.maxOutputTokens(), 700), 0.1, true));
                promptTokens += result.promptTokens();
                completionTokens += result.completionTokens();
                model = result.model();
                GradeOutput judgement = codec.parseGrade(result.content());
                boolean applied = false;
                String applyError = null;
                if (apply) {
                    try {
                        reviews.applyReview(accountId, item.learnerId(), item.articleId(), item.questionId(),
                                judgement.result());
                        applied = true;
                    } catch (RuntimeException exception) {
                        applyError = "写入批阅失败：" + safeMessage(exception);
                    }
                }
                if (applyError == null) {
                    gradedCount++;
                    switch (judgement.result()) {
                        case "correct" -> correct++;
                        case "partial" -> partial++;
                        default -> wrong++;
                    }
                }
                items.add(new GradeItem(item.submissionId(), item.learnerId(), item.learnerUsername(),
                        item.articleId(), item.articleTitle(), item.questionId(),
                        judgement.result(), judgement.confidence(), judgement.reason(), applied, applyError));
            } catch (AssistantFailures.InvalidModelOutput exception) {
                items.add(GradeItem.failed(item, exception.getMessage()));
            } catch (AssistantFailures.Upstream exception) {
                abortedBy = exception;
                items.add(GradeItem.failed(item, exception.getMessage()));
            }
        }

        int durationMs = elapsedMs(startedNanos);
        Instant now = clock.instant();
        if (gradedCount == 0 && abortedBy != null) {
            store.insertJob(accountId, TASK_AUTO_GRADE, "failed", active.provider(), model,
                    "自动批改 · " + pending.size() + " 题", abortedBy.getMessage(),
                    promptTokens, completionTokens, durationMs, abortedBy.code(), abortedBy.getMessage(), now);
            throw abortedBy;
        }

        int failedCount = (int) items.stream().filter(item -> item.error() != null).count();
        int remaining = reviews.pendingReviewCount(accountId, learnerId);
        String outcome = "正确 " + correct + " · 半对 " + partial + " · 错误 " + wrong
                + (failedCount > 0 ? " · 失败 " + failedCount : "");
        String summary = (apply ? "已写入批阅：" : "仅建议未写入：") + outcome;
        long jobId = store.insertJob(accountId, TASK_AUTO_GRADE, "succeeded", active.provider(), model,
                "自动批改 · " + gradedCount + " 题", summary,
                promptTokens, completionTokens, durationMs, null, null, now);
        return new GradeBatchResult(jobId, apply, gradedCount, failedCount, remaining, items,
                model, promptTokens, completionTokens, durationMs);
    }

    // ================================================================== 参考答案

    AnswerKeysResult generateAnswerKeys(long accountId, AnswerKeysCommand command) {
        ActiveConfig active = requireReady(accountId);
        if (command == null || command.articleId() == null || command.articleId() <= 0) {
            throw new AssistantFailures.InvalidInput("请选择要生成参考答案的课件");
        }
        long articleId = command.articleId();
        boolean overwrite = Boolean.TRUE.equals(command.overwrite());
        boolean apply = Boolean.TRUE.equals(command.apply());

        ArticleContent article;
        try {
            article = editing.read(accountId, articleId);
        } catch (CoursewareFailures.NotFound | CoursewareFailures.ContentMissing exception) {
            throw new AssistantFailures.NotFound("课件不存在、尚未发布或正文文件缺失");
        }
        List<String> questionIds = distinctQuestionIds(article.markdown());
        if (questionIds.isEmpty()) {
            throw new AssistantFailures.NoQuestions();
        }
        Map<String, AnswerKeyView> existing = new HashMap<>();
        for (AnswerKeyView key : reviews.answerKeys(accountId, articleId)) {
            existing.put(key.questionId(), key);
        }
        List<String> targetIds = new ArrayList<>();
        for (String id : questionIds) {
            AnswerKeyView current = existing.get(id);
            boolean blank = current == null || current.answerText() == null || current.answerText().isBlank();
            if (overwrite || blank) {
                targetIds.add(id);
            }
        }
        if (targetIds.isEmpty()) {
            return new AnswerKeysResult(null, articleId, article.title(), 0, false, List.of(),
                    "所有题目都已有参考答案，无需生成；如需重写请勾选“覆盖已有答案”", null, 0, 0, 0);
        }

        List<QuestionStem> stems = new ArrayList<>();
        for (String id : targetIds) {
            stems.add(new QuestionStem(id, CoursewareStemExtractor.extract(article.markdown(), id)));
        }
        Set<String> allowedIds = new LinkedHashSet<>(targetIds);
        long startedNanos = System.nanoTime();
        int maxTokens = Math.min(properties.maxOutputTokens(), Math.max(1024, 280 * targetIds.size()));
        try {
            ChatResult result = chatClient.complete(new ChatRequest(
                    active.baseUrl(), active.apiKey(), active.model(),
                    codec.answersSystemPrompt(),
                    codec.answersUserPrompt(article.title(), stems),
                    maxTokens, 0.2, true));
            int durationMs = elapsedMs(startedNanos);
            List<AnswerDraft> generated = codec.parseAnswers(result.content(), allowedIds);
            if (generated.isEmpty()) {
                throw new AssistantFailures.InvalidModelOutput("AI 没有给出任何可用的参考答案，请重试");
            }
            boolean applied = false;
            if (apply) {
                reviews.replaceAnswerKeys(accountId, articleId, mergeAnswerKeys(questionIds, existing, generated));
                applied = true;
            }
            Instant now = clock.instant();
            String summary = "为《" + article.title() + "》生成 " + generated.size() + " 题参考答案"
                    + (applied ? "，已写入" : "，仅建议未写入");
            long jobId = store.insertJob(accountId, TASK_ANSWER_KEYS, "succeeded", active.provider(), result.model(),
                    "参考答案 · " + article.title(), summary,
                    result.promptTokens(), result.completionTokens(), durationMs, null, null, now);
            return new AnswerKeysResult(jobId, articleId, article.title(), generated.size(), applied,
                    toGeneratedAnswers(generated), summary, result.model(),
                    result.promptTokens(), result.completionTokens(), durationMs);
        } catch (AssistantFailures.Upstream | AssistantFailures.InvalidModelOutput exception) {
            recordFailure(accountId, TASK_ANSWER_KEYS, active, active.model(), "参考答案 · " + article.title(),
                    0, 0, startedNanos, exception);
            throw exception;
        }
    }

    private List<AnswerKeyInput> mergeAnswerKeys(List<String> questionIds, Map<String, AnswerKeyView> existing,
                                                 List<AnswerDraft> generated) {
        Map<String, AnswerDraft> generatedById = new HashMap<>();
        for (AnswerDraft draft : generated) {
            generatedById.put(draft.questionId(), draft);
        }
        List<AnswerKeyInput> merged = new ArrayList<>();
        for (String id : questionIds) {
            AnswerDraft draft = generatedById.get(id);
            if (draft != null) {
                merged.add(new AnswerKeyInput(id, draft.answer(), false));
                continue;
            }
            AnswerKeyView current = existing.get(id);
            if (current != null) {
                merged.add(new AnswerKeyInput(id, current.answerText(), current.autoGrade()));
            } else {
                merged.add(new AnswerKeyInput(id, "", false));
            }
        }
        return merged;
    }

    private static List<String> distinctQuestionIds(String markdown) {
        return new ArrayList<>(new LinkedHashSet<>(CoursewareStemExtractor.questionIds(markdown)));
    }

    // ================================================================== 学情点评

    LearnerReportResult learnerReport(long accountId, long learnerId) {
        ActiveConfig active = requireReady(accountId);
        if (learnerId <= 0) {
            throw new AssistantFailures.InvalidInput("learnerId 不合法");
        }
        LearnerBrief brief;
        try {
            brief = learnerBriefs.brief(accountId, learnerId);
        } catch (LearnerNotAvailable exception) {
            throw new AssistantFailures.NotFound(exception.getMessage());
        }
        long startedNanos = System.nanoTime();
        try {
            ChatResult result = chatClient.complete(new ChatRequest(
                    active.baseUrl(), active.apiKey(), active.model(),
                    codec.reportSystemPrompt(),
                    codec.reportUserPrompt(renderBrief(brief)),
                    Math.min(properties.maxOutputTokens(), 1800), 0.6, false));
            int durationMs = elapsedMs(startedNanos);
            String report = stripFence(result.content()).strip();
            if (report.isEmpty()) {
                throw new AssistantFailures.InvalidModelOutput("AI 返回了空的学情点评，请重试");
            }
            Instant now = clock.instant();
            long jobId = store.insertJob(accountId, TASK_LEARNER_REPORT, "succeeded", active.provider(), result.model(),
                    "学情点评 · " + brief.username(), "约 " + report.length() + " 字",
                    result.promptTokens(), result.completionTokens(), durationMs, null, null, now);
            return new LearnerReportResult(jobId, learnerId, brief.username(), report, result.model(),
                    result.promptTokens(), result.completionTokens(), durationMs);
        } catch (AssistantFailures.Upstream | AssistantFailures.InvalidModelOutput exception) {
            recordFailure(accountId, TASK_LEARNER_REPORT, active, active.model(), "学情点评 · " + brief.username(),
                    0, 0, startedNanos, exception);
            throw exception;
        }
    }

    private String renderBrief(LearnerBrief brief) {
        StringBuilder text = new StringBuilder();
        text.append("学员：").append(brief.username()).append('\n');
        text.append("积分：").append(brief.points()).append("（历史累计 ").append(brief.lifetimePoints())
                .append("）｜等级：Lv.").append(brief.level()).append('\n');
        text.append("近 30 天：签到 ").append(brief.checkInDays30()).append(" 天，有作答的天数 ")
                .append(brief.activeDays30()).append(" 天，共提交 ").append(brief.submissions30d()).append(" 次\n");
        text.append("最近一次学习活动：")
                .append(brief.lastActivityAt() == null ? "暂无"
                        : DAY_FORMAT.format(brief.lastActivityAt().atZone(zone)))
                .append("\n\n");
        text.append("各学科进度（只统计当前老师可见的课件）：\n");
        if (brief.subjects().isEmpty()) {
            text.append("- 暂无学科进度数据\n");
        } else {
            for (SubjectBrief subject : brief.subjects()) {
                String completion = subject.totalQuestions() <= 0 ? "—"
                        : Math.round(subject.submittedQuestions() * 100.0 / subject.totalQuestions()) + "%";
                text.append("- ").append(subject.subject() == null || subject.subject().isBlank() ? "未分科" : subject.subject())
                        .append("：共 ").append(subject.totalQuestions()).append(" 题，已提交 ")
                        .append(subject.submittedQuestions()).append(" 题（").append(completion)
                        .append("），待批阅 ").append(subject.pendingReviews()).append(" 题\n");
            }
        }
        text.append("\n最近提交记录（最多 10 条）：\n");
        if (brief.recentSubmissions().isEmpty()) {
            text.append("- 暂无提交记录\n");
        } else {
            int index = 0;
            for (SubmissionBrief submission : brief.recentSubmissions()) {
                if (index++ >= 10) {
                    break;
                }
                text.append("- ").append(DAY_FORMAT.format(submission.submittedAt().atZone(zone)))
                        .append(" · 课件 #").append(submission.articleId())
                        .append(" 第 ").append(submission.questionId()).append(" 题 · ")
                        .append(reviewLabel(submission.reviewStatus(), submission.reviewResult())).append('\n');
            }
        }
        return text.toString();
    }

    private static String reviewLabel(String status, String result) {
        if (!"reviewed".equals(status)) {
            return "待批阅";
        }
        if (result == null) {
            return "已批阅";
        }
        return switch (result) {
            case "correct" -> "已批阅（正确）";
            case "partial" -> "已批阅（半对）";
            case "wrong" -> "已批阅（错误）";
            default -> "已批阅（" + result + "）";
        };
    }

    // ================================================================== 任务记录

    JobsView jobs(long accountId, Integer limit) {
        int size = limit == null ? 20 : limit;
        if (size < 1 || size > 50) {
            throw new AssistantFailures.InvalidInput("limit 需在 1 到 50 之间");
        }
        UsageRow usageRow = store.usage(accountId, clock.instant().minus(Duration.ofDays(7)));
        List<JobRow> rows = store.listJobs(accountId, size);
        List<JobView> jobs = rows.stream().map(JobView::from).toList();
        UsageView usage = new UsageView(usageRow.totalJobs(), usageRow.succeededJobs(), usageRow.failedJobs(),
                usageRow.promptTokens() + usageRow.completionTokens(), usageRow.jobs7d());
        return new JobsView(usage, jobs);
    }

    // ================================================================== 辅助

    private ConfigView view(ConfigRow row) {
        List<PresetView> presets = AiProviderPresets.all().stream()
                .map(preset -> new PresetView(preset.key(), preset.label(), preset.baseUrl(), preset.defaultModel(),
                        preset.models().stream().map(model -> new ModelView(model.id(), model.label(), model.note())).toList(),
                        preset.description(), preset.apiKeyUrl(), preset.custom()))
                .toList();
        Limits limits = new Limits(properties.maxInputChars(), properties.maxBatchSize(),
                properties.maxOutputTokens(), (int) properties.requestTimeout().toSeconds(),
                MAX_GRADE_ITEMS_PER_PAGE);
        if (row == null) {
            return new ConfigView(null, null, null, null, false, null, false, false,
                    null, null, null, null, presets, limits);
        }
        String providerLabel = AiProviderPresets.find(row.provider())
                .map(AiProviderPresets.Preset::label)
                .orElse(row.provider());
        boolean hasKey = row.hasKey();
        boolean ready = hasKey && row.enabled();
        return new ConfigView(row.provider(), providerLabel, row.baseUrl(), row.model(), hasKey,
                row.apiKeyHint(), row.enabled(), ready, row.lastVerifiedAt(), row.lastVerifyOk(),
                row.lastVerifyMessage(), row.updatedAt(), presets, limits);
    }

    private ActiveConfig requireReady(long accountId) {
        ConfigRow row = store.findConfig(accountId).orElseThrow(AssistantFailures.NotConfigured::new);
        if (!row.hasKey()) {
            throw new AssistantFailures.NotConfigured();
        }
        if (!row.enabled()) {
            throw new AssistantFailures.InvalidInput("AI 助教已停用，请先在“模型配置”中开启");
        }
        String apiKey;
        try {
            apiKey = cipher.decrypt(row.apiKeyCiphertext());
        } catch (IllegalStateException exception) {
            throw new AssistantFailures.InvalidInput("API Key 无法解密（服务端加密口令可能已变更），请重新填写 API Key");
        }
        String providerLabel = AiProviderPresets.find(row.provider())
                .map(AiProviderPresets.Preset::label)
                .orElse(row.provider());
        return new ActiveConfig(row.provider(), providerLabel, row.baseUrl(), row.model(), apiKey);
    }

    private void recordFailure(long accountId, String taskType, ActiveConfig active, String model, String title,
                               int promptTokens, int completionTokens, long startedNanos, RuntimeException exception) {
        String code;
        String message = safeMessage(exception);
        if (exception instanceof AssistantFailures.Upstream upstream) {
            code = upstream.code();
        } else if (exception instanceof AssistantFailures.InvalidModelOutput) {
            code = "ai_output_invalid";
        } else {
            code = "ai_task_failed";
        }
        store.insertJob(accountId, taskType, "failed", active.provider(), model, title, message,
                promptTokens, completionTokens, elapsedMs(startedNanos), code, message, clock.instant());
    }

    private static String normalizeModel(String raw, List<String> errors) {
        String model = raw == null ? "" : raw.strip();
        validateModel(model, errors);
        return model;
    }

    private static void validateModel(String model, List<String> errors) {
        if (model == null || model.isBlank()) {
            errors.add("请填写模型名称");
            return;
        }
        if (model.length() > MAX_MODEL_CHARS) {
            errors.add("模型名称最多 " + MAX_MODEL_CHARS + " 个字符");
        }
        if (model.chars().anyMatch(Character::isWhitespace) || model.chars().anyMatch(Character::isISOControl)) {
            errors.add("模型名称不能包含空白或控制字符");
        }
    }

    private static void validateApiKey(String apiKey, List<String> errors) {
        if (apiKey.length() < 8 || apiKey.length() > 400) {
            errors.add("API Key 长度需在 8 到 400 个字符之间");
            return;
        }
        if (apiKey.chars().anyMatch(ch -> ch < 0x21 || ch > 0x7E)) {
            errors.add("API Key 只能包含可见的 ASCII 字符，不能有空格或换行");
        }
    }

    private static String defaultLogicalPath(String subject, String title) {
        String name = title.strip().replaceAll("[\\\\/:*?\"<>|\\s]+", "-");
        if (name.isBlank()) {
            name = "AI课件";
        }
        if (name.length() > 60) {
            name = name.substring(0, 60);
        }
        String subjectPart = subject.isBlank() ? "未分科" : subject.strip().replaceAll("[\\\\/:*?\"<>|]+", "-");
        return CoursewareValidator.normalizePath(subjectPart + "/" + name + ".md");
    }

    private static String displayTitle(String generated, String fallback) {
        String value = generated == null || generated.isBlank() ? fallback : generated;
        if (value == null || value.isBlank()) {
            return "未命名课件";
        }
        return value.strip();
    }

    private static List<AnswerKeyInput> toAnswerInputs(List<AnswerDraft> drafts) {
        return drafts.stream()
                .map(draft -> new AnswerKeyInput(draft.questionId(), draft.answer(), false))
                .toList();
    }

    private static List<GeneratedAnswer> toGeneratedAnswers(List<AnswerDraft> drafts) {
        return drafts.stream()
                .map(draft -> new GeneratedAnswer(draft.questionId(), draft.answer(), draft.explanation()))
                .toList();
    }

    private static String stripFence(String content) {
        if (content == null) {
            return "";
        }
        String text = content.strip();
        if (text.startsWith("```")) {
            int firstLineEnd = text.indexOf('\n');
            if (firstLineEnd > 0) {
                text = text.substring(firstLineEnd + 1).strip();
            }
            if (text.endsWith("```")) {
                text = text.substring(0, text.length() - 3).strip();
            }
        }
        return text;
    }

    private static String safeMessage(RuntimeException exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? "操作失败，请重试" : message.strip();
    }

    private static int elapsedMs(long startedNanos) {
        return (int) Math.max(0, (System.nanoTime() - startedNanos) / 1_000_000);
    }

    private record ActiveConfig(String provider, String providerLabel, String baseUrl, String model, String apiKey) {
    }

    // ================================================================== 对外数据

    record ConfigView(
            String provider,
            String providerLabel,
            String baseUrl,
            String model,
            boolean hasKey,
            String apiKeyHint,
            boolean enabled,
            boolean ready,
            Instant lastVerifiedAt,
            Boolean lastVerifyOk,
            String lastVerifyMessage,
            Instant updatedAt,
            List<PresetView> presets,
            Limits limits) {
    }

    record PresetView(
            String key,
            String label,
            String baseUrl,
            String defaultModel,
            List<ModelView> models,
            String description,
            String apiKeyUrl,
            boolean custom) {
    }

    record ModelView(String id, String label, String note) {
    }

    record Limits(int maxInputChars, int maxBatchSize, int maxOutputTokens, int timeoutSeconds, int queuePageSize) {
    }

    record SaveConfigCommand(String provider, String baseUrl, String model, String apiKey,
                             Boolean removeApiKey, Boolean enabled) {
    }

    record QuickSetupCommand(String provider, String model, String apiKey) {
    }

    record QuickSetupResult(ConfigView config, TestResult test) {
    }

    record TestResult(boolean ok, int latencyMs, String model, String message, Instant testedAt) {
    }

    record CoursewareCommand(String mode, String title, String subject, String logicalPath,
                             Integer questionCount, String sourceText, Boolean save) {
    }

    record GeneratedAnswer(String questionId, String answer, String explanation) {
    }

    record CoursewareResult(
            Long jobId,
            String title,
            String logicalPath,
            String subject,
            String markdown,
            List<String> validationErrors,
            boolean valid,
            boolean saved,
            Long articleId,
            List<GeneratedAnswer> answers,
            String model,
            int promptTokens,
            int completionTokens,
            int durationMs) {
    }

    record ReviewQueueView(int total, List<PendingReview> items) {
    }

    record AutoGradeCommand(Long learnerId, Integer limit, Boolean apply) {
    }

    record GradeItem(
            long submissionId,
            long learnerId,
            String learnerUsername,
            long articleId,
            String articleTitle,
            String questionId,
            String result,
            double confidence,
            String reason,
            boolean applied,
            String error) {

        static GradeItem skipped(PendingReview item, String reason) {
            return new GradeItem(item.submissionId(), item.learnerId(), item.learnerUsername(), item.articleId(),
                    item.articleTitle(), item.questionId(), null, 0, null, false, reason);
        }

        static GradeItem failed(PendingReview item, String reason) {
            return new GradeItem(item.submissionId(), item.learnerId(), item.learnerUsername(), item.articleId(),
                    item.articleTitle(), item.questionId(), null, 0, null, false, reason);
        }
    }

    record GradeBatchResult(
            long jobId,
            boolean apply,
            int graded,
            int failed,
            int remaining,
            List<GradeItem> items,
            String model,
            int promptTokens,
            int completionTokens,
            int durationMs) {
    }

    record AnswerKeysCommand(Long articleId, Boolean overwrite, Boolean apply) {
    }

    record AnswerKeysResult(
            Long jobId,
            long articleId,
            String articleTitle,
            int generated,
            boolean applied,
            List<GeneratedAnswer> items,
            String message,
            String model,
            int promptTokens,
            int completionTokens,
            int durationMs) {
    }

    record LearnerReportResult(
            long jobId,
            long learnerId,
            String learnerUsername,
            String report,
            String model,
            int promptTokens,
            int completionTokens,
            int durationMs) {
    }

    record UsageView(int totalJobs, int succeededJobs, int failedJobs, long totalTokens, int jobs7d) {
    }

    record JobView(
            long id,
            String taskType,
            String taskTypeLabel,
            String status,
            String provider,
            String model,
            String title,
            String summary,
            int promptTokens,
            int completionTokens,
            int durationMs,
            String errorCode,
            String errorMessage,
            Instant createdAt) {

        static JobView from(JobRow row) {
            return new JobView(row.id(), row.taskType(), taskTypeLabel(row.taskType()), row.status(),
                    row.provider(), row.model(), row.title(), row.summary(),
                    row.promptTokens(), row.completionTokens(), row.durationMs(),
                    row.errorCode(), row.errorMessage(), row.createdAt());
        }

        private static String taskTypeLabel(String taskType) {
            return switch (taskType) {
                case TASK_CONNECTION_TEST -> "连接测试";
                case TASK_COURSEWARE -> "课件整理";
                case TASK_AUTO_GRADE -> "自动批改";
                case TASK_ANSWER_KEYS -> "参考答案";
                case TASK_LEARNER_REPORT -> "学情点评";
                default -> taskType;
            };
        }
    }

    record JobsView(UsageView usage, List<JobView> jobs) {
    }
}