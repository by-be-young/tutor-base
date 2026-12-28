<!-- src/components/admin/assistant/AssistantLearnerReportPanel.vue -->
<template>
  <div class="ai-report">
    <div v-if="!ready" class="ai-setup-hint panel panel--pad">
      <i class="fas fa-robot" aria-hidden="true"></i>
      <div>
        <p class="ai-setup-hint__title">还没有可用的 AI 模型</p>
        <p class="ai-setup-hint__text">先在「模型配置」中填写 API Key，或使用 DeepSeek 一键配置，再回来生成学情点评。</p>
      </div>
      <button type="button" class="btn btn--primary btn--sm" @click="emit('go-config')">去配置</button>
    </div>

    <section class="panel panel--pad">
      <div class="section-head">
        <div>
          <h2 class="section-title"><i class="fas fa-comment-dots" aria-hidden="true"></i> 学情点评</h2>
          <p class="section-note">
            基于学员的真实学习数据（积分等级、近 30 天签到与活跃、各学科提交进度、最近提交记录）生成一份阶段反馈，可直接复制发给学员或家长。
          </p>
        </div>
        <button type="button" class="btn btn--soft btn--sm" :disabled="loadingLearners" @click="loadLearners">
          <i class="fas" :class="loadingLearners ? 'fa-circle-notch fa-spin' : 'fa-rotate'" aria-hidden="true"></i>
          {{ loadingLearners ? '加载中…' : '刷新学员' }}
        </button>
      </div>

      <p v-if="!loadingLearners && !mineLearners.length" class="ai-empty">
        <i class="fas fa-user-group" aria-hidden="true"></i>
        还没有你认领的学员。请先到「学员」页认领学员并授权课件，再回来生成学情点评。
      </p>

      <template v-else>
        <div class="ai-form">
          <label class="field">
            <span class="field-label">选择学员</span>
            <select v-model="learnerId" class="select" :disabled="loadingLearners" aria-label="选择学员">
              <option value="">{{ loadingLearners ? '正在加载学员…' : '请选择要点评的学员' }}</option>
              <option v-for="learner in mineLearners" :key="learner.id" :value="String(learner.id)">
                {{ learner.username }}
              </option>
            </select>
            <span class="field-hint">只统计你在「我的课件」与已授权学员范围内能看到的数据，AI 不会编造数据之外的内容。</span>
          </label>
        </div>

        <div v-if="errorMessage || errorList.length" class="ai-error" role="alert">
          <p class="ai-error__title"><i class="fas fa-triangle-exclamation" aria-hidden="true"></i> {{ errorMessage }}</p>
          <ul v-if="errorList.length" class="ai-error__list">
            <li v-for="(item, index) in errorList" :key="index">{{ item }}</li>
          </ul>
        </div>

        <div class="ai-actions">
          <button type="button" class="btn btn--primary" :disabled="busy || !learnerId || !ready" @click="run">
            <i class="fas" :class="busy ? 'fa-circle-notch fa-spin' : 'fa-wand-magic-sparkles'" aria-hidden="true"></i>
            {{ busy ? 'AI 正在分析学情…' : '生成学情点评' }}
          </button>
          <span v-if="busy" class="ai-busy-note">正在汇总学员数据并撰写反馈，通常需要 10~30 秒。</span>
        </div>
      </template>
    </section>

    <section v-if="result" class="panel panel--pad ai-report-paper">
      <div class="section-head">
        <div>
          <h2 class="section-title"><i class="fas fa-file-lines" aria-hidden="true"></i> {{ result.learnerUsername }} 的阶段学习反馈</h2>
          <p class="section-note">
            <template v-if="result.model">模型 {{ result.model }} · </template>
            约 {{ result.report.length }} 字 · 耗时 {{ formatDuration(result.durationMs) }}
          </p>
        </div>
        <button type="button" class="btn btn--soft btn--sm" @click="copyReport">
          <i class="fas" :class="copied ? 'fa-check' : 'fa-copy'" aria-hidden="true"></i>
          {{ copied ? '已复制' : '复制点评' }}
        </button>
      </div>
      <div class="ai-report-body">{{ result.report }}</div>
      <p class="ai-report-tip">
        <i class="fas fa-circle-info" aria-hidden="true"></i>
        AI 生成的内容可能存在疏漏，发送给家长或学员前请先核对一遍。
      </p>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { aiAssistantGateway } from '@/gateways/aiAssistantGateway'
