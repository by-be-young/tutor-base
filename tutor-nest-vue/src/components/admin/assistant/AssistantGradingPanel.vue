<!-- src/components/admin/assistant/AssistantGradingPanel.vue -->
<template>
  <div class="ai-grading">
    <div v-if="!ready" class="ai-setup-hint panel panel--pad">
      <i class="fas fa-robot" aria-hidden="true"></i>
      <div>
        <p class="ai-setup-hint__title">还没有可用的 AI 模型</p>
        <p class="ai-setup-hint__text">先在「模型配置」中填写 API Key，或使用 DeepSeek 一键配置，然后回来批改学员的待批阅作答。</p>
      </div>
      <button type="button" class="btn btn--primary btn--sm" @click="emit('go-config')">去配置</button>
    </div>

    <section class="panel panel--pad">
      <div class="section-head">
        <div>
          <h2 class="section-title"><i class="fas fa-pen-nib" aria-hidden="true"></i> AI 自动批改</h2>
          <p class="section-note">
            读取你「我的课件」里的待批阅作答，由 AI 对照参考答案给出 正确 / 半对 / 错误 的判断与理由。可以先看建议再逐题采纳，也可以直接写入批阅结果（与批阅页的结果、错题本规则一致）。
          </p>
        </div>
        <button type="button" class="btn btn--soft btn--sm" :disabled="loadingQueue" @click="loadQueue">
          <i class="fas" :class="loadingQueue ? 'fa-circle-notch fa-spin' : 'fa-rotate'" aria-hidden="true"></i>
          {{ loadingQueue ? '刷新中…' : '刷新待批阅' }}
        </button>
      </div>

      <div class="ai-controls">
        <label class="ai-control">
          <span class="field-label">学员范围</span>
          <select v-model="learnerFilter" class="select" aria-label="学员范围" @change="loadQueue">
            <option value="">全部我的学员</option>
            <option v-for="learner in mineLearners" :key="learner.id" :value="String(learner.id)">
              {{ learner.username }}
            </option>
          </select>
        </label>

        <label class="ai-control ai-control--sm">
          <span class="field-label">本次批改题数</span>
          <select v-model.number="batchLimit" class="select" aria-label="本次批改题数">
            <option v-for="count in limitChoices" :key="count" :value="count">{{ count }} 题</option>
          </select>
        </label>

        <label class="ai-apply-toggle">
          <input v-model="applyDirectly" type="checkbox" />
          <span>直接写入批阅结果</span>
        </label>
      </div>
      <p class="ai-apply-note">
        {{ applyDirectly
          ? '将直接写入批阅结果并触发对应的错题本规则，请确认后再执行。'
          : '只返回 AI 建议，不修改学员数据；批改后你可以逐题点「采纳」写入。' }}
      </p>

      <div v-if="errorMessage || errorList.length" class="ai-error" role="alert">
        <p class="ai-error__title"><i class="fas fa-triangle-exclamation" aria-hidden="true"></i> {{ errorMessage }}</p>
        <ul v-if="errorList.length" class="ai-error__list">
          <li v-for="(item, index) in errorList" :key="index">{{ item }}</li>
        </ul>
      </div>

      <div class="ai-actions">
        <button type="button" class="btn btn--primary" :disabled="batchBusy || loadingQueue || !queue.items.length || !ready"
          @click="handleGrade">
          <i class="fas" :class="batchBusy ? 'fa-circle-notch fa-spin' : 'fa-wand-magic-sparkles'" aria-hidden="true"></i>
          {{ batchBusy ? `AI 正在批改 ${batchLimit} 题…` : applyDirectly ? `AI 批改并写入（${Math.min(batchLimit, queue.items.length)} 题）` : `AI 批改（${Math.min(batchLimit, queue.items.length)} 题）` }}
        </button>
        <span v-if="batchBusy" class="ai-busy-note">会逐题调用模型，通常每题 3~8 秒，请稍候。</span>
      </div>
    </section>

    <section v-if="result" class="panel panel--pad ai-batch-result">
      <div class="section-head">
        <div>
          <h2 class="section-title"><i class="fas fa-clipboard-check" aria-hidden="true"></i> 本次批改结果</h2>
          <p class="section-note">
            共 {{ result.items.length }} 题：成功 {{ result.graded }} 题 · 失败 {{ result.failed }} 题 · 剩余待批阅 {{ result.remaining }} 题
            <template v-if="result.model"> · 模型 {{ result.model }}</template>
            · 耗时 {{ formatDuration(result.durationMs) }}
          </p>
        </div>
        <span class="chip" :class="result.apply ? 'chip--lime' : 'chip--amber'">
          {{ result.apply ? '已写入批阅结果' : '仅建议，未写入' }}
        </span>
      </div>
      <ul class="ai-result-list">
        <li v-for="item in result.items" :key="item.submissionId" class="ai-result-item">
          <div class="ai-result-item__meta">
            <span class="chip chip--cyan">{{ item.learnerUsername }}</span>
            <span class="ai-result-item__title">{{ item.articleTitle }} · 第 {{ item.questionId }} 题</span>
          </div>
          <template v-if="item.result && !item.error">
            <span class="chip" :class="`chip--${gradeResultTone(item.result)}`">{{ gradeResultLabel(item.result) }}</span>
            <span class="ai-result-item__confidence">置信度 {{ Math.round((item.confidence || 0) * 100) }}%</span>
            <p class="ai-result-item__reason">{{ item.reason || 'AI 未给出理由' }}</p>
            <span v-if="item.applied" class="ai-result-item__state is-applied"><i class="fas fa-check" aria-hidden="true"></i> 已写入</span>
            <span v-else class="ai-result-item__state">未写入</span>
          </template>
          <template v-else>
            <span class="chip chip--coral">失败</span>
            <p class="ai-result-item__reason">{{ item.error || 'AI 判断失败' }}</p>
          </template>
        </li>
      </ul>
    </section>

    <section class="panel panel--pad">
      <div class="section-head">
        <div>
          <h2 class="section-title"><i class="fas fa-inbox" aria-hidden="true"></i> 待批阅队列</h2>
          <p class="section-note">共 {{ queue.total }} 题待批阅，下面显示最早的 {{ queue.items.length }} 题（已排除测试学员）。</p>
        </div>
      </div>

      <p v-if="loadingQueue && !queue.items.length" class="ai-empty">正在加载待批阅作答…</p>
      <div v-else-if="queueError" class="ai-error" role="alert">
        <p class="ai-error__title"><i class="fas fa-triangle-exclamation" aria-hidden="true"></i> {{ queueError }}</p>
      </div>
      <div v-else-if="!queue.items.length" class="ai-empty">
        <i class="fas fa-mug-hot" aria-hidden="true"></i>
        <p>当前没有待批阅的作答，学员新提交后会出现在这里。</p>
      </div>
      <ul v-else class="ai-queue">
        <li v-for="item in queue.items" :key="item.submissionId" class="ai-queue-item">
          <div class="ai-queue-item__head">
            <div class="ai-queue-item__who">
              <span class="chip chip--cyan"><i class="fas fa-user-graduate" aria-hidden="true"></i> {{ item.learnerUsername }}</span>
              <strong class="ai-queue-item__article">{{ item.articleTitle }}</strong>
              <span class="chip mono">第 {{ item.questionId }} 题</span>
            </div>
            <span class="ai-queue-item__time">提交于 {{ formatAiTime(item.submittedAt) }}</span>
          </div>

          <div class="ai-queue-item__stem">
            <p v-if="item.stem">{{ item.stem }}</p>
            <p v-else class="ai-muted">（题干快照为空，AI 将根据参考答案与学员作答判断）</p>
          </div>

          <div class="ai-queue-item__cols">
            <div class="ai-answer-box ai-answer-box--ref">
              <span class="ai-answer-box__label">参考答案</span>
              <p v-if="item.referenceAnswer" class="ai-answer-box__text">{{ item.referenceAnswer }}</p>
              <p v-else class="ai-muted">未填写参考答案</p>
            </div>
            <div class="ai-answer-box">
              <span class="ai-answer-box__label">学员作答</span>
              <p v-if="item.learnerAnswer" class="ai-answer-box__text">{{ item.learnerAnswer }}</p>
              <p v-else class="ai-muted">（空白未作答）</p>
            </div>
          </div>

          <div v-if="judgementOf(item)" class="ai-judgement">
            <template v-if="judgementOf(item).result && !judgementOf(item).error">
              <span class="chip" :class="`chip--${gradeResultTone(judgementOf(item).result)}`">
                AI 判断：{{ gradeResultLabel(judgementOf(item).result) }}
              </span>
              <span class="ai-result-item__confidence">置信度 {{ Math.round((judgementOf(item).confidence || 0) * 100) }}%</span>
              <p class="ai-judgement__reason">{{ judgementOf(item).reason }}</p>
              <span v-if="isWritten(item)" class="ai-result-item__state is-applied">
                <i class="fas fa-check" aria-hidden="true"></i> 已写入批阅结果
              </span>
              <button v-else type="button" class="btn btn--primary btn--sm" :disabled="adoptingId === item.submissionId"
                @click="adopt(item, judgementOf(item))">
                <i class="fas" :class="adoptingId === item.submissionId ? 'fa-circle-notch fa-spin' : 'fa-check'" aria-hidden="true"></i>
                {{ adoptingId === item.submissionId ? '写入中…' : '采纳该结果' }}
              </button>
            </template>
            <template v-else>
              <span class="chip chip--coral">AI 判断失败</span>
              <p class="ai-judgement__reason">{{ judgementOf(item).error }}</p>
            </template>
          </div>
        </li>
      </ul>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { aiAssistantGateway } from '@/gateways/aiAssistantGateway'
