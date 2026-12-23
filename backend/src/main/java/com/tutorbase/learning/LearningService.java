package com.tutorbase.learning;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.tutorbase.administration.courseware.CoursewareScope;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class LearningService implements StudyProgressQuery {

    private final JdbcClient jdbc;
    private final CoursewareScope coursewareScope;
    private final com.tutorbase.courseware.snapshot.CoursewareSnapshotResolver snapshots;

    LearningService(JdbcClient jdbc, CoursewareScope coursewareScope,
            com.tutorbase.courseware.snapshot.CoursewareSnapshotResolver snapshots) {
        this.jdbc = jdbc;
        this.coursewareScope = coursewareScope;
        this.snapshots = snapshots;
    }

    @Transactional(readOnly = true)
    ArticleStudyState learnerState(long learnerId, long articleId) {
        requireContentGrant(learnerId, articleId);
        return combine(articleId, findAnswerKeys(articleId), findSubmissions(articleId, learnerId), false);
    }

    @Transactional(readOnly = true)
    ArticleStudyState administratorState(long administratorAccountId, long learnerId, long articleId) {
        requireVisible(administratorAccountId, articleId);
        requireLearnerExists(learnerId);
        return combine(articleId, findAnswerKeys(articleId), findSubmissions(articleId, learnerId), true);
    }

    @Transactional(readOnly = true)
    List<AnswerKey> answerKeys(long administratorAccountId, long articleId) {
        requireVisible(administratorAccountId, articleId);
        return findAnswerKeys(articleId);
    }

    @Transactional(readOnly = true)
    List<Long> answerKeyArticleIds(long administratorAccountId) {
        return answerKeyCounts(administratorAccountId).stream()
                .filter(item -> item.answerCount() > 0)
                .map(AnswerKeyCount::articleId)
                .toList();
    }

    /** 以当前正文的题号为准。没有托管正文的旧课件仅统计可见的非空答案。 */
    @Transactional(readOnly = true)
    List<AnswerKeyCount> answerKeyCounts(long administratorAccountId) {
        Map<Long, Set<String>> slots = snapshots.publishedQuestionIds(administratorAccountId);
        Map<Long, Integer> counts = new TreeMap<>();
        slots.keySet().forEach(id -> counts.put(id, 0));
        jdbc.sql("""
                SELECT answer.blog_id, answer.question_id, answer.answer_text
                FROM public.article_answer_keys AS answer
                WHERE %s
                """.formatted(coursewareScope.visibleArticlePredicate("answer.blog_id")))
                .param("administratorAccountId", administratorAccountId)
                .query(row -> {
                    long id = row.getLong("blog_id");
                    Set<String> ids = slots.get(id);
                    boolean current = ids == null || ids.contains(row.getString("question_id"));
                    String text = row.getString("answer_text");
                    counts.merge(id, current && !text.isBlank() ? 1 : 0, Integer::sum);
                });
        return counts.entrySet().stream()
                .map(entry -> new AnswerKeyCount(entry.getKey(), entry.getValue(),
                        slots.containsKey(entry.getKey()) ? slots.get(entry.getKey()).size() : null))
                .toList();
    }

    // 与 combine 一致：有答案未提交、提交但无答案、两者都有的题号各计一次。
    // 先限定学员与授权范围再合并，避免其他学员的同题提交影响统计。
    private static final String QUESTION_PROGRESS = """
            WITH granted AS (
                SELECT DISTINCT unnest(permissions)::bigint AS blog_id
                FROM public.student WHERE id = :learnerId
            ), questions AS (
                SELECT blog_id, question_id, submission.review_status,
                       coalesce(answer.teacher_account_id, submission.teacher_account_id) AS teacher_account_id
                FROM (
                    SELECT blog_id, question_id, teacher_account_id
                    FROM public.article_answer_keys JOIN granted USING (blog_id)
                ) AS answer
                FULL JOIN (
                    SELECT blog_id, question_id, teacher_account_id, review_status
                    FROM public.article_question_submissions JOIN granted USING (blog_id)
                    WHERE student_id = :learnerId
                ) AS submission USING (blog_id, question_id)
            )
            """;

    private static final String ARTICLE_PROGRESS = QUESTION_PROGRESS + """
            SELECT questions.blog_id,
                   count(*) AS total_questions,
                   count(review_status) AS submitted_questions,
                   count(*) FILTER (WHERE review_status = 'pending') AS pending_reviews
            FROM questions
            WHERE %s
            GROUP BY questions.blog_id
            ORDER BY questions.blog_id
            """;

    @Transactional(readOnly = true)
    List<ArticleProgress> learnerProgress(long learnerId) {
        return jdbc.sql(ARTICLE_PROGRESS.formatted("TRUE"))
                .param("learnerId", learnerId)
                .query(ArticleProgress::map).list();
    }

    @Transactional(readOnly = true)
    List<ArticleProgress> administratorProgress(long administratorAccountId, long learnerId) {
        requireLearnerExists(learnerId);
        return jdbc.sql(ARTICLE_PROGRESS.formatted(coursewareScope.visibleArticlePredicate("questions.blog_id")))
                .param("learnerId", learnerId)
                .param("administratorAccountId", administratorAccountId)
                .query(ArticleProgress::map).list();
    }

    @Override
    @Transactional(readOnly = true)
    public List<SubjectProgress> subjectProgress(long administratorAccountId, long learnerId) {
        return jdbc.sql(QUESTION_PROGRESS + """
                SELECT catalog.subject,
                       count(*) AS total_questions,
                       count(questions.review_status) AS submitted_questions,
                       count(*) FILTER (WHERE questions.review_status = 'pending') AS pending_reviews
                FROM questions
                JOIN LATERAL (
                    SELECT subject
                    FROM public.courseware_catalog
                    WHERE article_id = questions.blog_id
                      AND (questions.teacher_account_id IS NULL OR teacher_account_id = questions.teacher_account_id)
                    UNION
                    SELECT article.subject
                    FROM public.course_release_head AS head
                    JOIN public.course_article AS article
                      ON article.teacher_account_id = head.teacher_account_id
                     AND article.release_id = head.release_id
                    WHERE head.teacher_account_id = questions.teacher_account_id
                      AND coalesce(article.legacy_article_id, article.article_id) = questions.blog_id
                ) AS catalog ON true
                WHERE %s
                GROUP BY catalog.subject
                ORDER BY catalog.subject
                """.formatted(coursewareScope.visibleArticlePredicate("questions.blog_id")))
                .param("administratorAccountId", administratorAccountId)
                .param("learnerId", learnerId)
                .query((row, index) -> new SubjectProgress(row.getString("subject"),
                        row.getLong("total_questions"), row.getLong("submitted_questions"),
                        row.getLong("pending_reviews")))
                .list();
    }

    @Transactional
    List<AnswerKey> replaceAnswerKeys(long administratorAccountId, long articleId, List<AnswerKeyInput> inputs) {
        requireVisible(administratorAccountId, articleId);
        jdbc.sql("DELETE FROM public.article_answer_keys WHERE blog_id = :articleId")
                .param("articleId", articleId)
                .update();
        for (AnswerKeyInput input : inputs) {
            jdbc.sql("""
                    INSERT INTO public.article_answer_keys
                        (blog_id, question_id, answer_text, auto_grade, teacher_account_id)
                    VALUES (:articleId, :questionId, :answerText, :autoGrade, :teacherId)
                    ON CONFLICT (blog_id, question_id) DO UPDATE
                        SET answer_text = EXCLUDED.answer_text,
                            auto_grade = EXCLUDED.auto_grade,
                            teacher_account_id = EXCLUDED.teacher_account_id
                    """)
                    .param("articleId", articleId)
                    .param("questionId", input.questionId())
                    .param("answerText", input.answerText())
                    .param("autoGrade", input.autoGrade())
                    .param("teacherId", administratorAccountId)
                    .update();
        }
        return findAnswerKeys(articleId);
    }

    @Transactional
    Submission submit(long learnerId, long articleId, String questionId, String answerText) {
        requireContentGrant(learnerId, articleId);
        String currentState = jdbc.sql("""
                SELECT review_status
                FROM public.article_question_submissions
                WHERE blog_id = :articleId AND student_id = :learnerId AND question_id = :questionId
                FOR UPDATE
                """)
                .param("articleId", articleId)
                .param("learnerId", learnerId)
                .param("questionId", questionId)
                .query(String.class)
                .optional()
                .orElse(null);
        if ("reviewed".equals(currentState)) {
            throw new LearningFailures.SubmissionAlreadyReviewed();
        }

        AnswerKey key = findAnswerKey(articleId, questionId);
        boolean autoGrade = key != null && key.autoGrade() && !key.answerText().isBlank();
        String reviewStatus = autoGrade ? "reviewed" : "pending";
        String reviewResult = autoGrade ? AnswerGradingPolicy.grade(answerText, key.answerText()) : null;
        CoursewareSnapshot snapshot = snapshotOf(articleId, questionId);

        Submission submission = jdbc.sql("""
                INSERT INTO public.article_question_submissions
                    (blog_id, student_id, question_id, answer_text,
                     review_status, review_result, submitted_at, reviewed_at,
                     teacher_account_id, release_id, stem_snapshot, answer_snapshot)
                VALUES (:articleId, :learnerId, :questionId, :answerText,
                        :reviewStatus, :reviewResult, now(),
                        CASE WHEN :reviewStatus = 'reviewed' THEN now() ELSE NULL END,
                        :teacherAccountId, :releaseId, :stemSnapshot, :answerSnapshot)
                ON CONFLICT (blog_id, student_id, question_id) DO UPDATE
                    SET answer_text = EXCLUDED.answer_text,
                        review_status = EXCLUDED.review_status,
                        review_result = EXCLUDED.review_result,
                        submitted_at = EXCLUDED.submitted_at,
                        reviewed_at = EXCLUDED.reviewed_at,
                        teacher_account_id = COALESCE(EXCLUDED.teacher_account_id,
                            article_question_submissions.teacher_account_id),
                        release_id = COALESCE(EXCLUDED.release_id,
                            article_question_submissions.release_id),
                        stem_snapshot = COALESCE(EXCLUDED.stem_snapshot,
                            article_question_submissions.stem_snapshot),
                        answer_snapshot = COALESCE(EXCLUDED.answer_snapshot,
                            article_question_submissions.answer_snapshot)
                RETURNING id, blog_id, student_id, question_id, answer_text,
                          review_status, review_result, submitted_at, reviewed_at
                """)
                .param("articleId", articleId)
                .param("learnerId", learnerId)
                .param("questionId", questionId)
                .param("answerText", answerText)
                .param("reviewStatus", reviewStatus)
                .param("reviewResult", reviewResult)
                .param("teacherAccountId", snapshot.teacherAccountId())
                .param("releaseId", snapshot.releaseId())
                .param("stemSnapshot", blankToNull(snapshot.stem()))
                .param("answerSnapshot", blankToNull(key == null ? null : key.answerText()))
                .query(Submission::map)
                .single();

        if ("wrong".equals(reviewResult)) {
            collectAutomaticWrongQuestion(learnerId, articleId, questionId, answerText, key.answerText());
        }
        return submission;
    }

    @Transactional
    Submission review(long administratorAccountId, long learnerId, long articleId, String questionId,
                      String reviewResult) {
        requireVisible(administratorAccountId, articleId);
        Submission existing = jdbc.sql("""
                SELECT id, blog_id, student_id, question_id, answer_text,
                       review_status, review_result, submitted_at, reviewed_at
                FROM public.article_question_submissions
                WHERE blog_id = :articleId AND student_id = :learnerId AND question_id = :questionId
                FOR UPDATE
                """)
                .param("articleId", articleId)
                .param("learnerId", learnerId)
                .param("questionId", questionId)
                .query(Submission::map)
                .optional()
                .orElseThrow(LearningFailures.SubmissionNotFound::new);

        Submission reviewed = jdbc.sql("""
                UPDATE public.article_question_submissions
                SET review_status = 'reviewed', review_result = :reviewResult, reviewed_at = now()
                WHERE id = :submissionId
                RETURNING id, blog_id, student_id, question_id, answer_text,
                          review_status, review_result, submitted_at, reviewed_at
                """)
                .param("reviewResult", reviewResult)
                .param("submissionId", existing.id())
                .query(Submission::map)
                .single();

        // 同一份提交重复点「错误」不应反复累加错题次数；只有状态真正翻转时才收录
        boolean firstWrongReview = "wrong".equals(reviewResult)
                && (!"reviewed".equals(existing.reviewStatus()) || !"wrong".equals(existing.reviewResult()));
        if (firstWrongReview) {
            AnswerKey key = findAnswerKey(articleId, questionId);
            collectAutomaticWrongQuestion(learnerId, articleId, questionId, existing.answerText(),
                    key == null ? "" : key.answerText());
        } else if (!"wrong".equals(reviewResult)) {
            // 教师把错题改判为 correct/partial 后，自动收录的错题不应继续留在错题本；
            // 手动条目代表学员主动收藏，保留不动。
            removeAutomaticWrongQuestion(learnerId, articleId, questionId);
        }
        return reviewed;
    }

    private void removeAutomaticWrongQuestion(long learnerId, long articleId, String questionId) {
        jdbc.sql("""
                UPDATE public.wrong_questions
                SET removed = true
                WHERE student_id = :learnerId
                  AND source_blog_id = :articleId
                  AND source_question_id = :questionId
                  AND is_manual = false
                  AND NOT removed
                """)
                .param("learnerId", learnerId)
                .param("articleId", articleId)
                .param("questionId", questionId)
                .update();
    }

    private void requireVisible(long administratorAccountId, long articleId) {
        if (!coursewareScope.isVisible(administratorAccountId, articleId)) {
            throw new LearningFailures.CoursewareNotClaimed();
        }
    }

    private void requireContentGrant(long learnerId, long articleId) {
        // 特殊测试学员拥有全部课件权限，不需要显式授权行。
        boolean granted = jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM public.student
                    WHERE id = :learnerId
                      AND (
                          is_special_test
                          OR CAST(:articleId AS bigint) = ANY (permissions::bigint[])
                      )
                )
                """)
                .param("learnerId", learnerId)
                .param("articleId", articleId)
                .query(Boolean.class)
                .single();
        if (!granted) {
            throw new LearningFailures.ContentAccessDenied();
        }
    }

    private void requireLearnerExists(long learnerId) {
        boolean exists = jdbc.sql("SELECT EXISTS (SELECT 1 FROM public.student WHERE id = :learnerId)")
                .param("learnerId", learnerId)
                .query(Boolean.class)
                .single();
        if (!exists) {
            throw new LearningFailures.SubmissionNotFound();
        }
    }

    private List<AnswerKey> findAnswerKeys(long articleId) {
        return jdbc.sql("""
                SELECT question_id, answer_text, auto_grade, updated_at
                FROM public.article_answer_keys
                WHERE blog_id = :articleId
                ORDER BY question_id
                """)
                .param("articleId", articleId)
                .query(AnswerKey::map)
                .list();
    }

    private AnswerKey findAnswerKey(long articleId, String questionId) {
        return jdbc.sql("""
                SELECT question_id, answer_text, auto_grade, updated_at
                FROM public.article_answer_keys
                WHERE blog_id = :articleId AND question_id = :questionId
                """)
                .param("articleId", articleId)
                .param("questionId", questionId)
                .query(AnswerKey::map)
                .optional()
                .orElse(null);
    }

    private List<Submission> findSubmissions(long articleId, long learnerId) {
        return jdbc.sql("""
                SELECT id, blog_id, student_id, question_id, answer_text,
                       review_status, review_result, submitted_at, reviewed_at
                FROM public.article_question_submissions
                WHERE blog_id = :articleId AND student_id = :learnerId
                ORDER BY question_id
                """)
                .param("articleId", articleId)
                .param("learnerId", learnerId)
                .query(Submission::map)
                .list();
    }

    private ArticleStudyState combine(long articleId, List<AnswerKey> keys, List<Submission> submissions,
                                      boolean revealAllAnswers) {
        Map<String, QuestionState> states = new LinkedHashMap<>();
        for (AnswerKey key : keys) {
            states.put(key.questionId(), new QuestionState(
                    key.questionId(), revealAllAnswers ? key.answerText() : null,
                    revealAllAnswers ? key.autoGrade() : null, null));
        }
        for (Submission submission : submissions) {
            AnswerKey key = keys.stream()
                    .filter(candidate -> candidate.questionId().equals(submission.questionId()))
                    .findFirst().orElse(null);
            boolean reveal = revealAllAnswers || "reviewed".equals(submission.reviewStatus());
            states.put(submission.questionId(), new QuestionState(
                    submission.questionId(), reveal && key != null ? key.answerText() : null,
                    revealAllAnswers && key != null ? key.autoGrade() : null, submission));
        }
        return new ArticleStudyState(articleId, List.copyOf(states.values()));
    }

    private void collectAutomaticWrongQuestion(long learnerId, long articleId, String questionId,
                                               String myAnswer, String correctAnswer) {
        CoursewareSnapshot snapshot = snapshotOf(articleId, questionId);
        jdbc.sql("""
                INSERT INTO public.wrong_questions
                    (student_id, source_blog_id, source_question_id, my_answer,
                     correct_answer, is_manual, removed, wrong_count,
                     teacher_account_id, release_id, stem_snapshot, subject)
                VALUES (:learnerId, :articleId, :questionId, :myAnswer,
                        :correctAnswer, false, false, 1,
                        :teacherAccountId, :releaseId, :stemSnapshot, :subject)
                ON CONFLICT (student_id, source_blog_id, source_question_id) DO UPDATE
                    SET my_answer = wrong_questions.my_answer,
                        correct_answer = EXCLUDED.correct_answer,
                        is_manual = false,
                        removed = false,
                        wrong_count = wrong_questions.wrong_count + 1,
                        teacher_account_id = COALESCE(EXCLUDED.teacher_account_id,
                            wrong_questions.teacher_account_id),
                        release_id = COALESCE(EXCLUDED.release_id, wrong_questions.release_id),
                        stem_snapshot = COALESCE(EXCLUDED.stem_snapshot, wrong_questions.stem_snapshot),
                        subject = COALESCE(EXCLUDED.subject, wrong_questions.subject)
                """)
                .param("learnerId", learnerId)
                .param("articleId", articleId)
                .param("questionId", questionId)
                .param("myAnswer", myAnswer)
                .param("correctAnswer", correctAnswer)
                .param("teacherAccountId", snapshot.teacherAccountId())
                .param("releaseId", snapshot.releaseId())
                .param("stemSnapshot", blankToNull(snapshot.stem()))
                .param("subject", blankToNull(snapshot.subject()))
                .update();
    }

    /** 作答/错题写入时的课件快照；解析不到返回空快照（各字段为 null），不阻塞业务。 */
    private CoursewareSnapshot snapshotOf(long articleId, String questionId) {
        return snapshots.resolve(articleId)
                .map(resolved -> new CoursewareSnapshot(
                        resolved.teacherAccountId(),
                        resolved.releaseId(),
                        resolved.subject(),
                        com.tutorbase.courseware.snapshot.CoursewareStemExtractor.extract(
                                resolved.markdown(), questionId)))
                .orElse(new CoursewareSnapshot(null, null, null, ""));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private record CoursewareSnapshot(Long teacherAccountId, Long releaseId, String subject, String stem) {
    }

    record AnswerKeyInput(String questionId, String answerText, boolean autoGrade) {
    }

    record AnswerKey(String questionId, String answerText, boolean autoGrade, Instant updatedAt) {
        static AnswerKey map(ResultSet row, int rowNumber) throws SQLException {
            return new AnswerKey(row.getString("question_id"), row.getString("answer_text"),
                    row.getBoolean("auto_grade"), row.getTimestamp("updated_at").toInstant());
        }
    }

    record Submission(long id, long articleId, long learnerId, String questionId, String answerText,
                      String reviewStatus, String reviewResult, Instant submittedAt, Instant reviewedAt) {
        static Submission map(ResultSet row, int rowNumber) throws SQLException {
            var reviewedAt = row.getTimestamp("reviewed_at");
            return new Submission(row.getLong("id"), row.getLong("blog_id"), row.getLong("student_id"),
                    row.getString("question_id"), row.getString("answer_text"),
                    row.getString("review_status"), row.getString("review_result"),
                    row.getTimestamp("submitted_at").toInstant(),
                    reviewedAt == null ? null : reviewedAt.toInstant());
        }
    }

    record QuestionState(String questionId, String answerText, Boolean autoGrade, Submission submission) {
    }

    record ArticleStudyState(long articleId, List<QuestionState> questions) {
    }

    record ArticleProgress(long articleId, int totalQuestions, int submittedQuestions, int pendingReviews) {
        static ArticleProgress map(ResultSet row, int rowNumber) throws SQLException {
            return new ArticleProgress(row.getLong("blog_id"), row.getInt("total_questions"),
                    row.getInt("submitted_questions"), row.getInt("pending_reviews"));
        }
    }

    record AnswerKeyCount(long articleId, int answerCount, Integer questionCount) {
    }
}
