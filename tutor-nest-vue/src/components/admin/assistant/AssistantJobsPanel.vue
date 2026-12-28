<!-- src/components/admin/assistant/AssistantJobsPanel.vue -->
<template>
  <div class="ai-jobs">
    <section class="panel panel--pad">
      <div class="section-head">
        <div>
          <h2 class="section-title"><i class="fas fa-clock-rotate-left" aria-hidden="true"></i> 任务记录</h2>
          <p class="section-note">每次调用 AI（含连接测试）都会记录在这里，便于核对耗时、token 用量与失败原因。</p>
        </div>
        <button type="button" class="btn btn--soft btn--sm" :disabled="loading" @click="loadJobs">
          <i class="fas" :class="loading ? 'fa-circle-notch fa-spin' : 'fa-rotate'" aria-hidden="true"></i>
          {{ loading ? '刷新中…' : '刷新' }}
        </button>
      </div>

      <div class="ai-usage">
        <article class="ai-usage-card ai-usage-card--lime">
          <p class="ai-usage-card__value">{{ usage.totalJobs }}</p>
          <p class="ai-usage-card__label">累计任务</p>
        </article>
        <article class="ai-usage-card ai-usage-card--sky">
          <p class="ai-usage-card__value">{{ successRate }}</p>
          <p class="ai-usage-card__label">成功率（{{ usage.succeededJobs }} 成功 / {{ usage.failedJobs }} 失败）</p>
        </article>
        <article class="ai-usage-card ai-usage-card--butter">
          <p class="ai-usage-card__value">{{ formatTokenCount(usage.totalTokens) }}</p>
          <p class="ai-usage-card__label">累计 Token 用量</p>
        </article>
        <article class="ai-usage-card">
          <p class="ai-usage-card__value">{{ usage.jobs7d }}</p>
          <p class="ai-usage-card__label">近 7 天任务数</p>
        </article>
      </div>

      <p v-if="loading && !jobs.length" class="ai-empty">正在加载任务记录…</p>
      <div v-else-if="errorMessage" class="ai-error" role="alert">
        <p class="ai-error__title"><i class="fas fa-triangle-exclamation" aria-hidden="true"></i> {{ errorMessage }}</p>
      </div>
      <div v-else-if="!jobs.length" class="ai-empty">
        <i class="fas fa-inbox" aria-hidden="true"></i>
        <p>还没有 AI 任务记录。配置好模型后，去生成课件、批改作业或测试连接试试。</p>
      </div>
      <ul v-else class="ai-job-list">
        <li v-for="job in jobs" :key="job.id" class="ai-job" :class="{ 'is-failed': job.status === 'failed' }">
          <div class="ai-job__icon" aria-hidden="true">
            <i class="fas" :class="taskIcon(job.taskType)"></i>
          </div>
          <div class="ai-job__main">
            <div class="ai-job__head">
              <strong class="ai-job__title">{{ job.title || taskTypeLabel(job.taskType) }}</strong>
              <span class="chip" :class="job.status === 'succeeded' ? 'chip--lime' : 'chip--coral'">
                {{ job.status === 'succeeded' ? '成功' : '失败' }}
              </span>
              <span class="chip">{{ taskTypeLabel(job.taskType) }}</span>
            </div>
            <p v-if="job.summary" class="ai-job__summary">{{ job.summary }}</p>
            <p v-if="job.status === 'failed' && job.errorMessage" class="ai-job__error">
              <i class="fas fa-circle-exclamation" aria-hidden="true"></i>
              {{ job.errorMessage }}
              <code v-if="job.errorCode">{{ job.errorCode }}</code>
            </p>
            <p class="ai-job__meta">
              <span><i class="far fa-clock" aria-hidden="true"></i> {{ formatAiTime(job.createdAt) }}</span>
              <span><i class="fas fa-stopwatch" aria-hidden="true"></i> {{ formatDuration(job.durationMs) }}</span>
              <span v-if="job.model"><i class="fas fa-microchip" aria-hidden="true"></i> {{ job.model }}</span>
              <span v-if="job.promptTokens || job.completionTokens">
                <i class="fas fa-coins" aria-hidden="true"></i>
                输入 {{ job.promptTokens }} / 输出 {{ job.completionTokens }} tokens
              </span>
            </p>
          </div>
        </li>
      </ul>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { aiAssistantGateway } from '@/gateways/aiAssistantGateway'
import { describeAiError, formatAiTime, formatDuration, formatTokenCount, taskTypeLabel } from '@/utils/aiAssistant'

