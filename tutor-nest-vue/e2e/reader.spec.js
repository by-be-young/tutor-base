import { test, expect } from '@playwright/test'
import { studySession } from './study-fixture.js'

test.use({ reducedMotion: 'reduce', viewport: { width: 1280, height: 800 } })

const exercise = [
  '# 反应速率', '## 表示方法', '单位时间内浓度的变化量。', '# 练习',
  '【题干4】写出速率的单位。', '---', '【@4】', '---',
  '# 复习', '【题干8】举一个例子。', '【@8】'
].join('\n\n')

test('工具栏按需打开目录与答题卡，切换课件布局和窗口宽度后保留输入', async ({ page }) => {
  await studySession(page, 'student')
  await page.route('**/content', route => route.fulfill({ body: exercise }))
  const questions = []
  await page.route('**/study-state', route => route.fulfill({ json: { questions } }))
  await page.route('**/submissions/4', route => {
    questions.push({
      questionId: '4',
      submission: { questionId: '4', answerText: route.request().postDataJSON().answerText, reviewStatus: 'pending' }
    })
    return route.fulfill({ json: questions[0].submission })
  })

  await page.goto('/#/blog/1')
  const input = page.getByLabel('第 1 题作答')
  const index = page.getByRole('dialog')
  const openAnswers = () => page.getByRole('button', { name: '答题卡', exact: true }).click()
  await expect(index).toHaveCount(0)
  await page.getByRole('button', { name: '目录', exact: true }).click()
  await expect(index.getByText('表示方法')).toBeVisible()
  await expect(page.locator('html')).toHaveCSS('scrollbar-width', 'none')
  await expect(index.locator('.index-list')).toHaveCSS('scrollbar-width', 'none')
  await page.keyboard.press('Escape')
  await input.fill('示例')
  await page.getByRole('button', { name: '正文', exact: true }).click()
  await expect(input).toBeHidden()
  await openAnswers()
  await index.getByRole('button', { name: '第1题，未提交' }).click()
  await expect(input).toBeVisible()
  await expect(page.locator('#q-4')).toHaveClass(/is-route-target/)

  await page.setViewportSize({ width: 375, height: 750 })
  await expect(index).toHaveCount(0)
  await page.getByRole('button', { name: '目录', exact: true }).click()
  await expect(page.getByRole('dialog', { name: '课件目录' })).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(input).toHaveValue('示例')
  await page.getByRole('button', { name: '答题卡', exact: true }).click()
  await page.getByRole('dialog').getByRole('button', { name: '提交答案' }).click()
  await page.setViewportSize({ width: 1280, height: 800 })
  await openAnswers()
  await expect(index.getByText('已提交 1/2')).toBeVisible()
  await expect(index.getByRole('button', { name: '第1题，待批阅' })).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(input).toHaveValue('示例')
  await page.getByRole('button', { name: '专注阅读' }).click()
  await expect(page.locator('.reader-cover')).toBeHidden()
  await expect(index).toHaveCount(0)
  await page.keyboard.press('Escape')
  await expect(page.locator('.reader-cover')).toBeVisible()
})

test('无一级标题的课件按实际题目计数，窄屏宽表格只在局部滚动', async ({ page }) => {
  await studySession(page, 'student')
  const body = '## 课堂练习\n\n|物质|体积|质量|浓度|速率|\n|---|---|---|---|---|\n|气体|V|m|c|v|\n\n【@6】 【@9】'
  await page.route('**/content', route => route.fulfill({ body }))
  await page.goto('/#/blog/1')
  await page.getByRole('button', { name: '目录', exact: true }).click()
  await expect(page.getByRole('navigation', { name: '课件目录' }).getByText('课堂练习')).toBeVisible()
  await page.keyboard.press('Escape')
  await page.getByRole('button', { name: '答题卡', exact: true }).click()
  await expect(page.locator('.answer-grid button')).toHaveCount(2)
  await expect(page.locator('.answer-grid')).toHaveCSS('scrollbar-width', 'none')
  await expect(page.getByText('已提交 0/2')).toBeVisible()
  await page.keyboard.press('Escape')
  await page.setViewportSize({ width: 320, height: 640 })
  const table = page.locator('.reader-table')
  await expect(table).toHaveCSS('scrollbar-width', 'none')
  await table.evaluate(el => { el.scrollLeft = 50 })
  expect(await table.evaluate(el => el.scrollLeft)).toBeGreaterThan(0)
  expect(await table.evaluate(el => el.scrollWidth > el.clientWidth && el.getBoundingClientRect().right <= innerWidth)).toBe(true)
  await expect(page.getByLabel('第 2 题作答')).toBeEditable()
})

