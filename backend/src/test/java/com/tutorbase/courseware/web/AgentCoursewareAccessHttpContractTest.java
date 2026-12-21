package com.tutorbase.courseware.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import com.tutorbase.shared.http.TraceIdFilter;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 教师接入令牌：网页签发 → Agent 仅凭 Bearer 上传课件（含答案、新科目 baseVersion=0）→
 * 老师间隔离、接口白名单、吊销 / 过期 / 改密码后失效、审计记录 api_token_id。
 */
@Tag("integration")
@Testcontainers
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration",
        "tutor.identity.cookie-name=TUTOR_SESSION",
        "tutor.identity.cookie-secure=false",
        "tutor.identity.csrf-secret=agent-courseware-access-contract-test-secret",
        "tutor.identity.public-mutation-limit=100"
})
class AgentCoursewareAccessHttpContractTest {

    private static final Path STORAGE_ROOT = createStorageRoot();

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("tutor.courseware.root", () -> STORAGE_ROOT.toString());
    }

    @Autowired
    private WebApplicationContext applicationContext;

    @Autowired
    private TraceIdFilter traceIdFilter;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwords;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;

    @BeforeEach
    void configureMockMvcAndData() {
        mockMvc = MockMvcBuilders.webAppContextSetup(applicationContext)
                .addFilters(traceIdFilter)
                .apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity())
                .build();
        clearStorage();
        jdbc.update("DELETE FROM public.article_answer_keys");
        jdbc.update("DELETE FROM public.course_copy");
        jdbc.update("DELETE FROM public.course_draft");
        jdbc.update("DELETE FROM public.course_share");
        jdbc.update("DELETE FROM public.course_article");
        jdbc.update("DELETE FROM public.course_release_head");
        jdbc.update("DELETE FROM public.course_release");
        jdbc.update("DELETE FROM public.course_operation_log");
        jdbc.update("DELETE FROM public.course_notification");
        jdbc.update("DELETE FROM public.courseware_catalog");
        jdbc.update("DELETE FROM public.course_folder");
        jdbc.update("DELETE FROM public.account_api_token");
        jdbc.update("DELETE FROM public.account_session");
        jdbc.update("DELETE FROM public.account");
        jdbc.update("DELETE FROM public.student");
        jdbc.update("INSERT INTO public.student (id, username, permissions) VALUES (2, 'alpha', '{}')");
        jdbc.update("INSERT INTO public.student (id, username, permissions) VALUES (3, 'beta', '{}')");
        insertAdmin(2, "alpha", "Alpha-password-2026");
        insertAdmin(3, "beta", "Beta-password-2026");
    }

    @Test
    void teacherIssuesTokenThenAgentUploadsCoursewareWithAnswersAndNoCsrf() throws Exception {
        Cookie alpha = login(csrf(null), "alpha", "Alpha-password-2026");
        String csrf = csrf(alpha).csrfToken();

        MvcResult created = mockMvc.perform(post("/api/v1/admin/api-tokens")
                        .cookie(alpha)
                        .header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "课件 Agent", "expiresInDays", 30))))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.name").value("课件 Agent"))
                .andExpect(jsonPath("$.scopes[0]").value("courseware"))
                .andReturn();
        JsonNode createdJson = json(created);
        String token = createdJson.get("token").asString();
        long tokenId = createdJson.get("id").asLong();
        assertThat(token).startsWith("tbt_pat_");
        assertThat(createdJson.get("hint").asString()).isEqualTo(token.substring(0, 12) + "…"
                + token.substring(token.length() - 4));

        MvcResult listed = mockMvc.perform(get("/api/v1/admin/api-tokens").cookie(alpha))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(tokenId))
                .andExpect(jsonPath("$.items[0].name").value("课件 Agent"))
                .andExpect(jsonPath("$.items[0].status").value("active"))
                .andReturn();
        assertThat(listed.getResponse().getContentAsString()).doesNotContain(token);

        // 新科目：manifest 还是 404，baseVersion=0 直接创建首个发布版本。
        mockMvc.perform(get("/api/v1/admin/courseware/workspace/manifest")
                        .param("subject", "高中化学")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("courseware_not_found"));

        mockMvc.perform(post("/api/v1/admin/courseware/workspace/push")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subject", "高中化学",
                                "baseVersion", 0,
                                "files", List.of(
                                        Map.of("logicalPath", "高中化学/第一讲.md",
                                                "markdown", "# 第一讲\n\n【题干1】1+1=?\n\n【@1】\n",
                                                "answers", List.of(Map.of(
                                                        "questionId", "1", "answer", "2", "autoGrade", true))),
                                        Map.of("logicalPath", "高中化学/讲义/导读.md",
                                                "markdown", "# 导读\n\n纯讲义正文。"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.articleCount").value(2))
                .andExpect(jsonPath("$.changedCount").value(2))
                .andExpect(jsonPath("$.deletedCount").value(0));

        MvcResult manifest = mockMvc.perform(get("/api/v1/admin/courseware/workspace/manifest")
                        .param("subject", "高中化学")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.entries.length()").value(2))
                .andReturn();
        long articleId = entryArticleId(json(manifest), "高中化学/第一讲.md");

        mockMvc.perform(get("/api/v1/admin/articles/{articleId}/answer-keys", articleId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].questionId").value("1"))
                .andExpect(jsonPath("$[0].answerText").value("2"))
                .andExpect(jsonPath("$[0].autoGrade").value(true));

        // 改正文与答案：同一个令牌、不带 Cookie / CSRF，走乐观锁发布新版本。
        mockMvc.perform(post("/api/v1/admin/courseware/workspace/push")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subject", "高中化学",
                                "baseVersion", 1,
                                "files", List.of(Map.of(
                                        "logicalPath", "高中化学/第一讲.md",
                                        "markdown", "# 第一讲\n\n【题干1】1+2=?\n\n【@1】\n",
                                        "answers", List.of(Map.of(
                                                "questionId", "1", "answer", "3", "autoGrade", true))))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.changedCount").value(1));

        assertThat(jdbc.queryForObject("""
                SELECT answer_text FROM public.article_answer_keys
                WHERE blog_id = ? AND question_id = '1'
                """, String.class, articleId)).isEqualTo("3");

        // 答案数量不匹配：整批拒绝，版本不变。
        mockMvc.perform(post("/api/v1/admin/courseware/workspace/push")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subject", "高中化学",
                                "baseVersion", 2,
                                "files", List.of(Map.of(
                                        "logicalPath", "高中化学/第一讲.md",
                                        "markdown", "# 第一讲\n\n【题干1】1+3=?\n\n【@1】\n",
                                        "answers", List.of()))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("courseware_validation_failed"));
        assertThat(jdbc.queryForObject("""
                SELECT r.version FROM public.course_release_head AS h
                JOIN public.course_release AS r ON r.id = h.release_id
                JOIN public.account AS a ON a.id = h.teacher_account_id
                WHERE a.username = 'alpha' AND h.subject = '高中化学'
                """, Integer.class)).isEqualTo(2);

        // 已有版本的科目再传 baseVersion=0 → 409。
        mockMvc.perform(post("/api/v1/admin/courseware/workspace/push")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subject", "高中化学",
                                "baseVersion", 0,
                                "files", List.of(Map.of("logicalPath", "高中化学/第二讲.md", "markdown", "正文"))))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("courseware_release_conflict"));

        // 审计：由令牌发起的发布与推送写入 api_token_id，网页会话操作为 NULL。
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM public.course_operation_log
                WHERE api_token_id = ? AND action IN ('git_push', 'publish')
                """, Long.class, tokenId)).isGreaterThanOrEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT last_used_at IS NOT NULL FROM public.account_api_token WHERE id = ?",
                Boolean.class, tokenId)).isTrue();
    }

    @Test
    void tokenScopeIsolationRevocationExpiryAndPasswordChange() throws Exception {
        Cookie alpha = login(csrf(null), "alpha", "Alpha-password-2026");
        Cookie beta = login(csrf(null), "beta", "Beta-password-2026");
        String alphaToken = createToken(alpha, "alpha-agent");
        long alphaTokenId = tokenId(alphaToken);
        String betaToken = createToken(beta, "beta-agent");

        pushFirstArticle(alphaToken, "高中化学/第一讲.md", "【题干1】题\n\n【@1】\n", "A");
        JsonNode alphaManifest = json(mockMvc.perform(get("/api/v1/admin/courseware/workspace/manifest")
                        .param("subject", "高中化学")
                        .header(HttpHeaders.AUTHORIZATION, bearer(alphaToken)))
                .andExpect(status().isOk())
                .andReturn());
        long alphaArticleId = alphaManifest.get("entries").get(0).get("articleId").asLong();

        // beta 的令牌：看不到 alpha 的科目与篇目，也不能改 alpha 的答案。
        mockMvc.perform(get("/api/v1/admin/courseware/workspace/manifest")
                        .param("subject", "高中化学")
                        .header(HttpHeaders.AUTHORIZATION, bearer(betaToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/admin/courseware/articles/{articleId}", alphaArticleId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(betaToken)))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/admin/articles/{articleId}/answer-keys", alphaArticleId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(betaToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of(
                                        "questionId", "1", "answerText", "hacked", "autoGrade", true))))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("courseware_not_claimed"));

        // 同一逻辑路径在 beta 名下是独立一篇。
        pushFirstArticle(betaToken, "高中化学/第一讲.md", "【题干1】题\n\n【@1】\n", "B");
        JsonNode betaManifest = json(mockMvc.perform(get("/api/v1/admin/courseware/workspace/manifest")
                        .param("subject", "高中化学")
                        .header(HttpHeaders.AUTHORIZATION, bearer(betaToken)))
                .andExpect(status().isOk())
                .andReturn());
        assertThat(betaManifest.get("entries").get(0).get("articleId").asLong()).isNotEqualTo(alphaArticleId);
        mockMvc.perform(get("/api/v1/admin/articles/{articleId}/answer-keys", alphaArticleId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(alphaToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].answerText").value("A"));

        // 白名单：令牌不能访问学员、令牌管理、分享、维护等接口。
        for (String forbidden : List.of(
                "/api/v1/admin/learners",
                "/api/v1/admin/api-tokens",
                "/api/v1/admin/courseware/shares",
                "/api/v1/admin/courseware/maintenance/usage")) {
            mockMvc.perform(get(forbidden).header(HttpHeaders.AUTHORIZATION, bearer(alphaToken)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("api_token_scope_forbidden"));
        }

        // 无效令牌 → 401，不回退到 Cookie。
        mockMvc.perform(get("/api/v1/admin/courseware/overview")
                        .cookie(alpha)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer tbt_pat_" + "x".repeat(43)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_api_token"));

        // 别的老师不能吊销我的令牌。
        mockMvc.perform(delete("/api/v1/admin/api-tokens/{tokenId}", alphaTokenId)
                        .cookie(beta)
                        .header("X-CSRF-TOKEN", csrf(beta).csrfToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("api_token_not_found"));
        mockMvc.perform(get("/api/v1/admin/courseware/overview")
                        .header(HttpHeaders.AUTHORIZATION, bearer(alphaToken)))
                .andExpect(status().isOk());

        // 吊销后立即失效；重复吊销幂等；未知 id 404。
        mockMvc.perform(delete("/api/v1/admin/api-tokens/{tokenId}", alphaTokenId)
                        .cookie(alpha)
                        .header("X-CSRF-TOKEN", csrf(alpha).csrfToken()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/admin/api-tokens/{tokenId}", alphaTokenId)
                        .cookie(alpha)
                        .header("X-CSRF-TOKEN", csrf(alpha).csrfToken()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/admin/api-tokens/{tokenId}", 999_999L)
                        .cookie(alpha)
                        .header("X-CSRF-TOKEN", csrf(alpha).csrfToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("api_token_not_found"));
        mockMvc.perform(get("/api/v1/admin/courseware/overview")
                        .header(HttpHeaders.AUTHORIZATION, bearer(alphaToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_api_token"));
        mockMvc.perform(get("/api/v1/admin/api-tokens").cookie(alpha))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("revoked"));

        // 过期令牌 → 401。
        String expiredToken = "tbt_pat_" + "e".repeat(43);
        long alphaAccountId = accountId("alpha");
        jdbc.update("""
                INSERT INTO public.account_api_token
                    (account_id, name, token_hash, token_hint, expires_at, created_at)
                VALUES (?, 'expired-agent', ?, ?, now() - interval '1 day', now() - interval '3 days')
                """, alphaAccountId, sha256(expiredToken), expiredToken.substring(0, 12) + "…"
                + expiredToken.substring(expiredToken.length() - 4));
        mockMvc.perform(get("/api/v1/admin/courseware/overview")
                        .header(HttpHeaders.AUTHORIZATION, bearer(expiredToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_api_token"));

        // 改密码会吊销该账户所有令牌。
        String anotherToken = createToken(alpha, "alpha-agent-2");
        mockMvc.perform(get("/api/v1/admin/courseware/overview")
                        .header(HttpHeaders.AUTHORIZATION, bearer(anotherToken)))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/password")
                        .cookie(alpha)
                        .header("X-CSRF-TOKEN", csrf(alpha).csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "Alpha-password-2026",
                                "newPassword", "Alpha-password-2027"))))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/admin/courseware/overview")
                        .header(HttpHeaders.AUTHORIZATION, bearer(anotherToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_api_token"));

        // 账号停用 → 令牌立即失效。
        String betaSecond = createToken(beta, "beta-agent-2");
        jdbc.update("UPDATE public.account SET status = 'disabled' WHERE username_normalized = 'beta'");
        mockMvc.perform(get("/api/v1/admin/courseware/overview")
                        .header(HttpHeaders.AUTHORIZATION, bearer(betaSecond)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_api_token"));
    }

    @Test
    void agentValidatesWorkspaceBeforePushWithoutWriting() throws Exception {
        Cookie alpha = login(csrf(null), "alpha", "Alpha-password-2026");
        String token = createToken(alpha, "validate-agent");

        // 格式错误：与 push 同一套校验，返回 200 + ok=false + errors，不写库。
        mockMvc.perform(post("/api/v1/admin/courseware/workspace/validate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subject", "高中化学",
                                "baseVersion", 0,
                                "files", List.of(Map.of(
                                        "logicalPath", "高中化学/坏格式.md",
                                        "markdown", "# 坏格式\n\n【题干1】题干和作答编号对不上。\n\n【@2】\n",
                                        "answers", List.of(Map.of("questionId", "2", "answer", "B", "autoGrade", true))))))))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.currentVersion").value(0))
                .andExpect(jsonPath("$.errors.length()").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.errors[0]").value(org.hamcrest.Matchers.containsString("题干")));

        // 通过校验但包含可改进项：返回 warnings，不阻塞。
        mockMvc.perform(post("/api/v1/admin/courseware/workspace/validate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subject", "高中化学",
                                "baseVersion", 0,
                                "files", List.of(
                                        Map.of("logicalPath", "高中化学/第一讲.md",
                                                "markdown", "# 第一讲\n\n【题干1】1+1=?\n\n【@1】\n",
                                                "answers", List.of(Map.of(
                                                        "questionId", "1", "answer", "2", "autoGrade", true))),
                                        Map.of("logicalPath", "高中化学/第二讲.md",
                                                "markdown", "# 第二讲\n\n【题干1】这是第二道题的题干。\n\n    【@1】\n",
                                                "answers", List.of(Map.of(
                                                        "questionId", "1", "answer", "略", "autoGrade", false))))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.errors.length()").value(0))
                .andExpect(jsonPath("$.warnings.length()").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.warnings[0]").value(org.hamcrest.Matchers.containsString("缩进")))
                .andExpect(jsonPath("$.files.length()").value(2))
                .andExpect(jsonPath("$.files[0].questionCount").value(1))
                .andExpect(jsonPath("$.changedPaths.length()").value(2));

        // 版本不一致也要在预检阶段指出。
        mockMvc.perform(post("/api/v1/admin/courseware/workspace/validate")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subject", "高中化学",
                                "baseVersion", 3,
                                "files", List.of(Map.of(
                                        "logicalPath", "高中化学/第一讲.md",
                                        "markdown", "# 第一讲\n\n【题干1】1+1=?\n\n【@1】\n"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.errors[0]").value(org.hamcrest.Matchers.containsString("不一致")));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM public.course_release", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM public.course_article", Long.class)).isZero();
    }

    private void pushFirstArticle(String token, String logicalPath, String markdown, String answer)
            throws Exception {
        mockMvc.perform(post("/api/v1/admin/courseware/workspace/push")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "subject", "高中化学",
                                "baseVersion", 0,
                                "files", List.of(Map.of(
                                        "logicalPath", logicalPath,
                                        "markdown", markdown,
                                        "answers", List.of(Map.of(
                                                "questionId", "1", "answer", answer, "autoGrade", true))))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
    }

    private String createToken(Cookie adminCookie, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/admin/api-tokens")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", csrf(adminCookie).csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isCreated())
                .andReturn();
        return json(result).get("token").asString();
    }

    private long tokenId(String token) throws Exception {
        return jdbc.queryForObject(
                "SELECT id FROM public.account_api_token WHERE token_hash = ?", Long.class, sha256(token));
    }

    private static long entryArticleId(JsonNode manifest, String logicalPath) {
        for (JsonNode entry : manifest.get("entries")) {
            if (logicalPath.equals(entry.get("logicalPath").asString())) {
                return entry.get("articleId").asLong();
            }
        }
        throw new AssertionError("清单里没有路径：" + logicalPath);
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static byte[] sha256(String value) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    }

    private void insertAdmin(long learnerId, String username, String password) {
        jdbc.update("""
                INSERT INTO public.account
                    (learner_id, username, username_normalized, password_hash, status, role, activated_at)
                VALUES (?, ?, lower(?), ?, 'active', 'administrator', now())
                """, learnerId, username, username, passwords.encode(password));
    }

    private long accountId(String normalizedUsername) {
        return jdbc.queryForObject(
                "SELECT id FROM public.account WHERE username_normalized = ?", Long.class, normalizedUsername);
    }

    private BrowserSession csrf(Cookie existingCookie) throws Exception {
        var request = get("/api/v1/csrf");
        if (existingCookie != null) {
            request.cookie(existingCookie);
        }
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookie = existingCookie == null ? result.getResponse().getCookie("TUTOR_SESSION") : existingCookie;
        String token = objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asString();
        return new BrowserSession(cookie, token);
    }

    private Cookie login(BrowserSession browser, String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/sessions")
                        .cookie(browser.cookie())
                        .header("X-CSRF-TOKEN", browser.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getCookie("TUTOR_SESSION");
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private static void clearStorage() {
        if (!Files.isDirectory(STORAGE_ROOT)) {
            return;
        }
        try (var paths = Files.walk(STORAGE_ROOT)) {
            paths.sorted(java.util.Comparator.reverseOrder())
                    .filter(path -> !path.equals(STORAGE_ROOT))
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (java.io.IOException ignored) {
                            // 清理失败不影响断言结果
                        }
                    });
        } catch (java.io.IOException ignored) {
            // 同上
        }
    }

    private static Path createStorageRoot() {
        try {
            return Files.createTempDirectory("agent-courseware-access-contract-");
        } catch (java.io.IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private record BrowserSession(Cookie cookie, String csrfToken) {
    }
}