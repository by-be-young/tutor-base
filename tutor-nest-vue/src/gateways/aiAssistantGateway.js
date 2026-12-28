import { backendClient } from './backendClient.js'

/** AI 助教：模型配置（API Key 只写不读）、连接测试、四类任务与任务记录。 */
export const aiAssistantGateway = {
  getConfig() {
    return backendClient.request('/admin/ai-assistant/config')
  },
  saveConfig(payload) {
    return backendClient.request('/admin/ai-assistant/config', { method: 'PUT', body: payload })
  },
  clearApiKey() {
    return backendClient.request('/admin/ai-assistant/config/key', { method: 'DELETE' })
  },
  testConnection() {
    return backendClient.request('/admin/ai-assistant/config/test', { method: 'POST' })
  },
  /** 一键配置内置服务商（如 deepseek），保存后立即测试连通性。 */
  quickSetup(presetKey, { apiKey, model } = {}) {
    const body = {}
    if (apiKey) body.apiKey = apiKey
    if (model) body.model = model
    return backendClient.request(
      `/admin/ai-assistant/config/presets/${encodeURIComponent(presetKey)}/quick-setup`,
      { method: 'POST', body }
    )
  },
  organizeCourseware(payload) {
    return backendClient.request('/admin/ai-assistant/tasks/courseware', { method: 'POST', body: payload })
  },
  reviewQueue({ learnerId, limit } = {}) {
    const query = new URLSearchParams()
    if (learnerId != null && learnerId !== '') query.set('learnerId', String(learnerId))
    if (limit != null) query.set('limit', String(limit))
    const suffix = query.toString() ? `?${query.toString()}` : ''
    return backendClient.request(`/admin/ai-assistant/review-queue${suffix}`)
  },
  autoGrade(payload) {
    return backendClient.request('/admin/ai-assistant/tasks/auto-grade', { method: 'POST', body: payload })
  },
  generateAnswerKeys(payload) {
    return backendClient.request('/admin/ai-assistant/tasks/answer-keys', { method: 'POST', body: payload })
  },
  learnerReport(learnerId) {
    return backendClient.request('/admin/ai-assistant/tasks/learner-report', {
      method: 'POST',
      body: { learnerId }
    })
  },
  jobs(limit) {
    const suffix = limit != null ? `?limit=${encodeURIComponent(limit)}` : ''
    return backendClient.request(`/admin/ai-assistant/jobs${suffix}`)
  }
}