test('老师预览只读，打印隐藏工具和输入框，保留公共题干与两个栏目的内容', async ({ page }) => {
  await studySession(page, 'teacher')
  const body = '# 阅读材料\n\n【题干1-2】公共材料\n\n【题干1】问题甲\n\n【@1】\n\n【题干2】问题乙\n\n【@2】\n\n# 实验\n\n左栏文字\n\n---\n\n右栏说明'
  await page.route('**/admin/courseware/articles/1', route => route.fulfill({ json: { markdown: body } }))
  await page.goto('/#/admin/preview/1?mode=preview')
  await expect(page.getByLabel('第 1 题作答')).toHaveJSProperty('readOnly', true)
  await expect(page.getByRole('button', { name: '提交答案' })).toHaveCount(0)
  await expect(page.getByText('加入错题本')).toHaveCount(0)
  await page.getByRole('button', { name: '正文', exact: true }).click()
  await expect(page.getByText('右栏说明')).toBeHidden()
  await page.emulateMedia({ media: 'print' })
  await expect(page.getByText('右栏说明')).toBeVisible()
  await expect(page.getByText('左栏文字')).toBeVisible()
  await expect(page.getByText(/公共材料/)).toBeVisible()
  await expect(page.locator('.reader-tools')).toBeHidden()
  await expect(page.locator('.reader-nav')).toBeHidden()
  await expect(page.locator('.question-card').first()).toBeHidden()
})

test.describe('手机端导出', () => {
  test.use({ viewport: { width: 375, height: 667 }, hasTouch: true, isMobile: true, userAgent: 'Android Mobile' })

  test('带引用和公式的讲义可生成 PDF，移动导航不会遮挡下载', async ({ page }) => {
    await studySession(page, 'student')
    const body = '# 课堂笔记\n\n> 反应速率\n\n$$v = c/t$$\n\n【题干4】计算速率。\n\n【@4】'
    await page.route('**/content', route => route.fulfill({ body }))
    await page.goto('/#/blog/1')
    await expect(page.locator('.question-card')).toBeVisible()
    await page.getByRole('button', { name: '导出 PDF' }).click()
    const modal = page.getByRole('dialog', { name: 'PDF 已生成' })
    await expect(modal).toBeVisible({ timeout: 12000 })
    const download = page.waitForEvent('download')
    await modal.getByRole('link', { name: '保存 PDF' }).click()
    expect((await download).suggestedFilename()).toBe('化学反应速率与平衡.pdf')
    await page.keyboard.press('Escape')
    await expect(modal).toHaveCount(0)
  })
})

