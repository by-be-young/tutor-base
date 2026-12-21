import test from 'node:test'
import assert from 'node:assert/strict'
import {
  AGENT_STEP_IDS,
  GUIDE_STEP_IDS,
  GUIDE_STORAGE_KEY,
  MANUAL_STEP_IDS,
  guideProgressCount,
  loadGuideProgress,
  normalizeGuideProgress,
  saveGuideProgress,
  toggleGuideStep
} from '../src/utils/guideProgress.js'

function memoryStorage(initial = null) {
  const map = new Map()
  if (initial !== null) map.set(GUIDE_STORAGE_KEY, initial)
  return {
    getItem(key) { return map.has(key) ? map.get(key) : null },
    setItem(key, value) { map.set(key, String(value)) }
  }
}

test('步骤清单：手动 5 步 + Agent 4 步，共 9 步且顺序固定', () => {
  assert.equal(MANUAL_STEP_IDS.length, 5)
  assert.equal(AGENT_STEP_IDS.length, 4)
  assert.equal(GUIDE_STEP_IDS.length, 9)
  assert.deepEqual([...GUIDE_STEP_IDS], [...MANUAL_STEP_IDS, ...AGENT_STEP_IDS])
  assert.equal(new Set(GUIDE_STEP_IDS).size, 9)
})

test('normalizeGuideProgress 过滤未知步骤、去重并按固定顺序排列', () => {
  const result = normalizeGuideProgress(['agent-upload', 'manual-new', 'agent-upload', 'bogus', 42, null])
  assert.deepEqual(result, ['manual-new', 'agent-upload'])
})

test('normalizeGuideProgress 对非数组输入返回空进度', () => {
  assert.deepEqual(normalizeGuideProgress(null), [])
  assert.deepEqual(normalizeGuideProgress('manual-new'), [])
  assert.deepEqual(normalizeGuideProgress({ length: 1 }), [])
})

test('保存后再读取能拿到同一份进度', () => {
  const storage = memoryStorage()
  const saved = saveGuideProgress(storage, ['manual-save', 'manual-open'])
  assert.deepEqual(saved, ['manual-open', 'manual-save'])
  assert.equal(storage.getItem(GUIDE_STORAGE_KEY), JSON.stringify(['manual-open', 'manual-save']))
  assert.deepEqual(loadGuideProgress(storage), ['manual-open', 'manual-save'])
})

test('存储内容损坏或缺失时读取返回空进度，不抛异常', () => {
  assert.deepEqual(loadGuideProgress(memoryStorage()), [])
  assert.deepEqual(loadGuideProgress(memoryStorage('{not-json')), [])
  assert.deepEqual(loadGuideProgress(memoryStorage('{"a":1}')), [])
  assert.deepEqual(loadGuideProgress(null), [])
})

test('存储不可写时不抛异常，仍返回规范化后的进度', () => {
  const broken = {
    getItem() { throw new Error('blocked') },
    setItem() { throw new Error('quota') }
  }
  assert.deepEqual(loadGuideProgress(broken), [])
  assert.deepEqual(saveGuideProgress(broken, ['agent-token']), ['agent-token'])
  assert.deepEqual(saveGuideProgress(null, ['agent-token']), ['agent-token'])
})

test('toggleGuideStep 勾选、取消勾选，未知步骤保持不变', () => {
  assert.deepEqual(toggleGuideStep([], 'manual-new'), ['manual-new'])
  assert.deepEqual(toggleGuideStep(['manual-new'], 'manual-new'), [])
  assert.deepEqual(toggleGuideStep(['agent-verify'], 'manual-open'), ['manual-open', 'agent-verify'])
  assert.deepEqual(toggleGuideStep(['manual-open'], 'not-a-step'), ['manual-open'])
})

test('guideProgressCount 按全部或单条路线统计', () => {
  const progress = ['manual-open', 'manual-new', 'agent-token', 'agent-upload']
  assert.deepEqual(guideProgressCount(progress), { done: 4, total: 9 })
  assert.deepEqual(guideProgressCount(progress, MANUAL_STEP_IDS), { done: 2, total: 5 })
  assert.deepEqual(guideProgressCount(progress, AGENT_STEP_IDS), { done: 2, total: 4 })
  assert.deepEqual(guideProgressCount([], AGENT_STEP_IDS), { done: 0, total: 4 })
})