<!-- src/views/admin/AdminProfileView.vue -->
<template>
  <div class="admin-page">
    <section class="panel profile-card">
      <span class="avatar profile-card__avatar" aria-hidden="true">{{ userInitial }}</span>
      <div class="profile-card__main">
        <h2 class="profile-card__name">{{ authStore.username }}</h2>
        <div class="profile-card__chips">
          <span class="chip chip--coral"><i class="fas fa-shield-halved" aria-hidden="true"></i> 管理员</span>
          <span class="chip"><i class="fas fa-hashtag" aria-hidden="true"></i> 账户 ID · {{ accountId ?? '—' }}</span>
        </div>
      </div>
    </section>

    <section class="panel panel--pad claim-panel">
      <div class="section-head">
        <div>
          <h2 class="section-title">我负责的内容</h2>
        </div>
        <router-link to="/admin/courseware" class="btn btn--soft btn--sm">
          <i class="fas fa-book-open" aria-hidden="true"></i> 管理课件
        </router-link>
      </div>

      <div class="claim-grid">
        <article class="claim-item claim-item--lime">
          <p class="claim-item__value">{{ subjectCount }}</p>
          <p class="claim-item__label">学科</p>
        </article>
        <article class="claim-item claim-item--sky">
          <p class="claim-item__value">{{ articleCount }}</p>
          <p class="claim-item__label">课件</p>
        </article>
      </div>

      <div v-if="subjects.length" class="claim-subjects">
        <span v-for="subject in subjects" :key="subject" class="chip chip--lime">{{ subject }}</span>
      </div>
      <p v-else class="claim-empty">
        还没有可管理的课件。
      </p>
    </section>

    <section class="panel panel--pad token-panel">
      <div class="section-head">
        <div>
          <h2 class="section-title">Agent 接入令牌</h2>
          <p class="token-intro">
            把令牌交给 AI Agent，就能直接把整理好的课件上传到你的课件库；令牌只能访问你自己的课件，可随时吊销，修改密码后全部失效。
          </p>
        </div>
        <router-link to="/admin/guide#agent" class="btn btn--warm btn--sm">
          <i class="fas fa-graduation-cap" aria-hidden="true"></i> 图文操作指南
        </router-link>
      </div>

      <form class="token-form" @submit.prevent="handleCreateToken">
        <input
          v-model.trim="tokenName"
          class="input token-form__name"
          type="text"
          maxlength="60"
          placeholder="令牌名称，例如：课件上传 Agent"
          aria-label="令牌名称"
        />
        <select v-model.number="tokenExpiresInDays" class="input token-form__select" aria-label="有效期">
          <option :value="7">7 天</option>
          <option :value="30">30 天</option>
          <option :value="90">90 天</option>
        </select>
        <button type="submit" class="btn btn--primary btn--sm" :disabled="creatingToken || !tokenName">
          <i class="fas" :class="creatingToken ? 'fa-circle-notch fa-spin' : 'fa-plus'" aria-hidden="true"></i>
          {{ creatingToken ? '创建中…' : '创建令牌' }}
        </button>
      </form>

      <p v-if="tokenError" class="token-error" role="alert">{{ tokenError }}</p>

      <div v-if="createdToken" class="token-created">
        <p class="token-created__title">
          <i class="fas fa-triangle-exclamation" aria-hidden="true"></i>
          令牌只显示这一次，请立即复制保存：
        </p>
        <code class="token-created__value">{{ createdToken.token }}</code>
        <div class="action-row">
          <button type="button" class="btn btn--soft btn--sm" @click="handleCopyToken">
            <i class="fas" :class="copiedToken ? 'fa-check' : 'fa-copy'" aria-hidden="true"></i>
            {{ copiedToken ? '已复制' : '复制令牌' }}
          </button>
          <button type="button" class="btn btn--soft btn--sm" @click="dismissCreatedToken">我已保存</button>
        </div>
        <p class="token-created__hint">
          用法：Agent 请求时带 <code>Authorization: Bearer &lt;令牌&gt;</code>；接口清单见项目文档
          <code>docs/agent-courseware-api.md</code>，命令行工具可设置环境变量 <code>TUTOR_API_TOKEN</code>。
        </p>
      </div>

      <p v-if="loadingTokens" class="claim-empty">令牌加载中…</p>
      <p v-else-if="!tokens.length" class="claim-empty">
        还没有令牌。创建一个交给 Agent，就不用再在网页上手动上传了。
      </p>
      <ul v-else class="token-list">
        <li v-for="token in tokens" :key="token.id" class="token-item">
          <div class="token-item__main">
            <p class="token-item__name">{{ token.name }}</p>
            <p class="token-item__meta">
              <code>{{ token.hint }}</code>
              <span class="token-status" :class="`token-status--${token.status}`">{{ tokenStatusLabel(token.status) }}</span>
              <span>到期 {{ formatTokenTime(token.expiresAt) }}</span>
              <span v-if="token.lastUsedAt">最近使用 {{ formatTokenTime(token.lastUsedAt) }}</span>
            </p>
          </div>
          <button
            v-if="token.status === 'active'"
            type="button"
            class="btn btn--soft btn--sm"
            :disabled="revokingTokenId === token.id"
            @click="handleRevokeToken(token)"
          >
            {{ revokingTokenId === token.id ? '吊销中…' : '吊销' }}
          </button>
        </li>
      </ul>
    </section>

    <section class="panel panel--pad action-panel">
      <div class="section-head">
        <div>
          <h2 class="section-title">账户与入口</h2>
        </div>
      </div>
      <div class="action-row">
        <router-link to="/settings/password" class="btn btn--soft">
          <i class="fas fa-key" aria-hidden="true"></i> 修改密码
        </router-link>
        <button type="button" class="btn btn--primary" :disabled="loggingOut" @click="handleLogout">
          <i class="fas" :class="loggingOut ? 'fa-circle-notch fa-spin' : 'fa-arrow-right-from-bracket'"
            aria-hidden="true"></i>
          {{ loggingOut ? '退出中…' : '退出登录' }}
        </button>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { apiTokenGateway } from '@/gateways/apiTokenGateway'