test('旧讲义保留导读并隐藏模板信息，侧栏题目可独立滚动和按题号定位', async ({ page }) => {
  await studySession(page, 'student')
  const body = [
    '---\ntitle: 讲义\ndefaultLayout: A\n---', '课前导读', '<!-- @layout:A -->', '# 知识点',
    '左栏讲解', '---',
    ...Array.from({ length: 6 }, (_, i) => '【题干' + (i + 1) + '】例题\n\n【@' + (i + 1) + '】'),
    '---', '# 精读', 'Reading', '> 【题干7】引用块内的问题\n>\n> 【@7】'
  ].join('\n\n')
  await page.route('**/content', route => route.fulfill({ body }))
  await page.goto('/#/blog/1')
  const sidebar = page.locator('.detail-sidebar-column')
  await expect(sidebar.locator('.question-card')).toHaveCount(6)
  await expect(page.locator('.detail-body')).not.toContainText('defaultLayout')
  await expect(page.getByText('课前导读')).toBeVisible()
  await expect(sidebar.locator('.paired-exercise')).toHaveCount(6)
  const main = page.locator('.detail-main-column')
  const columns = page.locator('.detail-section-two-column')
  expect((await columns.boundingBox()).width).toBeGreaterThan(1150)
  expect((await main.boundingBox()).width).toBeGreaterThan(650)
  const widthBefore = (await main.boundingBox()).width
  await expect(sidebar.locator('.paired-exercise').first().getByRole('textbox')).toBeEditable()
  await page.getByRole('button', { name: '目录', exact: true }).click()
  await expect(page.locator('.chapter')).toHaveCount(2)
  expect((await main.boundingBox()).width).toBe(widthBefore)
  await page.keyboard.press('Escape')
  await expect(page.locator('blockquote #q-7')).toBeVisible()
  await expect(page.locator('blockquote .study-heading .stem-label')).toBeVisible()
  await expect(sidebar).toHaveCSS('overflow-y', 'auto')
  await expect(sidebar).toHaveCSS('scrollbar-width', 'none')
  await page.getByRole('button', { name: '答题卡', exact: true }).click()
  await page.locator('.answer-grid button').nth(5).click()
  await expect(page.locator('#q-6')).toBeInViewport({ ratio: 0.95 })
  await expect(sidebar.locator('.question-card:visible')).toHaveCount(1)
  await expect(page.locator('#q-1')).toBeHidden()
  await page.setViewportSize({ width: 375, height: 750 })
  await expect(sidebar).toHaveCSS('overflow-y', 'auto')
  await page.getByRole('combobox', { name: '课件布局' }).selectOption('right')
  await expect(main).toBeHidden()
  await page.getByRole('combobox', { name: '课件布局' }).selectOption('both')
  await expect(main).toBeVisible()
  await expect(sidebar.locator('.question-card')).toHaveCount(6)
})

const chapters = [
  '# 第一章', '上栏讲解。'.repeat(100), '---',
  '【题干5】单选题' + '根据材料选择符合条件的选项。'.repeat(3), 'A. 甲　 B. 乙　 C. 丙', '【@5】',
  '【题干6-7】共用材料', '【题干6】多选题', 'A．甲', 'B．乙', 'C．丙', '【@6】',
  '【题干7】解释原因', '【@7】', '---',
  '# 第二章', '【题干8】第一小题', '【题干9】第二小题', '---', '【@8】', '【@9】', '---'
].join('\n\n')

async function loadChapters(page) {
  await studySession(page, 'student')
  await page.route('**/content', route => route.fulfill({ body: chapters }))
  await page.goto('/#/blog/1')
  await expect(page.locator('#q-5')).toBeVisible()
}