import { learningGateway } from '@/gateways/learningGateway'
import { useAdminStore } from '@/stores/adminStore'
import { useAuthStore } from '@/stores/authStore'
import { showToast } from '@/utils/toast'
import { claimState, isTestStudent } from '@/utils/adminStudents'
import {
  describeAiError,
  formatAiTime,
  formatDuration,
  gradeResultLabel,
  gradeResultTone
} from '@/utils/aiAssistant'

const props = defineProps({
  config: { type: Object, default: null }
})
const emit = defineEmits(['go-config'])

const adminStore = useAdminStore()
const authStore = useAuthStore()

const queue = ref({ total: 0, items: [] })
const loadingQueue = ref(false)
const queueError = ref('')
const learnerFilter = ref('')
const batchLimit = ref(3)
const applyDirectly = ref(false)
const batchBusy = ref(false)
const result = ref(null)
const errorMessage = ref('')
const errorList = ref([])
const adoptingId = ref(null)
const locallyWritten = ref({})

const ready = computed(() => Boolean(props.config?.ready))
const maxBatch = computed(() => Math.max(1, Number(props.config?.limits?.maxBatchSize) || 10))
const limitChoices = computed(() => {
  const base = [1, 2, 3, 5, 10]
  const choices = base.filter(value => value <= maxBatch.value)
  if (!choices.includes(maxBatch.value)) choices.push(maxBatch.value)
  return [...new Set(choices)].sort((a, b) => a - b)
})
const accountId = computed(() => authStore.currentUser?.accountId ?? null)
const mineLearners = computed(() => {
  const list = Array.isArray(adminStore.students) ? adminStore.students : []
  return list
    .filter(student => !isTestStudent(student) && claimState(student, accountId.value) === 'mine')
    .sort((a, b) => String(a.username || '').localeCompare(String(b.username || ''), 'zh-CN'))
})
const gradedById = computed(() => {
  const map = new Map()
  const items = result.value?.items || []
  for (const item of items) map.set(item.submissionId, item)
  return map
})

