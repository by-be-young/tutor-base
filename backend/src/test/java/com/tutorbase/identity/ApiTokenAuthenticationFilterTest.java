package com.tutorbase.identity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ApiTokenAuthenticationFilterTest {

    @Test
    void tokenMayAccessCoursewareUploadAndAnswerKeyEndpoints() {
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/workspace/manifest"))
                .isTrue();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/workspace/files"))
                .isTrue();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/workspace/push"))
                .isTrue();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/articles"))
                .isTrue();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/articles/1003"))
                .isTrue();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/articles/1003/move"))
                .isTrue();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/media"))
                .isTrue();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/folders"))
                .isTrue();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/overview"))
                .isTrue();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/releases"))
                .isTrue();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/import"))
                .isTrue();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/articles/1003/answer-keys"))
                .isTrue();
    }

    @Test
    void tokenCannotReachLearnersTokensSharesOrMaintenanceEndpoints() {
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/learners")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/learners/5/password")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/api-tokens")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/api-tokens/7")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/shares")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/copies")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/resources/tree")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/notifications")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/courseware/maintenance/usage")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/articles/1003/study-state")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/articles/answer-key-counts")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/admin/teacher-applications")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/password")).isFalse();
        assertThat(ApiTokenAuthenticationFilter.isAllowedPath("/api/v1/courseware/manifests")).isFalse();
    }
}