test('按章切换单题，组合题保留共用材料，点选多项仅在确认后提交', async ({ page }) => {
  const submits = []
  await loadChapters(page)
  await page.route('**/submissions/*', route => {
    submits.push(route.request().postDataJSON().answerText)
    return route.fulfill({ json: {} })
  })
  const first = page.locator('#q-5')
  const second = page.locator('#q-6')
  const choice = name => page.getByRole('button', { name, exact: true }).click()
  await expect(page.locator('.question-card:visible')).toHaveCount(2)
  await expect(page.getByText(/共用材料/)).toBeHidden()
  await expect(page.getByText(/第一小题/)).toBeVisible()
  await expect(page.getByText(/第二小题/)).toBeVisible()
  await page.getByRole('button', { name: 'A. 甲' }).click()
  await expect(first.locator('textarea')).toHaveCount(0)
  await expect(first.locator('output')).toHaveText('A')
  await expect(page.getByRole('button', { name: 'A. 甲' })).toHaveAttribute('aria-pressed', 'true')
  await choice('B. 乙')
  await expect(first.locator('output')).toHaveText('B')
  await expect(page.getByRole('button', { name: 'A. 甲' })).toHaveAttribute('aria-pressed', 'false')
  await choice('多选')
  await choice('C. 丙')
  await expect(first.locator('output')).toHaveText('BC')
  await choice('C. 丙')
  await expect(first.locator('output')).toHaveText('B')
  await page.getByRole('button', { name: '下一题' }).first().click()
  await expect(page.getByText(/共用材料/)).toBeVisible()
  await expect(page.getByText(/解释原因/)).toBeHidden()
  await page.getByText('C．丙').click()
  await choice('A．甲')
  await expect(second.locator('output')).toHaveText('AC')
  await page.keyboard.press('ArrowRight')
  await expect(page.locator('#q-7')).toBeVisible()
  await expect(page.getByText(/共用材料/)).toBeVisible()
  await expect(page.getByText(/多选题/)).toBeHidden()
  await page.keyboard.press('ArrowLeft')
  await expect(second.locator('output')).toHaveText('AC')
  await page.evaluate(() => window.dispatchEvent(new Event('pagehide')))
  await page.getByRole('button', { name: '下一题' }).last().click()
  await expect(page.getByText(/第一小题/)).toBeVisible()
  await expect(page.getByText(/第二小题/)).toBeVisible()
  await expect(page.locator('#q-9')).toBeVisible()
  await expect(page.locator('#q-8')).toBeHidden()
  expect(submits).toEqual([])
  await page.getByRole('button', { name: '提交答案' }).click()
  await expect.poll(() => [...submits].sort()).toEqual(['AC', 'B'])
  await page.emulateMedia({ media: 'print' })
  await expect(page.getByText(/第一小题/)).toBeVisible()
  await expect(page.getByText(/解释原因/)).toBeVisible()
  await expect(page.locator('.question-pager').first()).toBeHidden()
})

test('窄屏上下两栏独立滚动，横向分别切章和切题，答题卡可跨章定位', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 760 })
  await loadChapters(page)
  const main = page.locator('.detail-main-column:visible')
  const side = page.locator('.detail-sidebar-column:visible')
  async function swipe(pane, dx, dy = 0) {
    await pane.evaluate((el, [x, y]) => {
      const touch = (clientX, clientY) => new Touch({ identifier: 1, target: el, clientX, clientY })
      el.dispatchEvent(new TouchEvent('touchstart', { touches: [touch(175, 120)] }))
      el.dispatchEvent(new TouchEvent('touchend', { changedTouches: [touch(175 + x, 120 + y)] }))
    }, [dx, dy])
  }
  await expect(main).toHaveCount(1)
  await expect(side).toHaveCount(1)
  expect((await main.boundingBox()).y).toBeLessThan((await side.boundingBox()).y)
  for (const pane of [main, side]) {
    await expect(pane).toHaveCSS('overflow-y', 'auto')
    await expect(pane).toHaveCSS('scrollbar-width', 'none')
    expect(await pane.evaluate(el => el.scrollHeight > el.clientHeight)).toBe(true)
  }
  await main.evaluate(el => { el.scrollTop = 100 })
  await swipe(side, -60, 100)
  await expect(page.locator('#q-5')).toBeVisible()
  await swipe(side, -100)
  await expect(page.locator('#q-6')).toBeVisible()
  expect(await main.evaluate(el => el.scrollTop)).toBe(100)
  await swipe(main, -100)
  await expect(page.locator('#q-8')).toBeVisible()
  await expect(page.locator('#q-6')).toBeHidden()
  await swipe(side, -100)
  await expect(page.locator('#q-9')).toBeVisible()
  await swipe(main, 110)
  await expect(page.locator('#q-6')).toBeVisible()
  await page.getByRole('button', { name: '答题卡', exact: true }).click()
  await page.locator('.answer-grid button').nth(3).click()
  await expect(page.locator('#q-8')).toBeVisible()
  await expect(page.getByText(/第一小题/)).toBeVisible()
  await expect(page.locator('.question-card:visible')).toHaveCount(1)
})

