package com.tutorbase.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

@Tag("integration")
@Testcontainers
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration",
        "tutor.identity.cookie-name=TUTOR_SESSION",
        "tutor.identity.cookie-secure=false",
        "tutor.identity.csrf-secret=identity-contract-test-secret",
        "tutor.identity.public-mutation-limit=100"
})
class IdentityHttpContractTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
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
        jdbc.update("DELETE FROM public.teacher_registration_application");
        jdbc.update("DELETE FROM public.account_activation");
        jdbc.update("DELETE FROM public.account_session");
        jdbc.update("DELETE FROM public.account");
        jdbc.update("DELETE FROM public.student");
        jdbc.update("INSERT INTO public.student (id, username, permissions) VALUES (2, 'young', '{}')");
        jdbc.update("INSERT INTO public.student (id, username, permissions) VALUES (5, 'Alice', '{9,3}')");
        insertAccount(2, "young", "administrator", "active", "Admin-password-2026");
        insertAccount(5, "Alice", "learner", "pending_activation", null);
        jdbc.update("""
                UPDATE public.student AS s
                SET claimed_by = a.id, claimed_at = now()
                FROM public.account AS a
                WHERE a.username_normalized = 'young'
                  AND s.id IN (2, 5)
                """);
        jdbc.update("UPDATE public.account SET is_super_admin = true WHERE username_normalized = 'young'");
        jdbc.update("""
                INSERT INTO public.account
                    (username, username_normalized, password_hash, status, role, activated_at)
                VALUES ('admin2', 'admin2', ?, 'active', 'administrator', now())
                """, passwords.encode("Admin2-password-2026"));
    }

    @Test
    void givenTrustedBrowserWhenAuthenticatingThenSessionRotatesAuthorizesAndLogsOut() throws Exception {
        BrowserSession anonymous = csrf(null);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM public.account_session", Long.class)).isZero();

        mockMvc.perform(post("/api/v1/sessions")
                        .cookie(anonymous.cookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"young\",\"password\":\"Admin-password-2026\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("csrf_invalid"));

        MvcResult login = mockMvc.perform(post("/api/v1/sessions")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"young\",\"password\":\"Admin-password-2026\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.accountId").isNumber())
                .andExpect(jsonPath("$.learnerId").value(2))
                .andExpect(jsonPath("$.username").value("young"))
                .andExpect(jsonPath("$.roles[0]").value("ADMINISTRATOR"))
                .andExpect(jsonPath("$.superAdmin").value(true))
                .andReturn();

        Cookie authenticatedCookie = requireCookie(login);
        assertThat(authenticatedCookie.getValue()).isNotEqualTo(anonymous.cookie().getValue());

        mockMvc.perform(get("/api/v1/session").cookie(authenticatedCookie))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.roles[0]").value("ADMINISTRATOR"));

        // 管理员账户（young）不进入学员目录，只返回学习者 Alice。
        mockMvc.perform(get("/api/v1/admin/learners").cookie(authenticatedCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].learnerId").value(5))
                .andExpect(jsonPath("$.items[0].username").value("Alice"));

        BrowserSession authenticated = csrf(authenticatedCookie);
        mockMvc.perform(delete("/api/v1/session")
                        .cookie(authenticatedCookie)
                        .header("X-CSRF-TOKEN", authenticated.csrfToken()))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.containsString("Max-Age=0")));

        mockMvc.perform(get("/api/v1/session").cookie(authenticatedCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
    }

    @Test
    void givenPendingLearnerWhenAdministratorIssuesCodeThenActivationIsSingleUse() throws Exception {
        BrowserSession anonymous = csrf(null);
        Cookie adminCookie = login(anonymous, "young", "Admin-password-2026");
        BrowserSession admin = csrf(adminCookie);
        long learnerAccountId = jdbc.queryForObject(
                "SELECT id FROM public.account WHERE username_normalized = 'alice'", Long.class);

        MvcResult issued = mockMvc.perform(post("/api/v1/admin/account-activations")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":" + learnerAccountId + "}"))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string(HttpHeaders.LOCATION,
                        org.hamcrest.Matchers.startsWith("/api/v1/admin/account-activations/")))
                .andExpect(jsonPath("$.activationCode").isNotEmpty())
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn();

        String activationCode = json(issued).get("activationCode").asString();
        assertThat(jdbc.queryForObject(
                "SELECT encode(token_hash, 'hex') FROM public.account_activation", String.class))
                .doesNotContain(activationCode);

        mockMvc.perform(post("/api/v1/account-activations/complete")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", "Alice",
                                "activationCode", activationCode,
                                "password", "Learner-password-2026"))))
                .andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject(
                "SELECT consumed_at IS NOT NULL FROM public.account_activation", Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject(
                "SELECT status FROM public.account WHERE id = ?", String.class, learnerAccountId)).isEqualTo("active");

        mockMvc.perform(post("/api/v1/account-activations/complete")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", "Alice",
                                "activationCode", activationCode,
                                "password", "Another-password-2026"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_activation_token"));
    }

    @Test
    void givenUnknownOrPendingAccountWhenLoggingInThenErrorDoesNotRevealAccountState() throws Exception {
        BrowserSession anonymous = csrf(null);
        String pendingBody = invalidLogin(anonymous, "Alice", "wrong-password");
        String unknownBody = invalidLogin(anonymous, "nobody", "wrong-password");
        assertThat(jsonTextWithoutTraceId(pendingBody)).isEqualTo(jsonTextWithoutTraceId(unknownBody));
    }

    @Test
    void givenMissingOrLearnerSessionWhenSettingPasswordThenAccessIsDenied() throws Exception {
        BrowserSession anonymous = csrf(null);
        mockMvc.perform(put("/api/v1/admin/learners/5/password")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"New-password-2026\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        setActivePassword(5, "Learner-password-2026");
        Cookie learnerCookie = login(csrf(null), "Alice", "Learner-password-2026");
        BrowserSession learner = csrf(learnerCookie);
        mockMvc.perform(put("/api/v1/admin/learners/5/password")
                        .cookie(learnerCookie)
                        .header("X-CSRF-TOKEN", learner.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"New-password-2026\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));
    }

    @Test
    void givenUnclaimedLearnerWhenSettingPasswordOrImpersonatingThenReturnsLearnerNotClaimed() throws Exception {
        jdbc.update("UPDATE public.student SET claimed_by = NULL, claimed_at = NULL WHERE id = 5");
        Cookie adminCookie = login(csrf(null), "young", "Admin-password-2026");
        BrowserSession admin = csrf(adminCookie);

        mockMvc.perform(put("/api/v1/admin/learners/5/password")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Valid-password-2026\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("learner_not_claimed"));

        setActivePassword(5, "Learner-password-2026");
        mockMvc.perform(post("/api/v1/admin/learners/5/impersonate")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("learner_not_claimed"));
    }

    @Test
    void givenAdministratorWhenPasswordIsWeakOrLearnerIsUnknownThenReturnsProblem() throws Exception {
        Cookie adminCookie = login(csrf(null), "young", "Admin-password-2026");
        BrowserSession admin = csrf(adminCookie);

        mockMvc.perform(put("/api/v1/admin/learners/5/password")
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Valid-password-2026\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("csrf_invalid"));

        mockMvc.perform(put("/api/v1/admin/learners/5/password")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        mockMvc.perform(put("/api/v1/admin/learners/5/password")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Eight-char\"}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(put("/api/v1/admin/learners/999/password")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Valid-password-2026\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("resource_not_found"));

        mockMvc.perform(put("/api/v1/admin/learners/2/password")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Valid-password-2026\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict"));

        jdbc.update("UPDATE public.account SET status = 'disabled' WHERE learner_id = 5");
        mockMvc.perform(put("/api/v1/admin/learners/5/password")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Valid-password-2026\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict"));
    }

    @Test
    void givenPendingLearnerWhenAdministratorSetsPasswordThenLearnerCanLoginAndActivationIsRevoked()
            throws Exception {
        long learnerAccountId = accountId("alice");
        jdbc.update("""
                INSERT INTO public.account_activation(account_id, token_hash, expires_at, created_by)
                VALUES (?, decode(repeat('ab', 32), 'hex'), now() + interval '1 day', ?)
                """, learnerAccountId, accountId("young"));
        Cookie adminCookie = login(csrf(null), "young", "Admin-password-2026");
        BrowserSession admin = csrf(adminCookie);

        mockMvc.perform(put("/api/v1/admin/learners/5/password")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Learner-password-2026\"}"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(jdbc.queryForObject(
                "SELECT status FROM public.account WHERE learner_id = 5", String.class)).isEqualTo("active");
        assertThat(jdbc.queryForObject(
                "SELECT revoked_at IS NOT NULL FROM public.account_activation WHERE account_id = ?",
                Boolean.class, learnerAccountId)).isTrue();
        Cookie learnerCookie = login(csrf(null), "Alice", "Learner-password-2026");
        mockMvc.perform(get("/api/v1/session").cookie(learnerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.learnerId").value(5));
    }

    @Test
    void givenActiveLearnerWhenAdministratorResetsPasswordThenOldCredentialAndSessionsAreInvalid()
            throws Exception {
        setActivePassword(5, "Old-password-2026");
        Object originalActivatedAt = jdbc.queryForObject(
                "SELECT activated_at FROM public.account WHERE learner_id = 5", Object.class);
        Cookie learnerCookie = login(csrf(null), "Alice", "Old-password-2026");
        Cookie adminCookie = login(csrf(null), "young", "Admin-password-2026");
        BrowserSession admin = csrf(adminCookie);

        mockMvc.perform(put("/api/v1/admin/learners/5/password")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"New-password-2026\"}"))
                .andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject(
                "SELECT activated_at FROM public.account WHERE learner_id = 5", Object.class))
                .isEqualTo(originalActivatedAt);

        mockMvc.perform(get("/api/v1/session").cookie(learnerCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        mockMvc.perform(get("/api/v1/session").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("ADMINISTRATOR"));
        invalidLogin(csrf(null), "Alice", "Old-password-2026");
        Cookie renewed = login(csrf(null), "Alice", "New-password-2026");
        mockMvc.perform(get("/api/v1/session").cookie(renewed))
                .andExpect(status().isOk());
    }

    @Test
    void givenNewUsernameWhenRegisteringThenAccountIsActiveAndSessionIsEstablished() throws Exception {
        BrowserSession anonymous = csrf(null);
        MvcResult registered = mockMvc.perform(post("/api/v1/accounts")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", "  Bob  ", "password", "Learner-password-2026"))))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.username").value("Bob"))
                .andExpect(jsonPath("$.learnerId").isNumber())
                .andExpect(jsonPath("$.roles[0]").value("LEARNER"))
                .andReturn();

        Cookie registeredCookie = requireCookie(registered);
        assertThat(registeredCookie.getValue()).isNotEqualTo(anonymous.cookie().getValue());
        assertThat(jdbc.queryForObject(
                "SELECT permissions = '{}'::integer[] FROM public.student WHERE username = 'Bob'", Boolean.class))
                .isTrue();
        assertThat(jdbc.queryForObject("""
                SELECT status FROM public.account
                WHERE learner_id = (SELECT id FROM public.student WHERE username = 'Bob')
                """, String.class)).isEqualTo("active");
        assertThat(jdbc.queryForObject("""
                SELECT activated_at IS NOT NULL FROM public.account
                WHERE learner_id = (SELECT id FROM public.student WHERE username = 'Bob')
                """, Boolean.class)).isTrue();

        mockMvc.perform(get("/api/v1/session").cookie(registeredCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("Bob"));
        mockMvc.perform(get("/api/v1/me/content-grants").cookie(registeredCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.articleIds.length()").value(0));
    }

    @Test
    void givenCaseVariantOrTakenUsernameWhenRegisteringThenConflictAndNoOrphanRow() throws Exception {
        BrowserSession anonymous = csrf(null);
        long studentsBefore = jdbc.queryForObject("SELECT count(*) FROM public.student", Long.class);

        // 大小写变体：student 插入成功，但 account username_normalized 唯一索引冲突，事务整体回滚
        mockMvc.perform(post("/api/v1/accounts")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", "ALICE", "password", "Learner-password-2026"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("username_conflict"));

        // 完全同名：student username 唯一约束直接冲突
        mockMvc.perform(post("/api/v1/accounts")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", "Alice", "password", "Learner-password-2026"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("username_conflict"));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM public.student", Long.class))
                .isEqualTo(studentsBefore);
    }

    @Test
    void givenWeakOversizedPasswordOrMissingCsrfWhenRegisteringThenRejected() throws Exception {
        BrowserSession anonymous = csrf(null);
        mockMvc.perform(post("/api/v1/accounts")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Carol\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        mockMvc.perform(post("/api/v1/accounts")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", "Carol", "password", "x".repeat(129)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        mockMvc.perform(post("/api/v1/accounts")
                        .cookie(anonymous.cookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Carol\",\"password\":\"Learner-password-2026\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("csrf_invalid"));
    }

    @Test
    void givenTwoSessionsWhenChangingPasswordThenCurrentSessionSurvivesAndOthersRevoked() throws Exception {
        setActivePassword(5, "Old-password-2026");
        Cookie firstSession = login(csrf(null), "Alice", "Old-password-2026");
        Cookie secondSession = login(csrf(null), "Alice", "Old-password-2026");
        BrowserSession changing = csrf(secondSession);

        mockMvc.perform(put("/api/v1/password")
                        .cookie(secondSession)
                        .header("X-CSRF-TOKEN", changing.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "currentPassword", "Old-password-2026",
                                "newPassword", "New-password-2026"))))
                .andExpect(status().isNoContent());

        // 发起改密的会话保持有效，另一会话被撤销
        mockMvc.perform(get("/api/v1/session").cookie(secondSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("Alice"));
        mockMvc.perform(get("/api/v1/session").cookie(firstSession))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        invalidLogin(csrf(null), "Alice", "Old-password-2026");
        Cookie renewed = login(csrf(null), "Alice", "New-password-2026");
        mockMvc.perform(get("/api/v1/session").cookie(renewed))
                .andExpect(status().isOk());
    }

    @Test
    void givenWrongCurrentPasswordWhenChangingPasswordThenUnauthorized() throws Exception {
        setActivePassword(5, "Learner-password-2026");
        Cookie learnerCookie = login(csrf(null), "Alice", "Learner-password-2026");
        BrowserSession learner = csrf(learnerCookie);

        mockMvc.perform(put("/api/v1/password")
                        .cookie(learnerCookie)
                        .header("X-CSRF-TOKEN", learner.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "currentPassword", "wrong-password",
                                "newPassword", "New-password-2026"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
    }

    @Test
    void givenSameNewPasswordWhenChangingPasswordThenConflictWithoutRevokingSession() throws Exception {
        setActivePassword(5, "Learner-password-2026");
        Cookie learnerCookie = login(csrf(null), "Alice", "Learner-password-2026");
        BrowserSession learner = csrf(learnerCookie);

        mockMvc.perform(put("/api/v1/password")
                        .cookie(learnerCookie)
                        .header("X-CSRF-TOKEN", learner.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "currentPassword", "Learner-password-2026",
                                "newPassword", "Learner-password-2026"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("password_unchanged"));

        mockMvc.perform(get("/api/v1/session").cookie(learnerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("Alice"));
    }

    @Test
    void givenWeakNewPasswordOrAnonymousWhenChangingPasswordThenRejected() throws Exception {
        BrowserSession anonymous = csrf(null);
        mockMvc.perform(put("/api/v1/password")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "currentPassword", "whatever",
                                "newPassword", "New-password-2026"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        setActivePassword(5, "Learner-password-2026");
        Cookie learnerCookie = login(csrf(null), "Alice", "Learner-password-2026");
        BrowserSession learner = csrf(learnerCookie);
        mockMvc.perform(put("/api/v1/password")
                        .cookie(learnerCookie)
                        .header("X-CSRF-TOKEN", learner.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "currentPassword", "Learner-password-2026",
                                "newPassword", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }

    @Test
    void givenAdministratorWhenImpersonatingActiveLearnerThenSessionRotatesWithoutRevokingAdministrator()
            throws Exception {
        setActivePassword(5, "Learner-password-2026");
        Cookie adminCookie = login(csrf(null), "young", "Admin-password-2026");
        BrowserSession admin = csrf(adminCookie);

        MvcResult impersonated = mockMvc.perform(post("/api/v1/admin/learners/5/impersonate")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.learnerId").value(5))
                .andExpect(jsonPath("$.username").value("Alice"))
                .andExpect(jsonPath("$.roles[0]").value("LEARNER"))
                .andReturn();

        Cookie learnerCookie = requireCookie(impersonated);
        assertThat(learnerCookie.getValue()).isNotEqualTo(adminCookie.getValue());

        // 新会话具备学习者身份
        mockMvc.perform(get("/api/v1/session").cookie(learnerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.learnerId").value(5))
                .andExpect(jsonPath("$.roles[0]").value("LEARNER"));

        // 新会话无管理员权限
        mockMvc.perform(get("/api/v1/admin/learners").cookie(learnerCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));

        // 管理员会话未被撤销
        mockMvc.perform(get("/api/v1/session").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("ADMINISTRATOR"));

        // 数据库恰好两条会话，均未撤销
        assertThat(jdbc.queryForObject("SELECT count(*) FROM public.account_session", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM public.account_session WHERE revoked_at IS NULL", Long.class)).isEqualTo(2);
    }

    @Test
    void givenAdministratorWhenImpersonatingUnknownOwnOrNonActiveLearnerThenRejected() throws Exception {
        Cookie adminCookie = login(csrf(null), "young", "Admin-password-2026");
        BrowserSession admin = csrf(adminCookie);
        String url = "/api/v1/admin/learners/%d/impersonate";

        // 不存在的学习者
        mockMvc.perform(post(url.formatted(999))
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("resource_not_found"));

        // 管理员自身的 learner 行（role = 'administrator'）不可进入
        mockMvc.perform(post(url.formatted(2))
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("resource_not_found"));

        // 待激活账户
        mockMvc.perform(post(url.formatted(5))
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict"));

        // 已禁用账户
        setActivePassword(5, "Learner-password-2026");
        jdbc.update("UPDATE public.account SET status = 'disabled' WHERE learner_id = 5");
        mockMvc.perform(post(url.formatted(5))
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict"));
    }

    @Test
    void givenAnonymousLearnerMissingCsrfOrInvalidIdWhenImpersonatingThenRejected() throws Exception {
        BrowserSession anonymous = csrf(null);
        setActivePassword(5, "Learner-password-2026");

        // 匿名
        mockMvc.perform(post("/api/v1/admin/learners/5/impersonate")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));

        // 学习者角色
        Cookie learnerCookie = login(csrf(null), "Alice", "Learner-password-2026");
        BrowserSession learner = csrf(learnerCookie);
        mockMvc.perform(post("/api/v1/admin/learners/5/impersonate")
                        .cookie(learnerCookie)
                        .header("X-CSRF-TOKEN", learner.csrfToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));

        // 缺 CSRF token
        Cookie adminCookie = login(csrf(null), "young", "Admin-password-2026");
        mockMvc.perform(post("/api/v1/admin/learners/5/impersonate").cookie(adminCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("csrf_invalid"));

        // learnerId 必须为正数
        BrowserSession admin = csrf(adminCookie);
        mockMvc.perform(post("/api/v1/admin/learners/0/impersonate")
                        .cookie(adminCookie)
                        .header("X-CSRF-TOKEN", admin.csrfToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));
    }

    private String invalidLogin(BrowserSession browser, String username, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/sessions")
                        .cookie(browser.cookie())
                        .header("X-CSRF-TOKEN", browser.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", username, "password", password))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("invalid_credentials"))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void givenTeacherApplicationWhenSubmittedThenItWaitsWithoutCreatingAnAccount() throws Exception {
        BrowserSession anonymous = csrf(null);
        String password = "Teacher-password-2026";

        MvcResult submitted = mockMvc.perform(post("/api/v1/teacher-applications")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ms.Lin\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.username").value("Ms.Lin"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.approvedAccountId").value(org.hamcrest.Matchers.nullValue()))
                .andReturn();

        assertThat(submitted.getResponse().getCookie("TUTOR_SESSION")).isNull();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM public.account WHERE username_normalized = 'ms.lin'
                """, Long.class)).isZero();
        String storedHash = jdbc.queryForObject("""
                SELECT password_hash FROM public.teacher_registration_application
                WHERE username_normalized = 'ms.lin'
                """, String.class);
        assertThat(storedHash).startsWith("$argon2").isNotEqualTo(password);

        BrowserSession attempt = csrf(null);
        mockMvc.perform(post("/api/v1/sessions")
                        .cookie(attempt.cookie())
                        .header("X-CSRF-TOKEN", attempt.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ms.Lin\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("invalid_credentials"));
    }

    @Test
    void givenPendingTeacherApplicationWhenApprovedThenOnlySuperAdministratorCanReviewAndAccountBecomesAdministrator()
            throws Exception {
        BrowserSession anonymous = csrf(null);
        MvcResult submitted = mockMvc.perform(post("/api/v1/teacher-applications")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Ms.Lin\",\"password\":\"Teacher-password-2026\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long applicationId = json(submitted).get("id").asLong();

        BrowserSession regularAdminBrowser = csrf(null);
        Cookie regularAdmin = login(regularAdminBrowser, "admin2", "Admin2-password-2026");
        mockMvc.perform(get("/api/v1/admin/teacher-applications").cookie(regularAdmin))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("forbidden"));

        BrowserSession superAdminBrowser = csrf(null);
        Cookie superAdmin = login(superAdminBrowser, "young", "Admin-password-2026");
        BrowserSession superAdminSession = csrf(superAdmin);
        mockMvc.perform(get("/api/v1/admin/teacher-applications")
                        .cookie(superAdmin))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.pendingCount").value(1))
                .andExpect(jsonPath("$.items[0].id").value(applicationId))
                .andExpect(jsonPath("$.items[0].username").value("Ms.Lin"));

        mockMvc.perform(get("/api/v1/admin/teacher-applications").param("status", "bogus").cookie(superAdmin))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        mockMvc.perform(post("/api/v1/admin/teacher-applications/" + applicationId + "/approve")
                        .cookie(superAdmin)
                        .header("X-CSRF-TOKEN", superAdminSession.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationId").value(applicationId))
                .andExpect(jsonPath("$.username").value("Ms.Lin"))
                .andExpect(jsonPath("$.role").value("ADMINISTRATOR"))
                .andExpect(jsonPath("$.accountId").isNumber());

        long approvedAccountId = jdbc.queryForObject("""
                SELECT id FROM public.account WHERE username_normalized = 'ms.lin'
                """, Long.class);
        assertThat(jdbc.queryForObject("""
                SELECT role FROM public.account WHERE id = ?
                """, String.class, approvedAccountId)).isEqualTo("administrator");
        assertThat(jdbc.queryForObject("""
                SELECT status FROM public.account WHERE id = ?
                """, String.class, approvedAccountId)).isEqualTo("active");
        assertThat(jdbc.queryForObject("""
                SELECT is_super_admin FROM public.account WHERE id = ?
                """, Boolean.class, approvedAccountId)).isFalse();
        assertThat(jdbc.queryForObject("""
                SELECT approved_account_id FROM public.teacher_registration_application WHERE id = ?
                """, Long.class, applicationId)).isEqualTo(approvedAccountId);

        BrowserSession applicantBrowser = csrf(null);
        Cookie applicant = login(applicantBrowser, "Ms.Lin", "Teacher-password-2026");
        mockMvc.perform(get("/api/v1/session").cookie(applicant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("ADMINISTRATOR"))
                .andExpect(jsonPath("$.superAdmin").value(false));
        mockMvc.perform(get("/api/v1/admin/learners").cookie(applicant))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/teacher-applications").cookie(applicant))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/admin/teacher-applications/" + applicationId + "/approve")
                        .cookie(superAdmin)
                        .header("X-CSRF-TOKEN", superAdminSession.csrfToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict"));
    }

    @Test
    void givenTeacherApplicationWhenRejectedThenNoAccountCanReapplyAndDecisionIsFinal() throws Exception {
        BrowserSession anonymous = csrf(null);
        MvcResult submitted = mockMvc.perform(post("/api/v1/teacher-applications")
                        .cookie(anonymous.cookie())
                        .header("X-CSRF-TOKEN", anonymous.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Mr.Wu\",\"password\":\"Teacher-wu-password\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long applicationId = json(submitted).get("id").asLong();

        BrowserSession superAdminBrowser = csrf(null);
        Cookie superAdmin = login(superAdminBrowser, "young", "Admin-password-2026");
        BrowserSession superAdminSession = csrf(superAdmin);

        mockMvc.perform(post("/api/v1/admin/teacher-applications/" + applicationId + "/reject")
                        .cookie(superAdmin)
                        .header("X-CSRF-TOKEN", superAdminSession.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("validation_failed"));

        mockMvc.perform(post("/api/v1/admin/teacher-applications/" + applicationId + "/reject")
                        .cookie(superAdmin)
                        .header("X-CSRF-TOKEN", superAdminSession.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"请补充真实姓名\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("请补充真实姓名"));

        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM public.account WHERE username_normalized = 'mr.wu'
                """, Long.class)).isZero();
        BrowserSession rejectedLogin = csrf(null);
        mockMvc.perform(post("/api/v1/sessions")
                        .cookie(rejectedLogin.cookie())
                        .header("X-CSRF-TOKEN", rejectedLogin.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Mr.Wu\",\"password\":\"Teacher-wu-password\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/admin/teacher-applications/" + applicationId + "/approve")
                        .cookie(superAdmin)
                        .header("X-CSRF-TOKEN", superAdminSession.csrfToken()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("state_conflict"));

        BrowserSession reapply = csrf(null);
        mockMvc.perform(post("/api/v1/teacher-applications")
                        .cookie(reapply.cookie())
                        .header("X-CSRF-TOKEN", reapply.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Mr.Wu\",\"password\":\"Teacher-wu-password-2\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    private BrowserSession csrf(Cookie existingCookie) throws Exception {
        var request = get("/api/v1/csrf");
        if (existingCookie != null) {
            request.cookie(existingCookie);
        }
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN"))
                .andReturn();
        Cookie cookie = existingCookie == null ? requireCookie(result) : existingCookie;
        return new BrowserSession(cookie, json(result).get("token").asString());
    }

    private Cookie login(BrowserSession browser, String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/sessions")
                        .cookie(browser.cookie())
                        .header("X-CSRF-TOKEN", browser.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return requireCookie(result);
    }

    private Cookie requireCookie(MvcResult result) {
        Cookie cookie = result.getResponse().getCookie("TUTOR_SESSION");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getPath()).isEqualTo("/");
        return cookie;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String jsonTextWithoutTraceId(String body) throws Exception {
        JsonNode node = objectMapper.readTree(body);
        ((tools.jackson.databind.node.ObjectNode) node).remove("traceId");
        return node.toString();
    }

    private void insertAccount(
            long learnerId,
            String username,
            String role,
            String status,
            String password) {
        String passwordHash = password == null ? null : passwords.encode(password);
        jdbc.update("""
                INSERT INTO public.account
                    (learner_id, username, username_normalized, password_hash, status, role, activated_at)
                VALUES (?, ?, lower(?), ?, ?, ?, CASE WHEN ? = 'active' THEN now() ELSE NULL END)
                """, learnerId, username, username, passwordHash, status, role, status);
    }

    private void setActivePassword(long learnerId, String password) {
        jdbc.update("""
                UPDATE public.account
                SET password_hash = ?, status = 'active', activated_at = now()
                WHERE learner_id = ?
                """, passwords.encode(password), learnerId);
    }

    private long accountId(String normalizedUsername) {
        return jdbc.queryForObject(
                "SELECT id FROM public.account WHERE username_normalized = ?",
                Long.class,
                normalizedUsername);
    }

    private record BrowserSession(Cookie cookie, String csrfToken) {
    }
}
