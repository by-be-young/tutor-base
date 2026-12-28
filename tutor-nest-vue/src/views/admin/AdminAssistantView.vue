<!-- src/views/admin/AdminAssistantView.vue -->
<template>
  <div class="assistant-view">
    <section class="assistant-status" :class="status.ready ? 'is-ready' : 'is-idle'">
      <div class="assistant-status__icon" aria-hidden="true">
        <i class="fas" :class="status.busy ? 'fa-circle-notch fa-spin' : 'fa-robot'"></i>
      </div>
      <div class="assistant-status__body">
        <h1 class="assistant-status__title">
          <span class="assistant-status__brand">AI 助教</span>
          <span class="assistant-status__state">{{ status.title }}</span>
          <span v-if="config?.ready" class="chip chip--lime">
            <i class="fas fa-plug-circle-check" aria-hidden="true"></i> 已就绪
          </span>
          <span v-else-if="!configLoading" class="chip chip--amber">
            <i class="fas fa-plug-circle-xmark" aria-hidden="true"></i> 待配置
          </span>
        </h1>
        <p class="assistant-status__text">{{ status.text }}</p>
      </div>
      <button v-if="!config?.ready && activeTab !== 'config'" type="button" class="btn btn--primary btn--sm"
        @click="switchTab('config')">
        <i class="fas fa-bolt" aria-hidden="true"></i> 去配置（支持 DeepSeek 一键配置）
      </button>
    </section>

    <div class="seg assistant-tabs" role="tablist" aria-label="AI 助教功能">
      <button v-for="tab in tabs" :key="tab.id" type="button" role="tab" class="seg__btn"
        :class="{ 'is-active': activeTab === tab.id }" :aria-selected="activeTab === tab.id"
        :aria-controls="`assistant-tab-${tab.id}`" @click="switchTab(tab.id)">
        <i :class="tab.icon" aria-hidden="true"></i>
        <span>{{ tab.label }}</span>
      </button>
    </div>

    <div v-if="configError" class="assistant-view__error" role="alert">
      <i class="fas fa-triangle-exclamation" aria-hidden="true"></i>
      <span>{{ configError }}</span>
      <button type="button" class="btn btn--soft btn--sm" @click="loadConfig">重试</button>
    </div>

    <div v-if="configLoading && !config" class="panel panel--pad assistant-view__loading">
      <i class="fas fa-circle-notch fa-spin" aria-hidden="true"></i> 正在读取 AI 助教配置…
    </div>

    <template v-else>
      <section v-if="visited.config" v-show="activeTab === 'config'" id="assistant-tab-config" role="tabpanel">
        <AssistantConfigPanel :config="config" @updated="onConfigUpdated" @refresh="loadConfig" />
      </section>

      <section v-if="visited.courseware" v-show="activeTab === 'courseware'" id="assistant-tab-courseware" role="tabpanel">
        <AssistantCoursewarePanel :config="config" @go-config="switchTab('config')" />
      </section>

      <section v-if="visited.grading" v-show="activeTab === 'grading'" id="assistant-tab-grading" role="tabpanel">
        <AssistantGradingPanel :config="config" @go-config="switchTab('config')" />
      </section>

      <section v-if="visited.answerkeys" v-show="activeTab === 'answerkeys'" id="assistant-tab-answerkeys" role="tabpanel">
        <AssistantAnswerKeysPanel :config="config" @go-config="switchTab('config')" />
      </section>

      <section v-if="visited.report" v-show="activeTab === 'report'" id="assistant-tab-report" role="tabpanel">
        <AssistantLearnerReportPanel :config="config" @go-config="switchTab('config')" />
      </section>

      <section v-if="visited.jobs" v-show="activeTab === 'jobs'" id="assistant-tab-jobs" role="tabpanel">
        <AssistantJobsPanel />
      </section>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { aiAssistantGateway } from '@/gateways/aiAssistantGateway'
import { describeAiError } from '@/utils/aiAssistant'
import AssistantConfigPanel from '@/components/admin/assistant/AssistantConfigPanel.vue'
import AssistantCoursewarePanel from '@/components/admin/assistant/AssistantCoursewarePanel.vue'
import AssistantGradingPanel from '@/components/admin/assistant/AssistantGradingPanel.vue'
import AssistantAnswerKeysPanel from '@/components/admin/assistant/AssistantAnswerKeysPanel.vue'
import AssistantLearnerReportPanel from '@/components/admin/assistant/AssistantLearnerReportPanel.vue'
import AssistantJobsPanel from '@/components/admin/assistant/AssistantJobsPanel.vue'

const route = useRoute()
const router = useRouter()

const tabs = [
  { id: 'config', label: '模型配置', icon: 'fas fa-plug' },
  { id: 'courseware', label: '课件整理', icon: 'fas fa-file-pen' },
  { id: 'grading', label: '自动批改', icon: 'fas fa-pen-nib' },
  { id: 'answerkeys', label: '参考答案', icon: 'fas fa-key' },
  { id: 'report', label: '学情点评', icon: 'fas fa-comment-dots' },
  { id: 'jobs', label: '任务记录', icon: 'fas fa-clock-rotate-left' }
]
const TAB_IDS = tabs.map(tab => tab.id)