test('批阅中心与原文批阅支持全篇及逐题折叠，学员作答保持可见', async ({ page }) => {
  await studySession(page, 'teacher')
  const questions = ['5', '6'].map(questionId => ({
    questionId, answerText: '标准' + questionId,
    submission: { questionId, answerText: '学生' + questionId, reviewStatus: 'pending' }
  }))
  await page.route('**/admin/articles/1/study-state?*', route => route.fulfill({ json: { questions } }))
  await page.route('**/content', route => route.fulfill({ body: '# 练习\n\n【@5】\n\n【@6】' }))
  await page.goto('/#/admin/reviews?studentId=8&articleId=1&filter=pending')
  for (const original of [false, true]) {
    if (original) await page.getByRole('button', { name: '打开原文批阅' }).click()
    const controls = page.getByRole('group', { name: '全篇参考答案' })
    await controls.getByText('全部收起').click()
    await expect(page.getByText('标准5')).toBeHidden()
    await expect(page.getByText('标准6')).toBeHidden()
    if (original) await expect(page.locator('#q-5 textarea')).toHaveValue('学生5')
    else await expect(page.getByText('学生5')).toBeVisible()
    const labels = page.locator(original ? '.question-reference-label' : '.is-reference button')
    await labels.first().click()
    await expect(page.getByText('标准5')).toBeVisible()
    await expect(page.getByText('标准6')).toBeHidden()
    await controls.getByText('全部展开').click()
    await expect(page.getByText('标准6')).toBeVisible()
    await labels.first().click()
    await expect(page.getByText('标准5')).toBeHidden()
    await expect(page.getByText('标准6')).toBeVisible()
  }
})

test('手机拖动分隔条可改变两栏高度，切章保留比例，单栏与桌面隐藏手柄', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 })
  await loadChapters(page)
  const divider = page.getByRole('separator', { name: '调整正文和题目高度' })
  const main = page.locator('.detail-main-column:visible')
  const side = page.locator('.detail-sidebar-column:visible')
  const drag = async delta => {
    const { x, y, width, height } = await divider.boundingBox()
    await page.mouse.move(x + width / 2, y + height / 2)
    await page.mouse.down()
    await page.mouse.move(x + width / 2, y + height / 2 + delta, { steps: 6 })
    await page.mouse.up()
  }
  const before = (await main.boundingBox()).height
  const bottom = (await side.boundingBox()).height
  await drag(-70)
  expect((await main.boundingBox()).height).toBeLessThan(before - 65)
  expect((await side.boundingBox()).height).toBeGreaterThan(bottom + 65)
  const ratio = await divider.getAttribute('aria-valuenow')
  await page.getByRole('button', { name: '下一章' }).click()
  await expect(divider).toHaveAttribute('aria-valuenow', ratio)
  await drag(290)
  await expect(divider).toHaveAttribute('aria-valuenow', '80')
  await drag(-360)
  await expect(divider).toHaveAttribute('aria-valuenow', '20')
  await divider.press('ArrowDown')
  await expect(divider).toHaveAttribute('aria-valuenow', '25')
  await divider.dblclick()
  await expect(divider).toHaveAttribute('aria-valuenow', '47')
  await page.getByRole('combobox', { name: '课件布局' }).selectOption('right')
  await expect(divider).toBeHidden()
  await page.getByRole('combobox', { name: '课件布局' }).selectOption('both')
  await page.getByRole('button', { name: '专注阅读' }).click()
  await expect(page.locator('.mobile-dock')).toBeHidden()
  expect(await page.locator('.reader-tools').evaluate(el => el.scrollWidth <= el.clientWidth)).toBe(true)
  await page.setViewportSize({ width: 1024, height: 768 })
  await expect(divider).toBeHidden()
})

test('内嵌选择题可点选，保留各题同时可见，锁定后不可改选', async ({ page }) => {
  await studySession(page, 'student')
  const body = '# 内嵌\n\n【题干1】已批阅\n\nA. 甲\n\nB. 乙\n\n【@1】\n\n【题干2】请选择\n\nA. 甲\n\nB. 乙\n\n【@2】'
  await page.route('**/content', route => route.fulfill({ body }))
  await page.route('**/study-state', route => route.fulfill({ json: { questions: [
    { questionId: '1', submission: { questionId: '1', answerText: 'A', reviewStatus: 'reviewed' } }
  ] } }))
  await page.goto('/#/blog/1')
  await expect(page.locator('.question-card:visible')).toHaveCount(2)
  await expect(page.locator('.pane-divider, .question-pager')).toHaveCount(0)
  await expect(page.getByRole('button', { name: /^[A-D]$/ })).toHaveCount(0)
  await expect(page.locator('.question-card textarea')).toHaveCount(0)
  await expect(page.getByRole('button', { name: 'A. 甲' }).first()).toHaveAttribute('aria-pressed', 'true')
  await expect(page.getByRole('button', { name: 'B. 乙' }).first()).toBeDisabled()
  await page.getByRole('button', { name: 'B. 乙' }).last().click()
  await expect(page.locator('#q-1 output')).toHaveText('A')
  await expect(page.locator('#q-2 output')).toHaveText('B')
})