function judgementOf(item) {
  const judged = gradedById.value.get(item.submissionId)
  if (!judged) return null
  if (judged.error) return judged
  if (!judged.result) return null
  return judged
}

function isWritten(item) {
  if (locallyWritten.value[item.submissionId]) return true
  const judged = gradedById.value.get(item.submissionId)
  return Boolean(judged?.applied)
}

function captureError(error, fallback) {
  const described = describeAiError(error, fallback)
  errorMessage.value = described.message
  errorList.value = described.errors
}

async function loadQueue() {
  loadingQueue.value = true
  queueError.value = ''
  try {
    const payload = await aiAssistantGateway.reviewQueue({
      learnerId: learnerFilter.value || undefined,
      limit: Number(props.config?.limits?.queuePageSize) || 30
    })
    queue.value = {
      total: Number(payload?.total) || 0,
      items: Array.isArray(payload?.items) ? payload.items : []
    }
  } catch (error) {
    queueError.value = describeAiError(error, '待批阅队列加载失败').message
    queue.value = { total: 0, items: [] }
  } finally {
    loadingQueue.value = false
  }
}

async function ensureLearners() {
  if (adminStore.students?.length) return
  try {
    await adminStore.loadStudents()
  } catch {
    // 学员列表加载失败不影响批改全部待批阅
  }
}