const loading = ref(false)
const jobs = ref([])
const usage = ref({ totalJobs: 0, succeededJobs: 0, failedJobs: 0, totalTokens: 0, jobs7d: 0 })
const errorMessage = ref('')

const successRate = computed(() => {
  const total = Number(usage.value.totalJobs) || 0
  if (!total) return '—'
  return `${Math.round(((Number(usage.value.succeededJobs) || 0) / total) * 100)}%`
})

function taskIcon(taskType) {
  switch (taskType) {
    case 'connection_test':
      return 'fa-satellite-dish'
    case 'courseware':
      return 'fa-file-pen'
    case 'auto_grade':
      return 'fa-pen-nib'
    case 'answer_keys':
      return 'fa-key'
    case 'learner_report':
      return 'fa-comment-dots'
    default:
      return 'fa-robot'
  }
}

async function loadJobs() {
  loading.value = true
  errorMessage.value = ''
  try {
    const payload = await aiAssistantGateway.jobs(30)
    jobs.value = Array.isArray(payload?.jobs) ? payload.jobs : []
    usage.value = {
      totalJobs: Number(payload?.usage?.totalJobs) || 0,
      succeededJobs: Number(payload?.usage?.succeededJobs) || 0,
      failedJobs: Number(payload?.usage?.failedJobs) || 0,
      totalTokens: Number(payload?.usage?.totalTokens) || 0,
      jobs7d: Number(payload?.usage?.jobs7d) || 0
    }
  } catch (error) {
    errorMessage.value = describeAiError(error, '任务记录加载失败').message
  } finally {
    loading.value = false
  }
}

onMounted(loadJobs)
</script>

<style scoped>
.ai-usage {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-top: 14px;
}

.ai-usage-card {
  padding: 12px 14px;
  border-radius: 12px;
  border: 1.5px solid var(--ink);
  background: var(--paper-1);
  box-shadow: 2px 2px 0 var(--ink);
}

.ai-usage-card--lime {
  background: var(--lime);
}

.ai-usage-card--sky {
  background: var(--sky);
}

.ai-usage-card--butter {
  background: var(--butter);
}

.ai-usage-card__value {
  font-family: var(--font-display);
  font-size: 1.5rem;
  font-weight: 800;
  color: var(--ink);
  line-height: 1.15;
}

.ai-usage-card__label {
  margin-top: 3px;
  font-family: var(--font-mono);
  font-size: 0.68rem;
  color: var(--text-2);
  letter-spacing: 0.02em;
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
}

.ai-empty i {
  font-size: 1.4rem;
}

.ai-error {
  margin-top: 14px;
  padding: 11px 14px;
  border-radius: 10px;
  border: 1.5px solid var(--vermilion, #d63f2b);
  background: rgba(255, 200, 185, 0.5);
  font-size: 0.82rem;
  font-weight: 600;
}

.ai-job-list {
  margin: 14px 0 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.ai-job {
  display: flex;
  gap: 12px;
  padding: 12px 14px;
  border-radius: 12px;
  border: 1.5px solid var(--ink);
  background: var(--paper-1);
}

.ai-job.is-failed {
  background: rgba(255, 233, 225, 0.55);
}

.ai-job__icon {
  flex-shrink: 0;
  width: 34px;
  height: 34px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 9px;
  border: 1.5px solid var(--ink);
  background: var(--paper-0);
  color: var(--ink);
}

.ai-job__main {
  flex: 1;
  min-width: 0;
}

.ai-job__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 8px;
}

.ai-job__title {
  font-size: 0.86rem;
  color: var(--ink);
}

.ai-job__summary {
  margin-top: 4px;
  font-size: 0.8rem;
  color: var(--text-2);
  line-height: 1.55;
  white-space: pre-wrap;
  word-break: break-word;
}

.ai-job__error {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-top: 5px;
  font-size: 0.78rem;
  color: var(--vermilion, #d63f2b);
  line-height: 1.5;
  word-break: break-word;
}

.ai-job__error code {
  font-family: var(--font-mono);
  font-size: 0.68rem;
  padding: 1px 6px;
  border-radius: 6px;
  background: rgba(255, 253, 246, 0.8);
  color: var(--text-2);
}

.ai-job__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
  margin-top: 6px;
  font-family: var(--font-mono);
  font-size: 0.7rem;
  color: var(--text-3);
}

@media (max-width: 860px) {
  .ai-usage {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>