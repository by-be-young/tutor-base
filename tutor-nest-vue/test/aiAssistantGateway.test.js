import assert from 'node:assert/strict'
import test from 'node:test'

import { backendClient } from '../src/gateways/backendClient.js'
import { aiAssistantGateway } from '../src/gateways/aiAssistantGateway.js'

function jsonResponse(status, body) {
  return new Response(body === null ? null : JSON.stringify(body), {
    status,
    headers: body === null ? {} : { 'Content-Type': 'application/json' }
  })
}

function mockFetch(responses) {
  const requests = []
  const originalFetch = globalThis.fetch
  globalThis.fetch = async (url, options = {}) => {
    requests.push({ url: String(url), options })
    return responses.shift() || jsonResponse(500, { detail: 'unexpected request' })
  }
  return {
    requests,
    restore() {
      globalThis.fetch = originalFetch
    }
  }
}

const configView = {
  provider: 'deepseek',
  providerLabel: 'DeepSeek',
  baseUrl: 'https://api.deepseek.com',
  model: 'deepseek-chat',
  hasKey: true,
  apiKeyHint: 'sk-…abcd',
  enabled: true,
  ready: true,
  presets: [],
  limits: { maxInputChars: 20000, maxBatchSize: 10, maxOutputTokens: 4096, timeoutSeconds: 90, queuePageSize: 30 }
}

test('ai assistant config: read, save with csrf, clear key, test and quick setup', async () => {
  backendClient.clearCsrfToken()
  const mock = mockFetch([
    jsonResponse(200, configView),
    jsonResponse(200, { token: 'token-csrf' }),
    jsonResponse(200, configView),
    jsonResponse(200, { ...configView, hasKey: false }),
    jsonResponse(200, { ok: true, latencyMs: 420, model: 'deepseek-chat', message: '连接成功' }),
    jsonResponse(200, {
      config: configView,
      test: { ok: true, latencyMs: 380, model: 'deepseek-reasoner', message: '连接成功' }
    }),
    jsonResponse(200, {
      config: configView,
      test: { ok: true, latencyMs: 360, model: 'deepseek-chat', message: '连接成功' }
    })
  ])

  try {
    const config = await aiAssistantGateway.getConfig()
    assert.equal(config.provider, 'deepseek')
    assert.equal(mock.requests[0].url.endsWith('/admin/ai-assistant/config'), true)
    assert.equal(mock.requests[0].options.method, 'GET')

    const payload = { provider: 'deepseek', baseUrl: 'https://api.deepseek.com', model: 'deepseek-chat', apiKey: 'sk-test' }
    await aiAssistantGateway.saveConfig(payload)
    assert.equal(mock.requests[1].url.includes('/csrf'), true)
    assert.equal(mock.requests[2].url.endsWith('/admin/ai-assistant/config'), true)
    assert.equal(mock.requests[2].options.method, 'PUT')
    assert.equal(mock.requests[2].options.headers['X-CSRF-TOKEN'], 'token-csrf')
    assert.equal(mock.requests[2].options.body, JSON.stringify(payload))

    const cleared = await aiAssistantGateway.clearApiKey()
    assert.equal(cleared.hasKey, false)
    assert.equal(mock.requests[3].url.endsWith('/admin/ai-assistant/config/key'), true)
    assert.equal(mock.requests[3].options.method, 'DELETE')

    const test = await aiAssistantGateway.testConnection()
    assert.equal(test.ok, true)
    assert.equal(mock.requests[4].url.endsWith('/admin/ai-assistant/config/test'), true)
    assert.equal(mock.requests[4].options.method, 'POST')

    const quick = await aiAssistantGateway.quickSetup('deepseek', { apiKey: 'sk-test', model: 'deepseek-reasoner' })
    assert.equal(quick.test.model, 'deepseek-reasoner')
    assert.equal(mock.requests[5].url.endsWith('/admin/ai-assistant/config/presets/deepseek/quick-setup'), true)
    assert.equal(mock.requests[5].options.method, 'POST')
    assert.equal(mock.requests[5].options.body, JSON.stringify({ apiKey: 'sk-test', model: 'deepseek-reasoner' }))

    // 未传字段不进请求体，避免把空 API Key 覆盖到服务端
    const quickDefault = await aiAssistantGateway.quickSetup('deepseek')
    assert.equal(quickDefault.test.model, 'deepseek-chat')
    assert.equal(mock.requests[6].url.endsWith('/admin/ai-assistant/config/presets/deepseek/quick-setup'), true)
    assert.equal(mock.requests[6].options.body, JSON.stringify({}))
  } finally {
    mock.restore()
    backendClient.clearCsrfToken()
  }
})