async function handleGrade() {
  if (batchBusy.value) return
  if (applyDirectly.value) {
    const confirmed = window.confirm(
      `将直接为最早的 ${Math.min(batchLimit.value, queue.value.items.length)} 题写入 AI 批阅结果（并触发错题本规则），确定继续吗？`
    )
    if (!confirmed) return
  }
  batchBusy.value = true
  errorMessage.value = ''
  errorList.value = []
  try {
    const payload = await aiAssistantGateway.autoGrade({
      learnerId: learnerFilter.value ? Number(learnerFilter.value) : undefined,
      limit: Number(batchLimit.value),
      apply: applyDirectly.value
    })
    result.value = payload
    locallyWritten.value = {}
    for (const item of payload?.items || []) {
      if (item.applied) locallyWritten.value[item.submissionId] = true
    }
    showToast(payload?.apply ? `已批改并写入 ${payload.graded} 题` : `AI 已给出 ${payload?.graded || 0} 题批改建议`, 'success')
    await loadQueue()
  } catch (error) {
    captureError(error, 'AI 批改失败，请稍后重试')
    showToast(errorMessage.value, 'error')
  } finally {
    batchBusy.value = false
  }
}

async function adopt(item, judged) {
  if (adoptingId.value) return
  adoptingId.value = item.submissionId
  try {
    await learningGateway.review(item.articleId, item.learnerId, item.questionId, judged.result)
    locallyWritten.value = { ...locallyWritten.value, [item.submissionId]: true }
    showToast(`已采纳：第 ${item.questionId} 题判为「${gradeResultLabel(judged.result)}」`, 'success')
    await loadQueue()
  } catch (error) {
    showToast(describeAiError(error, '写入批阅结果失败').message, 'error')
  } finally {
    adoptingId.value = null
  }
}

onMounted(async () => {
  ensureLearners()
  await loadQueue()
})
</script>

