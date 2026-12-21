import { backendClient } from './backendClient.js'

/** 教师接入令牌（Agent 上传课件用）：仅管理员会话可调用。 */
export const apiTokenGateway = {
  list() {
    return backendClient.request('/admin/api-tokens')
  },
  create({ name, expiresInDays }) {
    const body = { name }
    if (expiresInDays != null) body.expiresInDays = expiresInDays
    return backendClient.request('/admin/api-tokens', { method: 'POST', body })
  },
  revoke(tokenId) {
    return backendClient.request(`/admin/api-tokens/${tokenId}`, { method: 'DELETE' })
  }
}