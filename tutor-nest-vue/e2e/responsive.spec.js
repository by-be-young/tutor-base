import { test, expect } from '@playwright/test'
import { studySession } from './study-fixture.js'

const sizes = [[320, 568], [375, 750], [667, 375], [768, 1024], [900, 640], [1024, 768], [1440, 900]]
test.use({ reducedMotion: 'reduce' })

async function checkLayout(page, selector) {
  await expect(page.locator(selector).first()).toBeVisible()
  await page.evaluate(() => document.fonts.ready)
  for (const [width, height] of sizes) {
    await page.setViewportSize({ width, height })
    // 等待动态视口单位和媒体查询在旋转后的下一帧完成布局。
    await page.evaluate(() => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve))))
    const overflow = await page.evaluate(() => {
      const broken = new Set()
      for (const el of document.querySelectorAll('main *, header *, nav *, [role=dialog], [role=dialog] *, [role=listbox]')) {
        if (!el.clientWidth || el.closest('.pdf-export-stage,.marquee,.paper-decor,.collage')) continue
        const box = el.getBoundingClientRect()
        if (box.right > innerWidth + 1 || box.left < -1) broken.add(el.className)
        if (el.matches('.panel,.side-stat,.perm-file__name,.seg,.btn,.seg__btn,.hero-main,.reader-title,.admin-page,.level-card__card,[role=dialog]') &&
          el.scrollWidth > el.clientWidth + 2) broken.add(el.className + ' 内容超宽')
        if (el.matches('[role=dialog],[role=listbox]') && (box.top < -1 || box.bottom > innerHeight + 1)) {
          broken.add(el.className + ' 超高')
        }
      }
      return [...broken]
    })
    expect.soft(overflow, selector + ' @ ' + width).toEqual([])
  }
}

test('访客可切换教师申请和登录，在窄屏显示密码', async ({ page }) => {
  await studySession(page, 'guest')
  await page.goto('/')
  await checkLayout(page, '.auth__form')
  await page.setViewportSize({ width: 320, height: 568 })
  await page.getByRole('tab', { name: '注册' }).click()
  await page.getByRole('checkbox').check()
  await expect(page.getByRole('button', { name: '提交审核申请' })).toBeVisible()
  await page.getByRole('tab', { name: '登录' }).click()
  await page.getByRole('button', { name: '显示密码' }).click()
  await expect(page.getByPlaceholder('密码', { exact: true })).toHaveAttribute('type', 'text')
})

