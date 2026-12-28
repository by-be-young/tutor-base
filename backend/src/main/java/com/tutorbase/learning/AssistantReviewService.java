package com.tutorbase.learning;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

import com.tutorbase.administration.courseware.CoursewareScope;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 助教的作答与批阅端口：把 learning 模块的待批阅列表、人工批阅和参考答案读写
 * 暴露给 {@code com.tutorbase.assistant}，所有 SQL 仍留在 learning 模块内部。
 *
 * <p>所有操作都限定在调用老师“我的课件”范围内（{@link CoursewareScope}）。
 */
@Service
public class AssistantReviewService {

    private final JdbcClient jdbc;
    private final CoursewareScope coursewareScope;
    private final LearningService learning;

    AssistantReviewService(JdbcClient jdbc, CoursewareScope coursewareScope, LearningService learning) {
        this.jdbc = jdbc;
        this.coursewareScope = coursewareScope;
        this.learning = learning;
    }

    /** 待批阅作答（按提交时间从早到晚），最多返回 {@code limit} 条。 */
    @Transactional(readOnly = true)
    public List<PendingReview> pendingReviews(long teacherAccountId, Long learnerId, int limit) {
        String learnerFilter = learnerId == null ? "" : " AND submission.student_id = :learnerId\n";
        String sql = """
                SELECT submission.id AS submission_id,
                       submission.blog_id,
                       submission.student_id,
                       submission.question_id,
                       submission.answer_text,
                       submission.submitted_at,
                       COALESCE(submission.stem_snapshot, '') AS stem,
                       COALESCE(NULLIF(submission.answer_snapshot, ''), answer_key.answer_text, '') AS reference_answer,
                       learner.username,
                       COALESCE(
                           (
                               SELECT article.title
                               FROM public.course_release_head AS head
                               JOIN public.course_article AS article
                                 ON article.release_id = head.release_id
                                AND article.teacher_account_id = head.teacher_account_id
                               WHERE head.teacher_account_id = :administratorAccountId
                                 AND coalesce(article.legacy_article_id, article.article_id) = submission.blog_id
                               LIMIT 1
                           ),
                           (SELECT catalog.title FROM public.courseware_catalog AS catalog
                             WHERE catalog.article_id = submission.blog_id),
                           '课件 ' || submission.blog_id
                       ) AS article_title
                FROM public.article_question_submissions AS submission
                JOIN public.student AS learner ON learner.id = submission.student_id
                LEFT JOIN public.article_answer_keys AS answer_key
                  ON answer_key.blog_id = submission.blog_id
                 AND answer_key.question_id = submission.question_id
                WHERE submission.review_status = 'pending'
                  AND %s
                %s
                ORDER BY submission.submitted_at ASC, submission.id ASC
                LIMIT :limit
                """.formatted(coursewareScope.visibleArticlePredicate("submission.blog_id"), learnerFilter);
        var statement = jdbc.sql(sql)
                .param("administratorAccountId", teacherAccountId)
                .param("limit", Math.max(1, limit));
        if (learnerId != null) {
            statement = statement.param("learnerId", learnerId);
        }
        return statement.query(AssistantReviewService::mapPending).list();
    }

    /** 当前老师可见的待批阅总数（可按学员过滤）。 */
    @Transactional(readOnly = true)
    public int pendingReviewCount(long teacherAccountId, Long learnerId) {
        String learnerFilter = learnerId == null ? "" : " AND submission.student_id = :learnerId\n";
        String sql = """
                SELECT count(*)
                FROM public.article_question_submissions AS submission
                WHERE submission.review_status = 'pending'
                  AND %s
                %s
                """.formatted(coursewareScope.visibleArticlePredicate("submission.blog_id"), learnerFilter);
        var statement = jdbc.sql(sql).param("administratorAccountId", teacherAccountId);
        if (learnerId != null) {
            statement = statement.param("learnerId", learnerId);
        }
        return statement.query(Integer.class).single();
    }

    /** 读取某篇课件的参考答案。 */
    @Transactional(readOnly = true)
    public List<AnswerKeyView> answerKeys(long teacherAccountId, long articleId) {
        return learning.answerKeys(teacherAccountId, articleId).stream().map(AnswerKeyView::from).toList();
    }

    /** 整组替换某篇课件的参考答案（沿用 learning 模块的授权与事务）。 */
    @Transactional
    public List<AnswerKeyView> replaceAnswerKeys(long teacherAccountId, long articleId, List<AnswerKeyInput> inputs) {
        List<LearningService.AnswerKeyInput> commands = inputs.stream()
                .map(input -> new LearningService.AnswerKeyInput(input.questionId(), input.answerText(), input.autoGrade()))
                .toList();
        return learning.replaceAnswerKeys(teacherAccountId, articleId, commands).stream()
                .map(AnswerKeyView::from)
                .toList();
    }

    /** 写入一次人工批阅（AI 建议被采纳时使用，与教师在批阅页点选同一套状态转换与错题收集）。 */
    @Transactional
    public void applyReview(long teacherAccountId, long learnerId, long articleId, String questionId, String result) {
        learning.review(teacherAccountId, learnerId, articleId, questionId, result);
    }

    private static PendingReview mapPending(ResultSet row, int rowNumber) throws SQLException {
        OffsetDateTime submittedAt = row.getObject("submitted_at", OffsetDateTime.class);
        return new PendingReview(
                row.getLong("submission_id"),
                row.getLong("student_id"),
                row.getString("username"),
                row.getLong("blog_id"),
                row.getString("article_title"),
                row.getString("question_id"),
                row.getString("stem"),
                row.getString("reference_answer"),
                row.getString("answer_text"),
                submittedAt == null ? null : submittedAt.toInstant());
    }

    /** 待批阅作答。 */
    public record PendingReview(
            long submissionId,
            long learnerId,
            String learnerUsername,
            long articleId,
            String articleTitle,
            String questionId,
            String stem,
            String referenceAnswer,
            String learnerAnswer,
            Instant submittedAt) {
    }

    /** 参考答案视图。 */
    public record AnswerKeyView(String questionId, String answerText, boolean autoGrade, Instant updatedAt) {
        static AnswerKeyView from(LearningService.AnswerKey key) {
            return new AnswerKeyView(key.questionId(), key.answerText(), key.autoGrade(), key.updatedAt());
        }
    }

    /** 参考答案写入项。 */
    public record AnswerKeyInput(String questionId, String answerText, boolean autoGrade) {
    }
}