import assert from 'node:assert/strict'
import { spawn } from 'node:child_process'
import { createHash } from 'node:crypto'
import { mkdtempSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { createServer } from 'node:http'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'

const CLI = fileURLToPath(new URL('../scripts/courseware-cli.mjs', import.meta.url))
const SUBJECT = '高中化学'
const FIRST_PATH = `${SUBJECT}/第一课.md`
const MARKDOWN = '# 第一课\n\n::: question{#1}\n1 + 1 = ?\n:::\n'

test('courseware cli pushes a new subject with token and answers from v0', async () => {
  const workspace = mkdtempSync(join(tmpdir(), 'courseware-cli-'))
  const state = { published: false, version: 0, files: new Map() }
  const calls = []
  const server = createServer(async (req, res) => {
    const chunks = []
    for await (const chunk of req) chunks.push(chunk)
    const raw = Buffer.concat(chunks).toString('utf8')
    const call = {
      method: req.method,
      url: req.url,
      headers: req.headers,
      body: raw ? JSON.parse(raw) : null
    }
    calls.push(call)
    const send = (status, body) => {
      res.writeHead(status, body === null ? {} : { 'Content-Type': 'application/json' })
      res.end(body === null ? '' : JSON.stringify(body))
    }
    const url = new URL(req.url, 'http://127.0.0.1')

    if (url.pathname === '/api/v1/system/status') {
      return send(200, { status: 'ok' })
    }
    if (url.pathname === '/api/v1/admin/courseware/overview') {
      return send(200, { subjects: [{ subject: SUBJECT }] })
    }
    if (url.pathname === '/api/v1/admin/courseware/workspace/manifest') {
      if (!state.published) return send(404, { code: 'courseware_not_found' })
      return send(200, {
        version: state.version,
        entries: [...state.files.entries()].map(([logicalPath, markdown]) => ({
          logicalPath,
          contentHash: `sha256:${createHash('sha256').update(markdown, 'utf8').digest('hex')}`
        }))
      })
    }
    if (url.pathname === '/api/v1/admin/courseware/workspace/files') {
      if (!state.published) return send(404, { code: 'courseware_not_found' })
      return send(200, { files: Object.fromEntries(state.files) })
    }
    if (url.pathname === '/api/v1/admin/courseware/workspace/validate' && req.method === 'POST') {
      const body = call.body
      return send(200, {
        ok: true,
        currentVersion: state.version,
        errors: [],
        warnings: [],
        files: (body.files || []).map(file => ({
          logicalPath: file.logicalPath,
          questionCount: 1,
          answerCount: file.answers?.length || 0,
          warnings: []
        })),
        changedPaths: (body.files || []).map(file => file.logicalPath),
        deletedPaths: body.deletedPaths || []
      })
    }
    if (url.pathname === '/api/v1/admin/courseware/workspace/push' && req.method === 'POST') {
      const body = call.body
      assert.equal(body.baseVersion, 0)
      const files = body.files
      state.files = new Map(files.map(file => [file.logicalPath, file.markdown]))
      state.published = true
      state.version = 1
      return send(200, {
        version: 1,
        articleCount: files.length,
        changedCount: files.length,
        deletedCount: 0,
        changedPaths: files.map(file => file.logicalPath),
        deletedPaths: []
      })
    }
    return send(404, { code: 'not_found' })
  })
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  const base = `http://127.0.0.1:${server.address().port}/api/v1`
  const env = { ...process.env, TUTOR_API_BASE: base, TUTOR_API_TOKEN: 'tbt_pat_testtoken' }
  delete env.TUTOR_SESSION
  delete env.TUTOR_CSRF

  try {
    mkdirSync(join(workspace, SUBJECT), { recursive: true })
    writeFileSync(join(workspace, FIRST_PATH), MARKDOWN, 'utf8')
    writeFileSync(
      join(workspace, 'answers.json'),
      JSON.stringify({ [FIRST_PATH]: { 1: { answer: '2', autoGrade: true } } }),
      'utf8'
    )

    const doctor = await runCli(['doctor'], env)
    assert.equal(doctor.code, 0, doctor.stderr)
    assert.match(doctor.stdout, /令牌有效，可管理 1 个课件科目/)

    // 先单独预检：只调 validate，不发布
    const validate = await runCli(['validate', '--subject', SUBJECT, '--dir', workspace], env)
    assert.equal(validate.code, 0, validate.stderr)
    assert.match(validate.stdout, /预检通过/)
    const validateCall = calls.find(call => call.url.endsWith('/workspace/validate'))
    assert.equal(validateCall.body.files[0].logicalPath, FIRST_PATH)
    assert.equal(validateCall.body.baseVersion, 0)
    assert.ok(!calls.some(call => call.url.endsWith('/workspace/push')))

    // 新科目无需先 pull：直接 push 用 baseVersion=0 创建首版
    const push = await runCli(['push', '--subject', SUBJECT, '--dir', workspace], env)
    assert.equal(push.code, 0, push.stderr)
    assert.match(push.stdout, /已发布 v1/)
    const pushCall = calls.find(call => call.url.endsWith('/workspace/push'))
    assert.equal(pushCall.headers.authorization, 'Bearer tbt_pat_testtoken')
    assert.equal(pushCall.headers.cookie, undefined)
    assert.equal(pushCall.headers['x-csrf-token'], undefined)
    assert.equal(pushCall.body.subject, SUBJECT)
    assert.equal(pushCall.body.baseVersion, 0)
    assert.equal(pushCall.body.files.length, 1)
    assert.equal(pushCall.body.files[0].logicalPath, FIRST_PATH)
    assert.equal(pushCall.body.files[0].markdown, MARKDOWN)
    assert.deepEqual(pushCall.body.files[0].answers, [{ questionId: '1', answer: '2', autoGrade: true }])

    const persisted = JSON.parse(readFileSync(join(workspace, '.courseware-state.json'), 'utf8'))
    assert.equal(persisted.version, 1)

    const pull = await runCli(['pull', '--subject', SUBJECT, '--dir', workspace], env)
    assert.equal(pull.code, 0, pull.stderr)
    assert.match(pull.stdout, /未变 1 篇/)

    const status = await runCli(['status', '--subject', SUBJECT, '--dir', workspace], env)
    assert.equal(status.code, 0, status.stderr)
    assert.match(status.stdout, /没有差异/)

    const again = await runCli(['push', '--subject', SUBJECT, '--dir', workspace], env)
    assert.equal(again.code, 0, again.stderr)
    assert.match(again.stdout, /没有需要推送的变更/)

    // 改答案但不改正文：应只带 answers 推送
    writeFileSync(
      join(workspace, 'answers.json'),
      JSON.stringify({ [FIRST_PATH]: { 1: { answer: '二', autoGrade: false } } }),
      'utf8'
    )
    const dryRun = await runCli(['push', '--subject', SUBJECT, '--dir', workspace, '--dry-run'], env)
    assert.equal(dryRun.code, 0, dryRun.stderr)
    assert.match(dryRun.stdout, /含答案/)
    assert.match(dryRun.stdout, /预检通过/)
    assert.ok(calls.some(call => call.url.endsWith('/workspace/validate') && call.body.files[0].answers[0].answer === '二'))
  } finally {
    server.close()
    rmSync(workspace, { recursive: true, force: true })
  }
})

function runCli(args, env) {
  return new Promise((resolve, reject) => {
    const child = spawn(process.execPath, [CLI, ...args], { env })
    let stdout = ''
    let stderr = ''
    child.stdout.on('data', chunk => { stdout += chunk })
    child.stderr.on('data', chunk => { stderr += chunk })
    child.on('error', reject)
    child.on('close', code => resolve({ code, stdout, stderr }))
  })
}