test('学习单可展开，阅读时签到留在原文，搜索直达授权讲义', async ({ page }) => {
  await studySession(page, 'student', { long: true })
  await page.goto('/')
  await checkLayout(page, '.todo-item')
  await page.setViewportSize({ width: 320, height: 568 })
  await expect(page.locator('.todo-item')).toHaveCount(2)
  await page.getByRole('button', { name: /全部待办/ }).click()
  await expect(page.locator('.todo-item')).toHaveCount(3)
  await page.locator('.todo-item').first().click()
  await expect(page).toHaveURL(/#\/blog\/1$/)
  await checkLayout(page, '.reader-title')
  await page.setViewportSize({ width: 375, height: 667 })
  await page.locator('.dock-fab').click()
  await expect(page).toHaveURL(/#\/blog\/1$/)
  await checkLayout(page, '.checkin-panel')
  await page.keyboard.press('Escape')
  await page.getByRole('button', { name: '搜索与跳转' }).click()
  await checkLayout(page, '.palette__input')
  await page.locator('.palette__input').fill('周期律')
  await expect(page.locator('.palette__item')).toHaveCount(1)
  await page.keyboard.press('Enter')
  await expect(page).toHaveURL(/#\/blog\/2$/)
})

test.describe('手机触控与正常动效', () => {
  test.use({ isMobile: true, hasTouch: true, reducedMotion: 'no-preference', viewport: { width: 375, height: 750 } })

  test('跨讲义搜索时保留原题答案的归属，签到不丢输入', async ({ page }) => {
    await studySession(page, 'student')
    await page.route('**/api/v1/**/content', route => route.fulfill({ body: '写出 $v$ 的单位。\n\n$$' + 'a+b+'.repeat(20) + 'c$$\n\n【@4】' }))
    const saved = []
    page.on('request', request => {
      if (request.method() === 'PUT') saved.push(new URL(request.url()).pathname)
    })
    await page.goto('/#/blog/1')
    const input = page.locator('.question-textarea-study')
    await expect(input).toBeEditable()
    const fontSize = () => page.locator('.detail-body').evaluate(el => parseFloat(getComputedStyle(el).fontSize))
    const initialSize = await fontSize()
    await page.getByRole('combobox', { name: '正文字号' }).selectOption('lg')
    await expect.poll(fontSize).toBeGreaterThan(initialSize)
    const formula = page.locator('.katex-display')
    await expect(formula).toBeVisible()
    expect(await formula.evaluate(el => el.scrollWidth > el.clientWidth && el.getBoundingClientRect().right <= innerWidth)).toBe(true)
    const box = await input.boundingBox()
    const submit = page.getByRole('button', { name: '提交答案' })
    expect((await submit.boundingBox()).y).toBeGreaterThanOrEqual(box.y + box.height)
    await input.fill('mol/L/s')
    await page.locator('.dock-fab').tap()
    await page.locator('.checkin-close').tap()
    await expect(input).toHaveValue('mol/L/s')
    await page.getByRole('button', { name: '搜索与跳转' }).tap()
    await page.locator('.palette__input').fill('周期律')
    await page.locator('.palette__item').tap()
    await expect(page.locator('.reader-title')).toHaveText(['元素周期律'])
    await expect.poll(() => saved).toEqual(['/api/v1/articles/1/submissions/4'])
  })
})

test('进度失败可以重试，已完成时不生成待办', async ({ page }) => {
  await studySession(page, 'student', { done: true })
  await page.route('**/articles/study-progress', route => route.fulfill({ status: 503, json: {} }), { times: 1 })
  await page.goto('/')
  await page.getByRole('button', { name: '重新加载' }).click()
  await expect(page.getByText('没有待提交的题了。')).toBeVisible()
  await expect(page.locator('.todo-item')).toHaveCount(0)
  await page.getByRole('link', { name: '去任务中心' }).click()
  await checkLayout(page, '.tasks-tabs')
})

test('教师可切换趋势时段，直达待批题并在手机返回文章列表', async ({ page }) => {
  await studySession(page, 'teacher', { long: true })
  await page.goto('/#/admin')
  await checkLayout(page, '.dash-metrics li')
  await page.setViewportSize({ width: 375, height: 750 })
  await page.getByRole('button', { name: '7 天', exact: true }).click()
  await expect(page.locator('.trend-chart__foot')).toContainText('近 7 天')
  await page.getByRole('link', { name: '开始批阅' }).click()
  await expect(page.locator('#review-question-2')).toBeFocused()
  await expect(page.locator('.review-back')).toBeInViewport()
  await page.getByRole('button', { name: /定位待批题/ }).click()
  await expect(page.locator('#review-question-3')).toBeFocused()
  await checkLayout(page, '.review-card')
  await page.setViewportSize({ width: 320, height: 568 })
  await page.locator('.review-back').click()
  await expect(page.locator('.review-list')).toBeVisible()
  await page.getByRole('button', { name: '切换学员' }).click()
  await checkLayout(page, '.switcher__panel')
})

test('未设答案的 5 题算作 1 篇待批阅，刷新和逐题批阅同步更新目录', async ({ page }) => {
  await studySession(page, 'teacher')
  const questions = Array.from({ length: 5 }, (_, i) => ({
    questionId: String(i + 1), answerText: null,
    submission: { answerText: 'B', reviewStatus: 'pending' }
  }))
  // 列表先加载，学员随后提交。详情应能纠正旧的列表计数。
  let submitted = false
  await page.route('**/admin/learners/8/study-progress', route => {
    const pendingReviews = questions.filter(q => q.submission.reviewStatus === 'pending').length
    return route.fulfill({ json: submitted ? [{ articleId: 1, totalQuestions: 5, submittedQuestions: 5, pendingReviews }] : [] })
  })
  await page.route('**/admin/articles/1/study-state?*', route => route.fulfill({ json: { questions: submitted ? questions : [] } }))
  await page.route('**/submissions/*/review', route => {
    const id = route.request().url().split('/').at(-2)
    questions[Number(id) - 1].submission.reviewStatus = 'reviewed'
    return route.fulfill({ json: {} })
  })
  await page.goto('/#/admin/reviews?studentId=8&articleId=1&filter=pending')
  const count = page.locator('.review-toolbar .seg__btn').filter({ hasText: '待批阅' }).locator('.seg__count')
  const badge = page.locator('.review-list .click-file__badge')
  await expect(page.locator('.review-detail__title')).toBeVisible()
  await expect(count).toHaveText('0')
  submitted = true
  await page.locator('.review-detail__actions').getByRole('button', { name: '刷新' }).click()
  await expect(page.getByRole('button', { name: /定位待批题/ })).toContainText('5')
  await expect(count).toHaveText('1')
  await expect(badge).toHaveText('5 题待批阅')
  for (let id = 1; id <= 5; id++) {
    await page.locator('#review-question-' + id).getByRole('button', { name: '正确', exact: true }).click()
    await expect(count).toHaveText(id === 5 ? '0' : '1')
    if (id < 5) await expect(badge).toHaveText((5 - id) + ' 题待批阅')
  }
  await expect(page.locator('.review-list .click-file')).toHaveCount(0)
  await expect(page.getByText('暂无待批题')).toBeVisible()
})

test('读取批阅进度失败时不误报零篇，重试后恢复筛选', async ({ page }) => {
  await studySession(page, 'teacher')
  await page.route('**/admin/learners/8/study-progress', route => route.fulfill({ status: 503, json: {} }), { times: 1 })
  await page.goto('/#/admin/reviews')
  const pending = page.locator('.review-toolbar .seg__btn').filter({ hasText: '待批阅' })
  await pending.click()
  await expect(pending.locator('.seg__count')).toHaveText('—')
  await page.getByRole('button', { name: '重新加载进度' }).click()
  await expect(pending.locator('.seg__count')).toHaveText('3')
  await expect(page.locator('.review-list .click-file')).toHaveCount(3)
})

test('待设置核对正文，旧题和勾选自动批阅的空答案不算已填', async ({ page }) => {
  await studySession(page, 'teacher')
  const articles = [1, 2, 3].map(articleId => ({
    articleId, title: '讲义' + articleId, subject: '高中英语', logicalPath: '讲义' + articleId + '.md',
    questionCount: 0, published: true
  }))
  const keys = [
    { questionId: '1', answerText: 'A', autoGrade: true },
    { questionId: '2', answerText: '旧题', autoGrade: false },
    { questionId: '3', answerText: '　', autoGrade: true }
  ]
  await page.route('**/admin/courseware/articles', route => route.fulfill({ json: articles }))
  await page.route('**/admin/articles/answer-key-counts', route => route.fulfill({ json: [
    { articleId: 1, answerCount: 1, questionCount: 2 },
    { articleId: 2, answerCount: 1, questionCount: 1 },
    { articleId: 3, answerCount: 0, questionCount: 0 }
  ] }))
  await page.route('**/admin/articles/answer-key-counts', route => route.fulfill({ status: 503, json: {} }), { times: 1 })
  await page.route('**/courseware/articles/9/1/content', route => route.fulfill({ body: '【@1】和【@3】' }))
  let saved
  await page.route('**/admin/articles/1/answer-keys', route => {
    if (route.request().method() === 'PUT') saved = route.request().postDataJSON().items
    return route.fulfill({ json: saved || keys })
  })
  await page.goto('/#/admin/courseware?tab=answers')
  const filter = label => page.locator('.answer-toolbar .seg__btn').filter({ hasText: label })
  await page.getByRole('button', { name: '重新加载答案进度' }).click()
  await expect(filter('待设置')).toContainText('1')
  await expect(filter('已设置')).toContainText('1')
  await expect(filter('全部')).toContainText('3')
  const files = page.locator('.answer-list .click-file')
  await expect(files).toHaveCount(1)
  await expect(files).toContainText('讲义1')
  await expect(files).toContainText('1 题未填')
  await files.click()
  await expect(page.locator('.answer-card')).toHaveCount(2)
  await expect(page.locator('.answer-card').last()).toContainText('#3')
  const input = page.locator('.answer-card__input').last()
  const save = page.getByRole('button', { name: '批量保存' })
  await input.fill('  ')
  await save.click()
  await expect(page.getByText('已同步', { exact: true }).first()).toBeVisible()
  await expect(filter('待设置')).toContainText('1')
  await input.fill('C')
  await save.click()
  await expect(filter('待设置')).toContainText('0')
  await expect(filter('已设置')).toContainText('2')
  await expect(files).toHaveCount(0)
  expect(saved).toContainEqual(keys[1])
  await filter('已设置').click()
  await expect(files).toHaveCount(2)
  await filter('全部').click()
  await expect(files).toHaveCount(3)
})

test('先选的文章响应晚到时不会覆盖新文章', async ({ page }) => {
  await studySession(page, 'teacher')
  let resume
  const gate = new Promise(resolve => { resume = resolve })
  await page.route('**/admin/articles/1/study-state?*', async route => {
    await gate
    await route.fulfill({ json: { questions: [] } })
  })
  await page.goto('/#/admin/reviews')
  const first = page.waitForRequest('**/admin/articles/1/study-state?*')
  await page.locator('.click-file').filter({ hasText: '化学反应' }).click()
  await first
  await page.locator('.click-file').filter({ hasText: '元素周期律' }).click()
  await expect(page.locator('.review-detail__title')).toHaveText('元素周期律')
  const finished = page.waitForResponse('**/admin/articles/1/study-state?*')
  resume()
  await (await finished).finished()
  await page.evaluate(() => new Promise(resolve => requestAnimationFrame(resolve)))
  await expect(page.locator('.review-detail__title')).toHaveText('元素周期律')
  await expect(page.locator('.review-card')).toHaveCount(3)
})

test('学科待提交筛选可以与标题搜索叠加，掌握后可以复习全部', async ({ page }) => {
  await studySession(page, 'student', { withReview: true })
  await page.setViewportSize({ width: 320, height: 568 })
  await page.goto('/#/category?subject=高中化学')
  await page.getByRole('button', { name: /只看待提交/ }).click()
  await expect(page.locator('.file-row')).toHaveCount(2)
  await page.locator('#category-search').fill('溶液')
  await expect(page.locator('.file-row')).toHaveCount(0)
  await page.getByRole('button', { name: '显示全部' }).click()
  await expect(page.locator('.file-row')).toHaveCount(1)
  await page.goto('/#/wrong-questions')
  await checkLayout(page, '.wq-filters')
  await page.goto('/#/wrong-training')
  await page.getByRole('button', { name: /复习全部错题/ }).click()
  await expect(page.getByRole('button', { name: '开始训练' })).toBeEnabled()
})

const workspaces = {
  student: [
    ['/category?subject=高中化学', '.map-hero'],
    ['/wrong-questions', '.wq'],
    ['/wrong-training', '.wt'],
    ['/settings/password', '.password-card'],
    ['/tasks', '.hero-main']
  ],
  teacher: [
    ['/admin/learners', '.student-toolbar'],
    ['/admin/learners?tab=subjects', '#admin-tab-subjects'],
    ['/admin/learners?tab=permission', '#admin-tab-permission'],
    ['/admin/courseware', '.overview__storage'],
    ['/admin/courseware?tab=answers', '.answer-panel'],
    ['/admin/courseware?tab=sharing', '#courseware-tab-sharing'],
    ['/admin/editor?articleId=1', '.editor__head'],
    ['/admin/me', '.profile-card']
  ]
}

for (const [role, routes] of Object.entries(workspaces)) {
  test(role + ' 工作区在横竖屏与桌面不超出视口', async ({ page }) => {
    test.setTimeout(90000)
    await studySession(page, role, { long: true })
    for (const [route, selector] of routes) {
      await page.goto('/#' + route)
      await checkLayout(page, selector)
    }
  })
}
