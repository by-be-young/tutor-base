package com.tutorbase.learning;

import java.util.List;

/** 教师查看学员档案时使用与批阅中心相同的题目及进度口径。 */
public interface StudyProgressQuery {

    List<SubjectProgress> subjectProgress(long administratorAccountId, long learnerId);

    record SubjectProgress(String subject, long totalQuestions, long submittedQuestions, long pendingReviews) {
    }
}
