package com.tutorbase.administration.analytics;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * AI 助教「学情点评」的数据端口：复用学员档案的认领校验与“我的课件”口径，
 * 只把生成点评需要的字段暴露给 {@code com.tutorbase.assistant}。
 */
@Service
public class AssistantLearnerBriefService {

    private final AdminAnalyticsService analytics;

    AssistantLearnerBriefService(AdminAnalyticsService analytics) {
        this.analytics = analytics;
    }

    public LearnerBrief brief(long teacherAccountId, long learnerId) {
        AdminAnalyticsService.LearnerProfile profile;
        try {
            profile = analytics.learnerProfile(teacherAccountId, learnerId);
        } catch (AnalyticsLearnerNotClaimed exception) {
            throw new LearnerNotAvailable("只能为自己认领的学员生成学情点评");
        } catch (AnalyticsLearnerNotFound exception) {
            throw new LearnerNotAvailable("学员不存在或已被删除");
        }
        List<SubjectBrief> subjects = profile.subjectProgress().stream()
                .map(item -> new SubjectBrief(item.subject(), item.totalQuestions(),
                        item.submittedQuestions(), item.pendingReviews()))
                .toList();
        List<SubmissionBrief> recent = profile.recentSubmissions().stream()
                .map(item -> new SubmissionBrief(item.articleId(), item.questionId(),
                        item.reviewStatus(), item.reviewResult(), item.submittedAt()))
                .toList();
        int activeDays = (int) profile.activity().stream().filter(point -> point.submissions() > 0).count();
        int submissions30d = profile.activity().stream().mapToInt(point -> (int) point.submissions()).sum();
        return new LearnerBrief(profile.username(), profile.points(), profile.lifetimePoints(), profile.level(),
                profile.checkInDays30(), submissions30d, activeDays, profile.lastActivityAt(), subjects, recent);
    }

    /** 学员不存在或未被当前老师认领。 */
    public static final class LearnerNotAvailable extends RuntimeException {
        public LearnerNotAvailable(String message) {
            super(message);
        }
    }

    public record LearnerBrief(
            String username,
            long points,
            long lifetimePoints,
            long level,
            long checkInDays30,
            int submissions30d,
            int activeDays30,
            Instant lastActivityAt,
            List<SubjectBrief> subjects,
            List<SubmissionBrief> recentSubmissions) {

        public LearnerBrief {
            subjects = List.copyOf(subjects);
            recentSubmissions = List.copyOf(recentSubmissions);
        }
    }

    public record SubjectBrief(String subject, long totalQuestions, long submittedQuestions, long pendingReviews) {
    }

    public record SubmissionBrief(long articleId, String questionId, String reviewStatus,
                                  String reviewResult, Instant submittedAt) {
    }
}