import { useAdminStore } from '@/stores/adminStore'
import { useAuthStore } from '@/stores/authStore'
import { showToast } from '@/utils/toast'
import { claimState, isTestStudent } from '@/utils/adminStudents'
import { describeAiError, formatDuration } from '@/utils/aiAssistant'

const props = defineProps({
  config: { type: Object, default: null }
})
const emit = defineEmits(['go-config'])

const adminStore = useAdminStore()
const authStore = useAuthStore()

const learnerId = ref('')
const loadingLearners = ref(false)
const busy = ref(false)
const result = ref(null)
const copied = ref(false)
const errorMessage = ref('')
const errorList = ref([])

const ready = computed(() => Boolean(props.config?.ready))
const accountId = computed(() => authStore.currentUser?.accountId ?? null)
const mineLearners = computed(() => {
  const list = Array.isArray(adminStore.students) ? adminStore.students : []
  return list
    .filter(student => !isTestStudent(student) && claimState(student, accountId.value) === 'mine')
    .sort((a, b) => String(a.username || '').localeCompare(String(b.username || ''), 'zh-CN'))
})

async function loadLearners() {
  loadingLearners.value = true
  try {
    await adminStore.loadStudents()
    if (learnerId.value && !mineLearners.value.some(item => String(item.id) === String(learnerId.value))) {
      learnerId.value = ''
    }
  } catch (error) {
    errorMessage.value = describeAiError(error, '学员列表加载失败').message
  } finally {
    loadingLearners.value = false
  }
}

function captureError(error, fallback) {
  const described = describeAiError(error, fallback)
  errorMessage.value = described.message
  errorList.value = described.errors
}

async function run() {
  if (busy.value || !learnerId.value) return
  busy.value = true
  copied.value = false
  result.value = null
  errorMessage.value = ''
  errorList.value = []
  try {
    const payload = await aiAssistantGateway.learnerReport(Number(learnerId.value))
    result.value = payload
    showToast('学情点评已生成', 'success')
  } catch (error) {
    captureError(error, '学情点评生成失败，请稍后重试')
    showToast(errorMessage.value, 'error')
  } finally {
    busy.value = false
  }
}

async function copyReport() {
  if (!result.value?.report) return
  try {
    await navigator.clipboard.writeText(result.value.report)
    copied.value = true
    window.setTimeout(() => { copied.value = false }, 1800)
  } catch {
    showToast('复制失败，请手动选择文本复制', 'error')
  }
}

onMounted(() => {
  if (!adminStore.students?.length) loadLearners()
})
</script>

<style scoped>
.ai-report {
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

.ai-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 26px 12px;
  text-align: center;
  color: var(--text-3);
  font-size: 0.84rem;
  line-height: 1.6;
}

.ai-empty i {
  font-size: 1.4rem;
}

.ai-form {
  margin-top: 14px;
  max-width: 420px;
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

.ai-report-paper {
  background: linear-gradient(180deg, rgba(255, 253, 246, 0.98), rgba(255, 249, 233, 0.9));
}

.ai-report-body {
  margin-top: 14px;
  padding: 18px 20px;
  border-radius: 12px;
  border: 1.5px solid var(--ink);
  background: var(--paper-0);
  font-size: 0.88rem;
  line-height: 1.85;
  color: var(--ink);
  white-space: pre-wrap;
  word-break: break-word;
}

.ai-report-tip {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-top: 10px;
  font-size: 0.76rem;
  color: var(--text-3);
}
</style>