test('独立答题区从正文直接点选含公式的同行选项，打印保留公式', async ({ page }) => {
  await studySession(page, 'student')
  const body = '# 判断\n\n【题干5】选择表达式。\n\nA. $a+b$　 B. $b+c$　 C. $a+c$\n\n---\n\n【@5】\n\n---'
  await page.route('**/content', route => route.fulfill({ body }))
  await page.goto('/#/blog/1')
  const options = page.locator('.detail-main-column .reader-option')
  await expect(options).toHaveCount(3)
  await options.nth(1).locator('.katex').click()
  await expect(page.locator('#q-5 output')).toHaveText('B')
  await expect(page.locator('#q-5 textarea')).toHaveCount(0)
  await expect(page.locator('.detail-main-column .study-heading .wrong-book-action')).toBeVisible()
  await page.getByRole('button', { name: '答题区', exact: true }).click()
  await expect(page.locator('.study-heading .wrong-book-action')).toBeVisible()
  await options.first().press('Enter')
  await expect(page.locator('#q-5 output')).toHaveText('A')
  await page.setViewportSize({ width: 375, height: 760 })
  await options.last().click()
  await expect(page.locator('#q-5 output')).toHaveText('C')
  await page.getByRole('combobox', { name: '课件布局' }).selectOption('both')
  await expect(options.last()).toHaveAttribute('aria-pressed', 'true')
  await page.emulateMedia({ media: 'print' })
  await expect(page.locator('.choice-multiple')).toBeHidden()
  await expect(options.locator('.katex:visible')).toHaveCount(3)
})

test('答题区式布局的题干随正文连续展示，不拆成逐题卡片', async ({ page }) => {
  await studySession(page, 'student')
  const body = [
    '# 练习',
    '【题干1】第一题题干', 'A. 甲', 'B. 乙',
    '【题干2】第二题题干', 'A. 丙', 'B. 丁',
    '---', '【@1】', '【@2】', '---'
  ].join('\n\n')
  await page.route('**/content', route => route.fulfill({ body }))
  await page.goto('/#/blog/1')
  const section = page.locator('.detail-section-two-column.answer-area')
  const main = section.locator('.detail-main-column')
  await expect(section).toHaveCount(1)
  await expect(main.locator('.reader-block')).toHaveCount(0)
  await expect(main.locator('.stem-block')).toHaveCount(2)
  await expect(page.getByText('第一题题干')).toBeVisible()
  await expect(page.getByText('第二题题干')).toBeVisible()
  await expect(page.locator('.question-card:visible')).toHaveCount(1)
  await page.getByRole('button', { name: '下一题' }).click()
  await expect(page.locator('#q-1')).toBeHidden()
  await expect(page.locator('#q-2')).toBeVisible()
  await expect(page.getByText('第一题题干')).toBeVisible()
  await expect(page.getByText('第二题题干')).toBeVisible()
  await page.getByRole('button', { name: '正文', exact: true }).click()
  await expect(section.locator('.detail-sidebar-column')).toBeHidden()
  await expect(page.getByText('第一题题干')).toBeVisible()
  await expect(page.getByText('第二题题干')).toBeVisible()
  await page.getByRole('button', { name: '答题区', exact: true }).click()
  await expect(page.locator('#q-2')).toBeVisible()
  await expect(page.getByText('第二题题干')).toBeVisible()
  await expect(page.getByText('第一题题干')).toBeHidden()
})