test('ai assistant tasks: courseware, grading queue, answer keys, report and jobs', async () => {
  backendClient.clearCsrfToken()
  const mock = mockFetch([
    jsonResponse(200, { token: 'token-csrf' }),
    jsonResponse(200, { jobId: 1, valid: true, saved: true, articleId: 9, validationErrors: [] }),
    jsonResponse(200, { total: 1, items: [{ submissionId: 1, questionId: 'q1', learnerId: 3 }] }),
    jsonResponse(200, { total: 0, items: [] }),
    jsonResponse(200, { jobId: 2, apply: false, graded: 1, failed: 0, remaining: 0, items: [] }),
    jsonResponse(200, { jobId: 3, articleId: 9, generated: 4, applied: true, items: [], message: 'ok' }),
    jsonResponse(200, { jobId: 4, learnerId: 3, learnerUsername: 'student', report: '点评' }),
    jsonResponse(200, { usage: { totalJobs: 4, succeededJobs: 3, failedJobs: 1, totalTokens: 1200, jobs7d: 2 }, jobs: [] })
  ])

  try {
    const courseware = await aiAssistantGateway.organizeCourseware({
      mode: 'material',
      title: '定语从句',
      subject: '英语',
      logicalPath: '英语/定语从句.md',
      questionCount: 4,
      sourceText: '# 定语从句',
      save: true
    })
    assert.equal(courseware.saved, true)
    assert.equal(mock.requests[0].url.includes('/csrf'), true)
    assert.equal(mock.requests[1].url.endsWith('/admin/ai-assistant/tasks/courseware'), true)
    assert.equal(mock.requests[1].options.method, 'POST')
    assert.equal(mock.requests[1].options.headers['X-CSRF-TOKEN'], 'token-csrf')

    const queue = await aiAssistantGateway.reviewQueue({ learnerId: 3, limit: 20 })
    assert.equal(queue.total, 1)
    assert.equal(mock.requests[2].url.includes('/admin/ai-assistant/review-queue?learnerId=3&limit=20'), true)
    assert.equal(mock.requests[2].options.method, 'GET')

    await aiAssistantGateway.reviewQueue()
    assert.equal(mock.requests[3].url.endsWith('/admin/ai-assistant/review-queue'), true)

    await aiAssistantGateway.autoGrade({ learnerId: 3, limit: 5, apply: false })
    assert.equal(mock.requests[4].url.endsWith('/admin/ai-assistant/tasks/auto-grade'), true)
    assert.equal(mock.requests[4].options.body, JSON.stringify({ learnerId: 3, limit: 5, apply: false }))

    await aiAssistantGateway.generateAnswerKeys({ articleId: 9, overwrite: false, apply: true })
    assert.equal(mock.requests[5].url.endsWith('/admin/ai-assistant/tasks/answer-keys'), true)
    assert.equal(mock.requests[5].options.body, JSON.stringify({ articleId: 9, overwrite: false, apply: true }))

    const report = await aiAssistantGateway.learnerReport(3)
    assert.equal(report.report, '点评')
    assert.equal(mock.requests[6].url.endsWith('/admin/ai-assistant/tasks/learner-report'), true)
    assert.equal(mock.requests[6].options.body, JSON.stringify({ learnerId: 3 }))

    const jobs = await aiAssistantGateway.jobs(30)
    assert.equal(jobs.usage.totalJobs, 4)
    assert.equal(mock.requests[7].url.endsWith('/admin/ai-assistant/jobs?limit=30'), true)
    assert.equal(mock.requests[7].options.method, 'GET')
  } finally {
    mock.restore()
    backendClient.clearCsrfToken()
  }
})

test('ai assistant validation errors keep field level reasons', async () => {
  backendClient.clearCsrfToken()
  const mock = mockFetch([
    jsonResponse(200, { token: 'token-csrf' }),
    jsonResponse(400, {
      code: 'assistant_validation_failed',
      detail: '请求参数有误',
      errors: ['sourceText 不能为空', 'title 过长']
    })
  ])

  try {
    await assert.rejects(
      () => aiAssistantGateway.organizeCourseware({ mode: 'material', title: '', sourceText: '' }),
      error => {
        assert.equal(error.name, 'BackendGatewayError')
        assert.equal(error.code, 'assistant_validation_failed')
        assert.equal(error.status, 400)
        assert.deepEqual(error.errors, ['sourceText 不能为空', 'title 过长'])
        return true
      }
    )
  } finally {
    mock.restore()
    backendClient.clearCsrfToken()
  }
})