function resolveTab(value) {
  return TAB_IDS.includes(value) ? value : 'config'
}

const activeTab = ref(resolveTab(route.query.tab))
const visited = reactive({ config: activeTab.value === 'config' })

const config = ref(null)
const configLoading = ref(true)
const configError = ref('')

const status = computed(() => {
  if (configLoading.value && !config.value) {
    return { ready: false, busy: true, title: '正在读取配置…', text: '稍候片刻，马上就好。' }
  }
  if (configError.value && !config.value) {
    return { ready: false, busy: false, title: '配置读取失败', text: configError.value }
  }
  const value = config.value
  if (!value) {
    return { ready: false, busy: false, title: '尚未配置', text: '配置你的大模型 API Key 后即可使用。' }
  }
  if (value.ready) {
    return {
      ready: true,
      busy: false,
      title: `${value.providerLabel || value.provider || '自定义'} · ${value.model || '—'}`,
      text: `API Key ${value.apiKeyHint || '已保存'}（加密存储）。可以使用课件整理、自动批改、参考答案生成与学情点评，每次任务都会记入「任务记录」。`
    }
  }
  if (value.hasKey && value.enabled === false) {
    return { ready: false, busy: false, title: '已停用', text: '配置与 API Key 都还在，在「模型配置」里打开「启用 AI 助教」即可恢复。' }
  }
  if (value.hasKey) {
    return {
      ready: false,
      busy: false,
      title: `尚未通过连接测试 · ${value.providerLabel || value.provider || '自定义'} · ${value.model || '—'}`,
      text: value.lastVerifyMessage || '请到「模型配置」里点击「测试连接」，确认 API Key 与模型可用。'
    }
  }
  return {
    ready: false,
    busy: false,
    title: '还没有配置 AI 模型',
    text: '推荐使用 DeepSeek 一键配置：填入 API Key 即自动写好地址与模型，并立即测试连通性。'
  }
})

function switchTab(tabId) {
  const next = resolveTab(tabId)
  activeTab.value = next
  visited[next] = true
  if (route.query.tab !== next) {
    router.replace({ query: { ...route.query, tab: next === 'config' ? undefined : next } })
  }
}

watch(() => route.query.tab, value => {
  const next = resolveTab(value)
  activeTab.value = next
  visited[next] = true
})

watch(activeTab, tab => {
  visited[tab] = true
})

async function loadConfig() {
  configLoading.value = true
  configError.value = ''
  try {
    config.value = await aiAssistantGateway.getConfig()
  } catch (error) {
    configError.value = describeAiError(error, 'AI 助教配置读取失败').message
  } finally {
    configLoading.value = false
  }
}

function onConfigUpdated(updated) {
  if (updated) config.value = updated
  else loadConfig()
}

onMounted(loadConfig)
</script>

<style scoped>
.assistant-view {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.assistant-status {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 16px;
  border-radius: 14px;
  border: 1.5px solid var(--ink);
  background: var(--paper-1);
  box-shadow: 2px 2px 0 var(--ink);
}

.assistant-status.is-ready {
  background: linear-gradient(120deg, rgba(221, 240, 202, 0.85), rgba(255, 249, 233, 0.9));
}

.assistant-status.is-idle {
  background: linear-gradient(120deg, rgba(255, 241, 196, 0.85), rgba(255, 249, 233, 0.9));
}

.assistant-status__icon {
  flex-shrink: 0;
  width: 42px;
  height: 42px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 12px;
  border: 1.5px solid var(--ink);
  background: var(--paper-0);
  color: var(--ink);
  font-size: 1.15rem;
  box-shadow: 2px 2px 0 var(--ink);
}

.assistant-status__body {
  flex: 1;
  min-width: 0;
}

.assistant-status__title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 8px;
  margin: 0;
  font-family: var(--font-display);
  font-weight: 800;
  font-size: 1rem;
  color: var(--ink);
  line-height: 1.3;
}

.assistant-status__brand {
  font-size: 1.15rem;
  letter-spacing: 0.01em;
}

.assistant-status__state {
  font-size: 0.86rem;
  font-weight: 700;
  color: var(--text-2);
}

.assistant-status__text {
  margin-top: 4px;
  font-size: 0.8rem;
  line-height: 1.55;
  color: var(--text-2);
  word-break: break-word;
}

.assistant-tabs {
  align-self: flex-start;
  max-width: 100%;
  overflow-x: auto;
  scrollbar-width: none;
}

.assistant-tabs::-webkit-scrollbar {
  display: none;
}

.assistant-tabs .seg__btn {
  white-space: nowrap;
}

.assistant-view__error {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 11px 14px;
  border-radius: 10px;
  border: 1.5px solid var(--vermilion, #d63f2b);
  background: rgba(255, 200, 185, 0.5);
  font-size: 0.82rem;
  color: var(--ink);
}

.assistant-view__loading {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 34px 12px;
  font-size: 0.86rem;
  color: var(--text-3);
}

@media (max-width: 760px) {
  .assistant-status {
    flex-wrap: wrap;
  }

  .assistant-status > .btn {
    width: 100%;
    justify-content: center;
  }

  .assistant-tabs {
    width: 100%;
  }
}
</style>