test('窄屏题号与错题本操作同排，收录选择与提交互不影响', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 700 })
  await studySession(page, 'student')
  const body = '# 选择\n\n正文\n\n---\n\n【题干5】多选题\n\nA. 甲\n\nB. 乙\n\nC. 丙\n\n【@5】\n\n---'
  const questions = []
  const entries = []
  await page.route('**/content', route => route.fulfill({ body }))
  await page.route('**/study-state', route => route.fulfill({ json: { questions } }))
  await page.route('**/wrong-book/entries', route => {
    entries.push(route.request().postDataJSON())
    return route.fulfill({ json: { id: 7, ...entries[0] } })
  })
  await page.route('**/submissions/5', route => {
    const submission = { questionId: '5', answerText: route.request().postDataJSON().answerText, reviewStatus: 'reviewed', reviewResult: 'wrong' }
    questions.push({ questionId: '5', answerText: 'BC', submission })
    return route.fulfill({ json: submission })
  })
  await page.goto('/#/blog/1')
  const button = page.getByRole('button', { name: '加入错题本' })
  await expect(button).toBeVisible()
  const row = page.locator('.study-heading')
  expect(await row.evaluate(el => {
    const label = el.querySelector('.stem-label').getBoundingClientRect()
    const action = el.querySelector('.wrong-book-action').getBoundingClientRect()
    return label.right < action.left && label.bottom > action.top && action.bottom > label.top && action.right <= innerWidth
  })).toBe(true)
  await page.getByRole('button', { name: 'C. 丙' }).click()
  await page.getByRole('button', { name: 'A. 甲' }).click()
  await button.click()
  await expect(row.getByRole('button', { name: '已加入' })).toBeDisabled()
  expect(entries).toEqual([{ sourceArticleId: 1, sourceQuestionId: '5', myAnswer: 'AC' }])
  expect(questions).toHaveLength(0)
  await page.getByRole('button', { name: '提交答案' }).click()
  await page.getByRole('button', { name: '查看答案' }).click()
  await expect(page.locator('#q-5 .question-reference-wrapper')).toHaveText('BC')
  await expect(page.locator('#q-5 output')).toHaveText('AC')
  await expect(page.locator('.question-card textarea')).toHaveCount(0)
  await expect(page.getByRole('button', { name: 'A. 甲' })).toBeDisabled()
})

test('手机滚到底时页脚贴住视口底边，文字避开普通导航、紧凑导航和签到按钮', async ({ page }) => {
  await studySession(page, 'student')
  const inline = '# 课后练习\n\n' + '阅读材料。'.repeat(120) + '\n\n【@5】'
  await page.route('**/content', route => route.fulfill({ body: route.request().url().endsWith('/1/content') ? chapters : inline }))

  async function checkFooter() {
    await page.evaluate(() => window.scrollTo({ top: document.documentElement.scrollHeight, behavior: 'instant' }))
    await expect.poll(() => page.evaluate(() => {
      const footer = document.querySelector('.site-footer').getBoundingClientRect()
      const content = document.querySelector('.footer__inner').getBoundingClientRect()
      const nav = document.querySelector('.mobile-dock')
      const limit = nav.clientHeight ? Math.min(nav.getBoundingClientRect().top,
        nav.querySelector('.dock-fab').getBoundingClientRect().top) : innerHeight
      return Math.abs(footer.bottom - innerHeight) <= 1 && limit - content.bottom >= 12 && limit - content.bottom <= 20
    })).toBe(true)
  }

  await page.setViewportSize({ width: 375, height: 760 })
  await page.goto('/#/blog/1')
  await expect(page.locator('.paged-section:visible')).toHaveCount(1)
  await checkFooter()
  await page.getByRole('button', { name: '专注阅读' }).click()
  await expect(page.locator('.mobile-dock')).toBeHidden()
  await checkFooter()
  await page.setViewportSize({ width: 320, height: 640 })
  await page.goto('/#/blog/2')
  await expect(page.locator('.reader-title')).toHaveText(['元素周期律'])
  await expect(page.locator('.mobile-dock')).toBeVisible()
  await expect(page.locator('#q-5')).toBeVisible()
  await checkFooter()
})
