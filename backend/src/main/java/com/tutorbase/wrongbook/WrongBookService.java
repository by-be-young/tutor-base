package com.tutorbase.wrongbook;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class WrongBookService {

    private final JdbcClient jdbc;

    WrongBookService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    List<Entry> list(long learnerId) {
        List<Entry> entries = jdbc.sql("""
                SELECT wrong.id, wrong.student_id, wrong.correct_answer, wrong.my_answer,
                       wrong.wrong_reason, wrong.tags, wrong.note, wrong.source_blog_id,
                       wrong.source_question_id, wrong.is_manual, wrong.mastered,
                       wrong.removed, wrong.wrong_count, wrong.created_at, wrong.updated_at,
                       wrong.stem_snapshot, wrong.subject,
                       CASE WHEN EXISTS (
                           SELECT 1 FROM public.article_question_submissions submission
                           WHERE submission.student_id = wrong.student_id
                             AND submission.blog_id = wrong.source_blog_id
                             AND submission.question_id = wrong.source_question_id
                             AND submission.review_status = 'reviewed'
                       ) THEN COALESCE(NULLIF(wrong.correct_answer, ''), answer.answer_text, '')
                       ELSE '' END AS resolved_correct_answer
                FROM public.wrong_questions AS wrong
                LEFT JOIN public.article_answer_keys AS answer
                  ON answer.blog_id = wrong.source_blog_id
                 AND answer.question_id = wrong.source_question_id
                WHERE wrong.student_id = :learnerId AND NOT wrong.removed
                ORDER BY wrong.updated_at DESC, wrong.id DESC
                """)
                .param("learnerId", learnerId)
                .query(Entry::map)
                .list();

        Map<Long, List<Attempt>> attemptsByEntry = loadAttempts(learnerId);
        return entries.stream()
                .map(entry -> entry.withAttempts(attemptsByEntry.getOrDefault(entry.id(), List.of())))
                .toList();
    }

    @Transactional
    Entry collectManual(long learnerId, long articleId, String questionId, String myAnswer) {
        Entry existing = findBySourceForUpdate(learnerId, articleId, questionId);
        if (existing != null && !existing.removed()) {
            throw new AlreadyCollected();
        }

        long id;
        if (existing == null) {
            id = jdbc.sql("""
                    INSERT INTO public.wrong_questions
                        (student_id, source_blog_id, source_question_id, my_answer,
                         correct_answer, is_manual, removed, wrong_count)
                    VALUES (:learnerId, :articleId, :questionId, :myAnswer,
                            '', true, false, 1)
                    RETURNING id
                    """)
                    .param("learnerId", learnerId)
                    .param("articleId", articleId)
                    .param("questionId", questionId)
                    .param("myAnswer", myAnswer)
                    .query(Long.class)
                    .single();
        } else {
            id = existing.id();
            jdbc.sql("""
                    UPDATE public.wrong_questions
                    SET removed = false, my_answer = :myAnswer, is_manual = true,
                        mastered = false,
                        wrong_count = wrong_count + 1
                    WHERE id = :id AND student_id = :learnerId
                    """)
                    .param("myAnswer", myAnswer)
                    .param("id", id)
                    .param("learnerId", learnerId)
                    .update();
        }
        return withAttempts(findOwned(learnerId, id));
    }

    @Transactional
    Entry update(long learnerId, long id, EntryPatch patch) {
        Entry existing = findOwnedForUpdate(learnerId, id);
        jdbc.sql("""
                UPDATE public.wrong_questions
                SET my_answer = :myAnswer,
                    wrong_reason = :wrongReason,
                    tags = :tags,
                    note = :note,
                    mastered = :mastered
                WHERE id = :id AND student_id = :learnerId
                """)
                .param("myAnswer", patch.myAnswer() == null ? existing.myAnswer() : patch.myAnswer())
                .param("wrongReason", patch.wrongReason() == null ? existing.wrongReason() : patch.wrongReason())
                .param("tags", patch.tags() == null ? existing.tags().toArray(String[]::new) : patch.tags().toArray(String[]::new))
                .param("note", patch.note() == null ? existing.note() : patch.note())
                .param("mastered", patch.mastered() == null ? existing.mastered() : patch.mastered())
                .param("id", id)
                .param("learnerId", learnerId)
                .update();
        return withAttempts(findOwned(learnerId, id));
    }

    /**
     * 记录一次错题重做。重做作答只写 attempts，不会覆盖 my_answer（首次作答）。
     * 判错时累加 wrong_count 并把已掌握退回未掌握，判对不自动改动掌握状态。
     */
    @Transactional
    Entry recordAttempt(long learnerId, long id, String answerText, String result) {
        findOwnedForUpdate(learnerId, id);
        boolean wrong = "wrong".equals(result);
        jdbc.sql("""
                INSERT INTO public.wrong_question_attempts
                    (wrong_question_id, student_id, answer_text, result, source)
                VALUES (:entryId, :learnerId, :answerText, :result, 'training')
                """)
                .param("entryId", id)
                .param("learnerId", learnerId)
                .param("answerText", answerText == null ? "" : answerText)
                .param("result", result)
                .update();
        jdbc.sql("""
                UPDATE public.wrong_questions
                SET wrong_count = wrong_count + CASE WHEN :wrong THEN 1 ELSE 0 END,
                    mastered = CASE WHEN :wrong THEN false ELSE mastered END
                WHERE id = :id AND student_id = :learnerId
                """)
                .param("wrong", wrong)
                .param("id", id)
                .param("learnerId", learnerId)
                .update();
        return withAttempts(findOwned(learnerId, id));
    }

    @Transactional
    void remove(long learnerId, long id) {
        Entry existing = findOwnedForUpdate(learnerId, id);
        if (existing.manual()) {
            jdbc.sql("DELETE FROM public.wrong_questions WHERE id = :id AND student_id = :learnerId")
                    .param("id", id).param("learnerId", learnerId).update();
        } else {
            jdbc.sql("UPDATE public.wrong_questions SET removed = true WHERE id = :id AND student_id = :learnerId")
                    .param("id", id).param("learnerId", learnerId).update();
        }
    }

    private Entry findBySourceForUpdate(long learnerId, long articleId, String questionId) {
        return jdbc.sql("""
                SELECT wrong.*, wrong.correct_answer AS resolved_correct_answer
                FROM public.wrong_questions AS wrong
                WHERE student_id = :learnerId AND source_blog_id = :articleId
                  AND source_question_id = :questionId
                FOR UPDATE
                """)
                .param("learnerId", learnerId).param("articleId", articleId).param("questionId", questionId)
                .query(Entry::map).optional().orElse(null);
    }

    private Entry findOwnedForUpdate(long learnerId, long id) {
        return jdbc.sql("""
                SELECT wrong.*, wrong.correct_answer AS resolved_correct_answer
                FROM public.wrong_questions AS wrong
                WHERE id = :id AND student_id = :learnerId
                FOR UPDATE
                """)
                .param("id", id).param("learnerId", learnerId)
                .query(Entry::map).optional().orElseThrow(EntryNotFound::new);
    }

    private Entry findOwned(long learnerId, long id) {
        return jdbc.sql("""
                SELECT wrong.*, CASE WHEN EXISTS (
                    SELECT 1 FROM public.article_question_submissions submission
                    WHERE submission.student_id = wrong.student_id
                      AND submission.blog_id = wrong.source_blog_id
                      AND submission.question_id = wrong.source_question_id
                      AND submission.review_status = 'reviewed'
                ) THEN COALESCE(NULLIF(wrong.correct_answer, ''), answer.answer_text, '')
                ELSE '' END AS resolved_correct_answer
                FROM public.wrong_questions AS wrong
                LEFT JOIN public.article_answer_keys AS answer
                  ON answer.blog_id = wrong.source_blog_id AND answer.question_id = wrong.source_question_id
                WHERE wrong.id = :id AND wrong.student_id = :learnerId
                """)
                .param("id", id).param("learnerId", learnerId)
                .query(Entry::map).optional().orElseThrow(EntryNotFound::new);
    }

    private Entry withAttempts(Entry entry) {
        List<Attempt> attempts = jdbc.sql("""
                SELECT id, wrong_question_id, answer_text, result, source, created_at
                FROM public.wrong_question_attempts
                WHERE wrong_question_id = :entryId AND student_id = :learnerId
                ORDER BY created_at DESC, id DESC
                """)
                .param("entryId", entry.id())
                .param("learnerId", entry.learnerId())
                .query(Attempt::map)
                .list();
        return entry.withAttempts(attempts);
    }

    private Map<Long, List<Attempt>> loadAttempts(long learnerId) {
        return jdbc.sql("""
                SELECT id, wrong_question_id, answer_text, result, source, created_at
                FROM public.wrong_question_attempts
                WHERE student_id = :learnerId
                ORDER BY created_at DESC, id DESC
                """)
                .param("learnerId", learnerId)
                .query(Attempt::map)
                .list()
                .stream()
                .collect(java.util.stream.Collectors.groupingBy(Attempt::wrongQuestionId,
                        java.util.LinkedHashMap::new, java.util.stream.Collectors.toList()));
    }

    record EntryPatch(String myAnswer, String wrongReason, List<String> tags, String note, Boolean mastered) {
    }

    record Attempt(long id, long wrongQuestionId, String answerText, String result, String source,
                   Instant createdAt) {
        static Attempt map(ResultSet row, int rowNumber) throws SQLException {
            return new Attempt(row.getLong("id"), row.getLong("wrong_question_id"),
                    row.getString("answer_text"), row.getString("result"), row.getString("source"),
                    row.getTimestamp("created_at").toInstant());
        }
    }

    record Entry(long id, long learnerId, String correctAnswer, String myAnswer, String wrongReason,
                 List<String> tags, String note, Long sourceArticleId, String sourceQuestionId,
                 boolean manual, boolean mastered, boolean removed, int wrongCount,
                 Instant createdAt, Instant updatedAt, String stemSnapshot, String subject,
                 List<Attempt> attempts, int attemptCount) {
        static Entry map(ResultSet row, int rowNumber) throws SQLException {
            long sourceArticleIdValue = row.getLong("source_blog_id");
            Long sourceArticleId = row.wasNull() ? null : sourceArticleIdValue;
            return new Entry(row.getLong("id"), row.getLong("student_id"),
                    row.getString("resolved_correct_answer"), row.getString("my_answer"),
                    row.getString("wrong_reason"), List.of((String[]) row.getArray("tags").getArray()),
                    row.getString("note"), sourceArticleId, row.getString("source_question_id"),
                    row.getBoolean("is_manual"), row.getBoolean("mastered"), row.getBoolean("removed"),
                    row.getInt("wrong_count"), row.getTimestamp("created_at").toInstant(),
                    row.getTimestamp("updated_at").toInstant(),
                    row.getString("stem_snapshot"), row.getString("subject"),
                    List.of(), 0);
        }

        Entry withAttempts(List<Attempt> value) {
            return new Entry(id, learnerId, correctAnswer, myAnswer, wrongReason, tags, note,
                    sourceArticleId, sourceQuestionId, manual, mastered, removed, wrongCount,
                    createdAt, updatedAt, stemSnapshot, subject, List.copyOf(value), value.size());
        }
    }

    static final class EntryNotFound extends RuntimeException {
    }

    static final class AlreadyCollected extends RuntimeException {
    }
}
