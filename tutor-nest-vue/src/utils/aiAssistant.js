/** AI 助教页面的纯函数工具：展示映射与格式化（便于单元测试）。 */

export const AI_TASK_TYPES = ['connection_test', 'courseware', 'auto_grade', 'answer_keys', 'learner_report']

export function taskTypeLabel(taskType) {
  switch (taskType) {
    case 'connection_test':
      return '连接测试'
    case 'courseware':
      return '课件整理'
    case 'auto_grade':
      return '自动批改'
    case 'answer_keys':
      return '参考答案'
    case 'learner_report':
      return '学情点评'
    default:
      return taskType || '任务'
  }
}

export function gradeResultLabel(result) {
  switch (result) {
    case 'correct':
      return '正确'
    case 'partial':
      return '半对'
    case 'wrong':
      return '错误'
    default:
      return '未判定'
  }
}

export function gradeResultTone(result) {
  switch (result) {
    case 'correct':
      return 'lime'
    case 'partial':
      return 'amber'
    case 'wrong':
      return 'coral'
    default:
      return 'soft'
  }
}

export function formatAiTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return date.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}

export function formatDuration(ms) {
  const value = Number(ms)
  if (!Number.isFinite(value) || value < 0) return '—'
  if (value < 1000) return `${Math.round(value)} ms`
  return `${(value / 1000).toFixed(value < 10000 ? 2 : 1)} s`
}

export function formatTokenCount(value) {
  const number = Number(value) || 0
  if (number >= 10000) return `${(number / 10000).toFixed(1)} 万`
  return String(number)
}

/** 把后端 Problem Details（含 errors 数组）整理为适合展示的文案。 */
export function describeAiError(error, fallback = '操作失败，请稍后重试') {
  const message = error?.message || fallback
  const errors = Array.isArray(error?.errors) ? error.errors.filter(Boolean) : []
  return { message, errors }
}

/** 依据服务端配置与表单输入，判断「保存配置」按钮是否可点。 */
export function canSaveConfig(form) {
  if (!form) return false
  const provider = String(form.provider || '').trim()
  const baseUrl = String(form.baseUrl || '').trim()
  const model = String(form.model || '').trim()
  return Boolean(provider && baseUrl && model)
}

/** 课件整理任务是否可提交（保存到课件时还要求学科与标题）。 */
export function canSubmitCourseware(form, limits = {}) {
  if (!form) return false
  const sourceText = String(form.sourceText || '').trim()
  const maxChars = Number(limits.maxInputChars) || 20000
  if (!sourceText || sourceText.length > maxChars) return false
  const mode = form.mode === 'normalize' ? 'normalize' : 'material'
  if (mode === 'material' && !String(form.title || '').trim()) return false
  if (form.save && !String(form.subject || '').trim()) return false
  if (form.save && mode === 'material' && !String(form.title || '').trim()) return false
  return true
}

/** 读取本地 .md / .txt 文件作为讲义内容（仅接受文本类文件，限制大小）。 */
export function readTextFile(file, maxBytes = 200 * 1024) {
  return new Promise((resolve, reject) => {
    if (!file) {
      reject(new Error('未选择文件'))
      return
    }
    if (file.size > maxBytes) {
      reject(new Error(`文件过大（上限 ${Math.round(maxBytes / 1024)} KB），请拆分后再上传`))
      return
    }
    if (!/\.(md|markdown|txt)$/i.test(file.name || '')) {
      reject(new Error('仅支持 .md、.markdown 或 .txt 文本文件'))
      return
    }
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || ''))
    reader.onerror = () => reject(new Error('文件读取失败，请重试'))
    reader.readAsText(file, 'utf-8')
  })
}

export function defaultQuickModel(preset) {
  if (!preset) return ''
  if (preset.defaultModel) return preset.defaultModel
  const first = Array.isArray(preset.models) ? preset.models[0] : null
  return first?.id || ''
}