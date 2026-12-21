// src/utils/guideProgress.js
// 上传指南的本地完成进度：只存在浏览器 localStorage，不依赖 Vue / Pinia，便于 node:test 直接覆盖。

export const GUIDE_STORAGE_KEY = 'nest:guide-progress'

export const MANUAL_STEP_IDS = Object.freeze([
  'manual-open',
  'manual-new',
  'manual-write',
  'manual-save',
  'manual-answers'
])

export const AGENT_STEP_IDS = Object.freeze([
  'agent-token',
  'agent-handoff',
  'agent-upload',
  'agent-verify'
])

export const GUIDE_STEP_IDS = Object.freeze([...MANUAL_STEP_IDS, ...AGENT_STEP_IDS])

const KNOWN_IDS = new Set(GUIDE_STEP_IDS)

/** 去重、过滤未知步骤，并按固定步骤顺序输出。 */
export function normalizeGuideProgress(value) {
  const input = Array.isArray(value) ? value : []
  const picked = new Set(input.filter(id => KNOWN_IDS.has(id)))
  return GUIDE_STEP_IDS.filter(id => picked.has(id))
}

/** storage 可以是 localStorage，也可以是任何带 getItem/setItem 的对象；异常时退回空进度。 */
export function loadGuideProgress(storage = globalThis.localStorage) {
  if (!storage || typeof storage.getItem !== 'function') return []
  try {
    const raw = storage.getItem(GUIDE_STORAGE_KEY)
    if (!raw) return []
    return normalizeGuideProgress(JSON.parse(raw))
  } catch {
    return []
  }
}

export function saveGuideProgress(storage, ids) {
  const next = normalizeGuideProgress(ids)
  if (storage && typeof storage.setItem === 'function') {
    try {
      storage.setItem(GUIDE_STORAGE_KEY, JSON.stringify(next))
    } catch {
      // 隐私模式或配额已满：进度只在本次会话内保留，不影响指南浏览
    }
  }
  return next
}

export function toggleGuideStep(ids, stepId) {
  if (!KNOWN_IDS.has(stepId)) return normalizeGuideProgress(ids)
  const picked = new Set(normalizeGuideProgress(ids))
  if (picked.has(stepId)) picked.delete(stepId)
  else picked.add(stepId)
  return GUIDE_STEP_IDS.filter(id => picked.has(id))
}

/** 返回指定范围内的已完成数量与总数量；不传 steps 时按全部步骤统计。 */
export function guideProgressCount(ids, steps = GUIDE_STEP_IDS) {
  const picked = new Set(normalizeGuideProgress(ids))
  const scope = steps.filter(id => KNOWN_IDS.has(id))
  return {
    done: scope.filter(id => picked.has(id)).length,
    total: scope.length
  }
}