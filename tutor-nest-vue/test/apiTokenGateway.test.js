import assert from 'node:assert/strict'
import test from 'node:test'

import { backendClient } from '../src/gateways/backendClient.js'
import { apiTokenGateway } from '../src/gateways/apiTokenGateway.js'

test('api token gateway lists, creates with csrf and revokes tokens', async () => {
  backendClient.clearCsrfToken()
  const requests = []
  const responses = [
    jsonResponse(200, {
      items: [
        {
          id: 4,
          name: '课件 Agent',
          hint: 'tbt_pat_ABCD…9876',
          scopes: ['courseware'],
          createdAt: '2026-12-21T02:00:00Z',
          expiresAt: '2027-01-20T02:00:00Z',
          lastUsedAt: null,
          revokedAt: null,
          status: 'active'
        }
      ]
    }),
    jsonResponse(200, { token: 'token-csrf' }),
    jsonResponse(201, {
      id: 5,
      name: '课件 Agent',
      token: 'tbt_pat_secret',
      hint: 'tbt_pat_secr…cret',
      scopes: ['courseware'],
      expiresAt: '2027-01-20T02:00:00Z',
      createdAt: '2026-12-21T02:00:00Z'
    }),
    jsonResponse(204, null)
  ]
  const originalFetch = globalThis.fetch
  globalThis.fetch = async (url, options) => {
    requests.push({ url, options })
    return responses.shift()
  }

  try {
    const tokens = await apiTokenGateway.list()
    assert.equal(tokens.items[0].status, 'active')
    assert.equal(requests[0].url.endsWith('/admin/api-tokens'), true)
    assert.equal(requests[0].options.method, 'GET')

    const created = await apiTokenGateway.create({ name: '课件 Agent', expiresInDays: 30 })
    assert.equal(created.token, 'tbt_pat_secret')
    assert.equal(requests[2].url.endsWith('/admin/api-tokens'), true)
    assert.equal(requests[2].options.method, 'POST')
    assert.equal(requests[2].options.headers['X-CSRF-TOKEN'], 'token-csrf')
    assert.equal(requests[2].options.body, JSON.stringify({ name: '课件 Agent', expiresInDays: 30 }))

    await apiTokenGateway.revoke(5)
    assert.equal(requests[3].url.endsWith('/admin/api-tokens/5'), true)
    assert.equal(requests[3].options.method, 'DELETE')
  } finally {
    globalThis.fetch = originalFetch
    backendClient.clearCsrfToken()
  }
})

function jsonResponse(status, body) {
  return new Response(body === null ? null : JSON.stringify(body), {
    status,
    headers: body === null ? {} : { 'Content-Type': 'application/json' }
  })
}