import { useAuthStore } from '@/stores/authStore'
import { useCoursewareStore } from '@/stores/coursewareStore'

const router = useRouter()
const authStore = useAuthStore()
const coursewareStore = useCoursewareStore()

const loggingOut = ref(false)

const tokens = ref([])
const loadingTokens = ref(false)
const tokenName = ref('')
const tokenExpiresInDays = ref(30)
const creatingToken = ref(false)
const tokenError = ref('')
const createdToken = ref(null)
const copiedToken = ref(false)
const revokingTokenId = ref(null)

const accountId = computed(() => authStore.currentUser?.accountId ?? null)
const userInitial = computed(() => (authStore.username || 'A').slice(0, 1).toUpperCase())
const subjects = computed(() => coursewareStore.visibleSubjects || [])
const subjectCount = computed(() => subjects.value.length)
// 课件数直接用数据库清单里的可见篇目。
const articleCount = computed(() => {
  const ids = coursewareStore.visibleArticleIds
  return ids instanceof Set ? ids.size : 0
})

function tokenStatusLabel(status) {
  if (status === 'active') return '有效'
  if (status === 'expired') return '已过期'
  if (status === 'revoked') return '已吊销'
  return status || '未知'
}

function formatTokenTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return date.toLocaleString('zh-CN', { year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' })
}

async function loadTokens() {
  loadingTokens.value = true
  try {
    const payload = await apiTokenGateway.list()
    tokens.value = Array.isArray(payload?.items) ? payload.items : []
  } catch (error) {
    tokenError.value = error?.message || '令牌列表加载失败'
  } finally {
    loadingTokens.value = false
  }
}

async function handleCreateToken() {
  if (creatingToken.value || !tokenName.value) return
  creatingToken.value = true
  tokenError.value = ''
  copiedToken.value = false
  try {
    const payload = await apiTokenGateway.create({
      name: tokenName.value,
      expiresInDays: tokenExpiresInDays.value
    })
    createdToken.value = payload
    tokenName.value = ''
    await loadTokens()
  } catch (error) {
    tokenError.value = error?.message || '令牌创建失败'
  } finally {
    creatingToken.value = false
  }
}

async function handleCopyToken() {
  if (!createdToken.value?.token) return
  try {
    await navigator.clipboard.writeText(createdToken.value.token)
    copiedToken.value = true
  } catch {
    tokenError.value = '浏览器不允许自动复制，请手动选中令牌复制'
  }
}

function dismissCreatedToken() {
  createdToken.value = null
  copiedToken.value = false
}

async function handleRevokeToken(token) {
  if (revokingTokenId.value != null) return
  if (!window.confirm(`确定吊销令牌“${token.name}”吗？使用它的 Agent 会立即无法上传。`)) return
  revokingTokenId.value = token.id
  tokenError.value = ''
  try {
    await apiTokenGateway.revoke(token.id)
    await loadTokens()
  } catch (error) {
    tokenError.value = error?.message || '令牌吊销失败'
  } finally {
    revokingTokenId.value = null
  }
}

onMounted(loadTokens)

async function handleLogout() {
  if (loggingOut.value) return
  loggingOut.value = true
  try {
    await authStore.logout()
  } finally {
    loggingOut.value = false
    await router.push('/')
  }
}
</script>

<style scoped>
.admin-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.profile-card {
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 24px;
  border-radius: var(--r-lg);
}

.profile-card__avatar {
  width: 64px;
  height: 64px;
  font-size: 1.4rem;
  background: var(--butter);
  box-shadow: 3px 3px 0 var(--ink);
  flex-shrink: 0;
}

.profile-card__main {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
}

.profile-card__name {
  font-size: 1.5rem;
  letter-spacing: -0.02em;
  word-break: break-all;
}

.profile-card__chips {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.section-title {
  font-size: 1.1rem;
}

.claim-panel,
.action-panel,
.token-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.token-intro {
  margin-top: 6px;
  font-size: 0.84rem;
  line-height: 1.6;
  color: var(--text-3);
}

.token-form {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.token-form__name {
  flex: 1 1 220px;
  min-width: 0;
}

.token-form__select {
  flex: 0 0 auto;
  width: 110px;
}

.token-error {
  padding: 10px 12px;
  border: 1.5px solid var(--ink);
  border-radius: var(--r-sm, 10px);
  background: #ffe3dc;
  font-size: 0.84rem;
  font-weight: 700;
  color: var(--ink);
}

.token-created {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px;
  border: 1.5px solid var(--ink);
  border-radius: var(--r-md);
  background: var(--butter);
  box-shadow: 3px 3px 0 var(--ink);
}

.token-created__title {
  font-size: 0.86rem;
  font-weight: 800;
  color: var(--ink);
}

.token-created__value {
  display: block;
  padding: 10px 12px;
  border: 1.5px solid var(--ink);
  border-radius: 8px;
  background: #fff;
  font-family: var(--font-mono, ui-monospace, SFMono-Regular, Menlo, Consolas, monospace);
  font-size: 0.82rem;
  word-break: break-all;
  user-select: all;
}

.token-created__hint {
  font-size: 0.78rem;
  line-height: 1.6;
  color: var(--ink);
}

.token-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.token-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border: 1.5px solid var(--ink);
  border-radius: var(--r-md);
  background: #fff;
}

.token-item__main {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.token-item__name {
  font-size: 0.92rem;
  font-weight: 800;
  color: var(--ink);
  word-break: break-all;
}

.token-item__meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 0.78rem;
  color: var(--text-3);
}

.token-item__meta code {
  padding: 1px 6px;
  border-radius: 6px;
  background: var(--paper, #f5f1e6);
  color: var(--ink);
}

.token-status {
  padding: 1px 8px;
  border: 1px solid var(--ink);
  border-radius: 999px;
  font-size: 0.72rem;
  font-weight: 800;
  color: var(--ink);
}

.token-status--active { background: var(--lime); }
.token-status--expired { background: var(--butter); }
.token-status--revoked { background: #e6e1d6; color: var(--text-3); }

.claim-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.claim-item {
  padding: 18px 20px;
  border: 1.5px solid var(--ink);
  border-radius: var(--r-md);
  box-shadow: 3px 3px 0 var(--ink);
}

.claim-item--lime { background: var(--lime); }
.claim-item--sky { background: var(--sky); }
.claim-item--amber { background: var(--butter); }

.claim-item__value {
  font-family: var(--font-display);
  font-size: 2rem;
  font-weight: 800;
  line-height: 1;
  letter-spacing: -0.04em;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.claim-item__label {
  margin-top: 8px;
  font-size: 0.8rem;
  font-weight: 700;
  color: var(--ink);
}

.claim-subjects {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.claim-empty {
  font-size: 0.86rem;
  color: var(--text-3);
}

.action-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

@media (max-width: 768px) {
  .profile-card {
    padding: 18px;
    gap: 14px;
  }

  .profile-card__avatar {
    width: 52px;
    height: 52px;
    font-size: 1.15rem;
  }

  .profile-card__name {
    font-size: 1.25rem;
  }

  .claim-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }

  .claim-item {
    padding: 14px;
  }

  .claim-item__value {
    font-size: 1.6rem;
  }

  .claim-item__label {
    font-size: 0.72rem;
  }

  .action-row .btn {
    flex: 1 1 auto;
  }

  .token-item {
    flex-direction: column;
    align-items: stretch;
  }

  .token-form__name,
  .token-form__select {
    flex: 1 1 100%;
    width: 100%;
  }
}
</style>
