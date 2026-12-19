// 仅拦截当前页面的 HTTP 请求，模拟可重复的课程和批阅状态。
export async function studySession(page, role, { long = false, done = false, withReview = false } = {}) {
  const teacher = role === 'teacher'
  const name = long ? 'LearningTogether'.repeat(3) : '林晓'
  const subject = '高中化学'
  const articles = ['化学反应速率与平衡', '元素周期律', '溶液与离子反应'].map((title, i) => ({
    title: title + (long ? 'Courseware'.repeat(8) : ''), articleId: i + 1, subject,
    questionCount: 6, published: true, logicalPath: subject + '/' + title + '.md'
  }))
  const progress = articles.map(({ articleId }) => ({
    articleId, totalQuestions: 6, submittedQuestions: done || (withReview && articleId === 3) ? 6 : 3, pendingReviews: 2
  }))
  const questions = [1, 2, 3].map(id => ({
    questionId: String(id), answerText: '示例', submission: {
      answerText: '示例', reviewStatus: id === 1 ? 'reviewed' : 'pending'
    }
  }))
  const data = {
    '/session': { accountId: 9, username: teacher ? '陈老师' : name, roles: [teacher ? 'ADMINISTRATOR' : 'LEARNER'], learnerId: teacher ? null : 8 },
    '/me/content-grants': { articleIds: [1, 2, 3] },
    '/courseware/manifests': { items: teacher ? [] : [{ teacherId: 9, subject, articles }] },
    '/articles/study-progress': progress,
    '/wrong-book': withReview ? [{ id: 1, sourceArticleId: 1, sourceQuestionId: '1',
      mastered: true, wrongCount: 1, correctAnswer: '示例', tags: [] }] : [],
    '/rewards': { points: long ? 999999999 : 1680, lifetimePoints: 2680, collection: [] },
    '/rewards/catalog': { sets: [] },
    '/checkins': { year: 2026, month: 12, dates: [], monthCount: 0, pointsPerCheckIn: 100, todayCheckedIn: false },
    '/admin/courseware/articles': articles,
    '/admin/courseware/articles/1': { ...articles[0], markdown: '# 课堂笔记' },
    '/admin/learners': { items: [{ learnerId: 8, username: name, contentGrantArticleIds: [1, 2, 3],
      claimedByAccountId: 9, claimedByUsername: '陈老师', enrolledSubjects: [subject] }] },
    '/admin/learners/8/study-progress': progress,
    '/admin/analytics/overview': { learners: 18, claimedLearners: 11, activeLearners7d: 9,
      pendingReviews: 6, submissions7d: 42, pendingReviewTarget: { learnerId: 8, articleId: 1, questionId: '2' } },
    '/admin/analytics/activity': { days: 30, points: Array.from({ length: 30 }, (_, i) => ({
      date: '2026-11-' + String(i + 1).padStart(2, '0'), submissions: i % 6 + i % 4, reviews: i % 5
    })) }
  }
  await page.route('**/api/v1/**', route => {
    const path = new URL(route.request().url()).pathname.split('/api/v1')[1]
    if (role === 'guest') return route.fulfill({ status: 401, json: { code: 'unauthenticated' } })
    if (path.endsWith('/content')) return route.fulfill({ body: '# 化学反应速率\n\n课堂笔记' })
    if (path.endsWith('/study-state')) return route.fulfill({ json: { questions } })
    return route.fulfill({ json: data[path] ?? [] })
  })
}