<style scoped>
.ai-grading {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.ai-setup-hint {
  display: flex;
  align-items: center;
  gap: 14px;
  background: rgba(255, 241, 196, 0.6);
}

.ai-setup-hint > i {
  font-size: 1.4rem;
}

.ai-setup-hint > div {
  flex: 1;
  min-width: 0;
}

.ai-setup-hint__title {
  font-weight: 800;
  font-size: 0.9rem;
  color: var(--ink);
}

.ai-setup-hint__text {
  margin-top: 2px;
  font-size: 0.8rem;
  color: var(--text-2);
  line-height: 1.5;
}

.ai-controls {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 14px 18px;
  margin-top: 14px;
}

.ai-control {
  display: flex;
  flex-direction: column;
  gap: 5px;
  min-width: 180px;
}

.ai-control--sm {
  min-width: 120px;
}

.ai-apply-toggle {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 38px;
  padding: 0 12px;
  border-radius: 8px;
  border: 1.5px solid var(--ink);
  background: var(--paper-1);
  font-size: 0.82rem;
  font-weight: 700;
  color: var(--ink);
  cursor: pointer;
  user-select: none;
}

.ai-apply-toggle input {
  accent-color: var(--ink);
  width: 16px;
  height: 16px;
}

.ai-apply-note {
  margin-top: 10px;
  font-size: 0.78rem;
  color: var(--text-3);
  line-height: 1.5;
}

.ai-error {
  margin-top: 14px;
  padding: 11px 14px;
  border-radius: 10px;
  border: 1.5px solid var(--vermilion, #d63f2b);
  background: rgba(255, 200, 185, 0.5);
  font-size: 0.82rem;
  line-height: 1.55;
}

.ai-error__title {
  font-weight: 800;
}

.ai-error__list {
  margin: 6px 0 0 18px;
  list-style: disc;
}

.ai-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-top: 14px;
}

.ai-busy-note {
  font-size: 0.78rem;
  color: var(--text-3);
}

.ai-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 28px 12px;
  text-align: center;
  color: var(--text-3);
  font-size: 0.84rem;
}

.ai-empty i {
  font-size: 1.4rem;
}

.ai-result-list {
  margin: 12px 0 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ai-result-item {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 10px;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1.5px solid var(--ink);
  background: var(--paper-1);
  font-size: 0.8rem;
}

.ai-result-item__meta {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.ai-result-item__title {
  font-weight: 700;
  color: var(--ink);
}

.ai-result-item__confidence {
  font-family: var(--font-mono);
  font-size: 0.72rem;
  color: var(--text-3);
}

.ai-result-item__reason {
  flex: 1 1 220px;
  color: var(--text-2);
  line-height: 1.5;
}

.ai-result-item__state {
  font-size: 0.74rem;
  color: var(--text-3);
  white-space: nowrap;
}

.ai-result-item__state.is-applied {
  color: #2f8a3d;
  font-weight: 700;
}

.ai-queue {
  margin: 12px 0 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.ai-queue-item {
  padding: 14px;
  border-radius: 12px;
  border: 1.5px solid var(--ink);
  background: var(--paper-1);
  box-shadow: 2px 2px 0 rgba(28, 26, 20, 0.14);
}

.ai-queue-item__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.ai-queue-item__who {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.ai-queue-item__article {
  font-size: 0.88rem;
  color: var(--ink);
}

.ai-queue-item__time {
  font-family: var(--font-mono);
  font-size: 0.72rem;
  color: var(--text-3);
}

.ai-queue-item__stem {
  margin-top: 10px;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--paper-0);
  border: 1.5px dashed var(--line-strong, rgba(28, 26, 20, 0.35));
  font-size: 0.82rem;
  line-height: 1.6;
  color: var(--ink);
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 200px;
  overflow: auto;
}

.ai-queue-item__cols {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin-top: 10px;
}

.ai-answer-box {
  padding: 10px 12px;
  border-radius: 8px;
  border: 1.5px solid var(--ink);
  background: var(--paper-0);
  min-height: 58px;
}

.ai-answer-box--ref {
  background: rgba(255, 241, 196, 0.45);
}

.ai-answer-box__label {
  display: inline-block;
  font-size: 0.7rem;
  font-weight: 800;
  letter-spacing: 0.04em;
  color: var(--text-3);
  margin-bottom: 4px;
}

.ai-answer-box__text {
  font-size: 0.82rem;
  line-height: 1.55;
  color: var(--ink);
  white-space: pre-wrap;
  word-break: break-word;
}

.ai-muted {
  color: var(--text-3);
  font-size: 0.8rem;
}

.ai-judgement {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 10px;
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1.5px dashed var(--line-strong, rgba(28, 26, 20, 0.3));
}

.ai-judgement__reason {
  flex: 1 1 200px;
  font-size: 0.8rem;
  color: var(--text-2);
  line-height: 1.5;
}

@media (max-width: 720px) {
  .ai-queue-item__cols {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>