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
