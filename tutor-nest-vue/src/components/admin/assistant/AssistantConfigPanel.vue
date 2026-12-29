<!-- src/components/admin/assistant/AssistantConfigPanel.vue -->
<template>
  <div class="ai-config">
    <section class="panel panel--pad ai-quick">
      <div class="section-head">
        <div>
          <h2 class="section-title">
            <i class="fas fa-bolt" aria-hidden="true"></i> DeepSeek 一键配置
          </h2>
          <p class="section-note">
            只需填入 DeepSeek API Key，自动写入官方地址（https://api.deepseek.com）与模型，并立即测试连通性。
          </p>
        </div>
        <a v-if="deepseekPreset?.apiKeyUrl" class="btn btn--soft btn--sm" :href="deepseekPreset.apiKeyUrl"
          target="_blank" rel="noopener noreferrer">
          <i class="fas fa-arrow-up-right-from-square" aria-hidden="true"></i> 获取 DeepSeek API Key
        </a>
      </div>

      <div class="ai-quick__grid">
        <div class="ai-quick__models" role="radiogroup" aria-label="DeepSeek 模型">
          <button v-for="model in deepseekModels" :key="model.id" type="button" class="ai-model-card"
            :class="{ 'is-active': quickModel === model.id }" role="radio" :aria-checked="quickModel === model.id"
            @click="quickModel = model.id">
            <span class="ai-model-card__head">
              <span class="ai-model-card__name">{{ model.label }}</span>
              <code class="ai-model-card__id">{{ model.id }}</code>
            </span>
            <span class="ai-model-card__note">{{ model.note }}</span>
          </button>
        </div>

        <form class="ai-quick__form" @submit.prevent="handleQuickSetup">
          <label class="field">
            <span class="field-label">DeepSeek API Key</span>
            <span class="input-wrap">
              <input v-model.trim="quickKey" class="input" :type="showQuickKey ? 'text' : 'password'"
                autocomplete="off" spellcheck="false" placeholder="sk-…（只保存在服务端并加密）" aria-label="DeepSeek API Key" />
              <button type="button" class="input-wrap__action" :aria-label="showQuickKey ? '隐藏 API Key' : '显示 API Key'"
                @click="showQuickKey = !showQuickKey">
                <i class="fas" :class="showQuickKey ? 'fa-eye-slash' : 'fa-eye'" aria-hidden="true"></i>
              </button>
            </span>
            <span class="field-hint">
              {{ config?.hasKey ? `已保存 ${config.apiKeyHint || 'API Key'}；留空并点击一键配置会沿用已保存的 Key。` : 'API Key 使用 AES-256-GCM 加密存储，任何接口都不会返回明文。' }}
            </span>
          </label>

          <div class="ai-quick__actions">
            <button type="submit" class="btn btn--primary" :disabled="quickBusy || !config">
              <i class="fas" :class="quickBusy ? 'fa-circle-notch fa-spin' : 'fa-wand-magic-sparkles'" aria-hidden="true"></i>
              {{ quickBusy ? '正在配置并测试…' : '一键配置 DeepSeek' }}
            </button>
            <span v-if="quickBusy" class="ai-quick__busy">正在保存配置并测试模型连接，通常需要几秒钟…</span>
          </div>
        </form>
      </div>

      <div v-if="quickTest" class="ai-result" :class="quickTest.ok ? 'ai-result--ok' : 'ai-result--fail'" role="status">
        <i class="fas" :class="quickTest.ok ? 'fa-circle-check' : 'fa-triangle-exclamation'" aria-hidden="true"></i>
        <div>
          <p class="ai-result__title">{{ quickTest.ok ? 'DeepSeek 已配置并连接成功' : '配置已保存，但连接测试未通过' }}</p>
          <p class="ai-result__text">{{ quickTest.message }} · 模型 {{ quickTest.model }} · {{ formatDuration(quickTest.latencyMs) }}</p>
        </div>
      </div>
    </section>

    <section class="panel panel--pad">
      <div class="section-head">
        <div>
          <h2 class="section-title">
            <i class="fas fa-sliders" aria-hidden="true"></i> 模型接入配置
          </h2>
          <p class="section-note">支持 DeepSeek、OpenAI、Kimi、通义千问、智谱以及任意 OpenAI 兼容服务；每位老师独立配置。</p>
        </div>
        <span v-if="config?.ready" class="chip chip--lime"><i class="fas fa-plug-circle-check" aria-hidden="true"></i> 已就绪</span>
        <span v-else-if="config?.hasKey && config?.enabled === false" class="chip chip--amber"><i class="fas fa-pause" aria-hidden="true"></i> 已停用</span>
        <span v-else class="chip"><i class="fas fa-plug-circle-xmark" aria-hidden="true"></i> 未配置 Key</span>
      </div>

      <div class="ai-presets" role="group" aria-label="服务商预设">
        <button v-for="preset in presets" :key="preset.key" type="button" class="ai-preset"
          :class="{ 'is-active': form.provider === preset.key }" @click="applyPreset(preset)">
          <i class="fas" :class="presetIcon(preset.key)" aria-hidden="true"></i>
          <span>{{ preset.label }}</span>
        </button>
      </div>
      <p v-if="selectedPreset" class="ai-preset-note">
        <i class="fas fa-circle-info" aria-hidden="true"></i> {{ selectedPreset.description }}
        <a v-if="selectedPreset.apiKeyUrl" :href="selectedPreset.apiKeyUrl" target="_blank" rel="noopener noreferrer">
          去获取 API Key
        </a>
      </p>

      <form class="ai-form" @submit.prevent="handleSave">
        <label class="field">
          <span class="field-label">服务商</span>
          <select v-model="form.provider" class="select" aria-label="服务商" @change="handleProviderChange">
            <option v-for="preset in presets" :key="preset.key" :value="preset.key">{{ preset.label }}</option>
          </select>
        </label>

        <label class="field">
          <span class="field-label">模型名称</span>
          <input v-model.trim="form.model" class="input" type="text" list="ai-model-options" maxlength="120"
            placeholder="例如 deepseek-flash" aria-label="模型名称" />
          <datalist id="ai-model-options">
            <option v-for="model in currentModelOptions" :key="model.id" :value="model.id">{{ model.label }}</option>
          </datalist>
          <span class="field-hint">{{ currentModelHint }}</span>
        </label>

        <label class="field ai-form__wide">
          <span class="field-label">Base URL</span>
          <input v-model.trim="form.baseUrl" class="input mono" type="url" maxlength="500" autocomplete="off"
            spellcheck="false" placeholder="https://api.deepseek.com" aria-label="Base URL" />
          <span class="field-hint">
            必须是 https 地址（本机模型可用 http://127.0.0.1 或 localhost）；平台会自动拼接 <code>/chat/completions</code>。
          </span>
        </label>

        <label class="field ai-form__wide">
          <span class="field-label">API Key</span>
          <span class="input-wrap">
            <input v-model.trim="form.apiKey" class="input" :type="showFormKey ? 'text' : 'password'"
              autocomplete="off" spellcheck="false"
              :placeholder="config?.hasKey ? `已保存 ${config.apiKeyHint || 'API Key'}，留空表示不修改` : '粘贴服务商提供的 API Key'"
              aria-label="API Key" />
            <button type="button" class="input-wrap__action" :aria-label="showFormKey ? '隐藏 API Key' : '显示 API Key'"
              @click="showFormKey = !showFormKey">
              <i class="fas" :class="showFormKey ? 'fa-eye-slash' : 'fa-eye'" aria-hidden="true"></i>
            </button>
          </span>
          <span class="field-hint">
            保存后只显示脱敏尾部（{{ config?.hasKey ? (config.apiKeyHint || '已保存') : '尚未保存' }}）；留空保存不会覆盖已保存的 Key。
          </span>
        </label>

        <div class="ai-form__wide ai-switch-row">
          <label class="ai-switch">
            <input v-model="form.enabled" type="checkbox" />
            <span class="ai-switch__track" aria-hidden="true"><span class="ai-switch__thumb"></span></span>
            <span class="ai-switch__label">启用 AI 助教</span>
          </label>
          <span class="field-hint">停用后所有 AI 任务都会暂停，配置与 Key 保留。</span>
        </div>
      </form>

      <div v-if="errorMessage || errorList.length" class="ai-error" role="alert">
        <p class="ai-error__title"><i class="fas fa-triangle-exclamation" aria-hidden="true"></i> {{ errorMessage }}</p>
        <ul v-if="errorList.length" class="ai-error__list">
          <li v-for="(item, index) in errorList" :key="index">{{ item }}</li>
        </ul>
      </div>

      <div class="ai-actions">
        <button type="button" class="btn btn--primary" :disabled="saving || !canSave" @click="handleSave">
          <i class="fas" :class="saving ? 'fa-circle-notch fa-spin' : 'fa-floppy-disk'" aria-hidden="true"></i>
          {{ saving ? '保存中…' : '保存配置' }}
        </button>
        <button type="button" class="btn btn--soft" :disabled="testing || !config?.hasKey" @click="handleTest">
          <i class="fas" :class="testing ? 'fa-circle-notch fa-spin' : 'fa-satellite-dish'" aria-hidden="true"></i>
          {{ testing ? '测试中…' : '测试连接' }}
        </button>
        <button v-if="config?.hasKey" type="button" class="btn btn--ghost" :disabled="clearing || saving" @click="handleClearKey">
          <i class="fas" :class="clearing ? 'fa-circle-notch fa-spin' : 'fa-trash-can'" aria-hidden="true"></i>
          {{ clearing ? '清除中…' : '清除 API Key' }}
        </button>
      </div>

      <p v-if="testResult" class="ai-verify" :class="testResult.ok ? 'is-ok' : 'is-fail'" role="status">
        <i class="fas" :class="testResult.ok ? 'fa-circle-check' : 'fa-circle-xmark'" aria-hidden="true"></i>
        {{ testResult.message }}
        <span class="ai-verify__meta">模型 {{ testResult.model }} · 耗时 {{ formatDuration(testResult.latencyMs) }}</span>
      </p>
      <p v-else-if="config?.lastVerifiedAt" class="ai-verify" :class="config.lastVerifyOk ? 'is-ok' : 'is-fail'">
        <i class="fas" :class="config.lastVerifyOk ? 'fa-circle-check' : 'fa-circle-xmark'" aria-hidden="true"></i>
        上次测试（{{ formatAiTime(config.lastVerifiedAt) }}）：{{ config.lastVerifyMessage || (config.lastVerifyOk ? '连接成功' : '连接失败') }}
      </p>
    </section>

    <p class="ai-security-note">
      <i class="fas fa-shield-halved" aria-hidden="true"></i>
      API Key 只保存在平台后端并加密落库；页面只显示脱敏尾部，浏览器不会拿到明文 Key，也不会把它转发给任何第三方。
    </p>
  </div>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { aiAssistantGateway } from '@/gateways/aiAssistantGateway'
import { showToast } from '@/utils/toast'
import {
  canSaveConfig,
  defaultQuickModel,
  describeAiError,
  formatAiTime,
  formatDuration
} from '@/utils/aiAssistant'

const props = defineProps({
  config: { type: Object, default: null }
})
const emit = defineEmits(['updated', 'refresh'])

const presets = computed(() => (Array.isArray(props.config?.presets) ? props.config.presets : []))
const deepseekPreset = computed(() => presets.value.find(item => item.key === 'deepseek') || null)
const deepseekModels = computed(() => (Array.isArray(deepseekPreset.value?.models) ? deepseekPreset.value.models : []))

const form = reactive({
  provider: 'deepseek',
  baseUrl: '',
  model: '',
  apiKey: '',
  enabled: true
})
const showQuickKey = ref(false)
const showFormKey = ref(false)
const quickKey = ref('')
// 默认值由服务端预设的 defaultModel 决定（watch deepseekPreset），这里不写死模型名
const quickModel = ref('')
const quickBusy = ref(false)
const quickTest = ref(null)
const saving = ref(false)
const testing = ref(false)
const clearing = ref(false)
const testResult = ref(null)
const errorMessage = ref('')
const errorList = ref([])

const selectedPreset = computed(() => presets.value.find(item => item.key === form.provider) || null)
const currentModelOptions = computed(() => (Array.isArray(selectedPreset.value?.models) ? selectedPreset.value.models : []))
const currentModelHint = computed(() => {
  const option = currentModelOptions.value.find(item => item.id === form.model)
  if (option) return option.note
  if (selectedPreset.value?.custom) return '填写服务端实际部署的模型名，例如 qwen2.5:7b'
  return selectedPreset.value ? `可填任意该服务商支持的模型名；常用：${currentModelOptions.value.map(item => item.id).join('、') || '—'}` : ''
})
const canSave = computed(() => canSaveConfig(form))

watch(
  () => props.config,
  value => {
    if (!value) return
    form.provider = value.provider || 'custom'
    form.baseUrl = value.baseUrl || ''
    form.model = value.model || ''
    form.apiKey = ''
    form.enabled = value.enabled !== false
    errorMessage.value = ''
    errorList.value = []
  },
  { immediate: true }
)

watch(
  deepseekPreset,
  preset => {
    if (preset && preset.defaultModel) quickModel.value = preset.defaultModel
  },
  { immediate: true }
)

function presetIcon(key) {
  switch (key) {
    case 'deepseek':
      return 'fa-bolt'
    case 'openai':
      return 'fa-atom'
    case 'moonshot':
      return 'fa-moon'
    case 'dashscope':
      return 'fa-cloud'
    case 'zhipu':
      return 'fa-brain'
    default:
      return 'fa-plug'
  }
}

function applyPreset(preset) {
  form.provider = preset.key
  if (preset.custom) {
    form.baseUrl = ''
    form.model = ''
    return
  }
  form.baseUrl = preset.baseUrl || ''
  const currentOption = preset.models?.find(item => item.id === form.model)
  form.model = currentOption ? form.model : defaultQuickModel(preset)
  form.apiKey = ''
}

function handleProviderChange() {
  const preset = selectedPreset.value
  if (!preset) return
  if (preset.custom) return
  form.baseUrl = preset.baseUrl || form.baseUrl
  const matched = preset.models?.some(item => item.id === form.model)
  if (!matched) form.model = defaultQuickModel(preset)
}

function captureError(error, fallback) {
  const described = describeAiError(error, fallback)
  errorMessage.value = described.message
  errorList.value = described.errors
}

async function handleQuickSetup() {
  if (quickBusy.value) return
  if (!quickKey.value && !props.config?.hasKey) {
    showToast('请先粘贴 DeepSeek API Key', 'error')
    return
  }
  quickBusy.value = true
  quickTest.value = null
  errorMessage.value = ''
  errorList.value = []
  try {
    const payload = await aiAssistantGateway.quickSetup('deepseek', {
      apiKey: quickKey.value || undefined,
      model: quickModel.value || undefined
    })
    quickTest.value = payload?.test || null
    quickKey.value = ''
    showQuickKey.value = false
    emit('updated', payload?.config || null)
    if (payload?.test?.ok) showToast('DeepSeek 已配置并连接成功', 'success')
    else showToast('配置已保存，但连接测试未通过，请检查 Key 或稍后重试', 'error')
  } catch (error) {
    captureError(error, '一键配置失败，请检查 API Key 与网络')
    showToast(errorMessage.value, 'error')
  } finally {
    quickBusy.value = false
  }
}

async function handleSave() {
  if (saving.value || !canSave.value) return
  saving.value = true
  testResult.value = null
  errorMessage.value = ''
  errorList.value = []
  try {
    const payload = {
      provider: form.provider,
      baseUrl: form.baseUrl,
      model: form.model,
      enabled: form.enabled
    }
    if (form.apiKey) payload.apiKey = form.apiKey
    const updated = await aiAssistantGateway.saveConfig(payload)
    emit('updated', updated)
    showToast('模型配置已保存', 'success')
  } catch (error) {
    captureError(error, '保存失败，请检查填写内容')
  } finally {
    saving.value = false
  }
}

async function handleTest() {
  if (testing.value) return
  testing.value = true
  testResult.value = null
  errorMessage.value = ''
  errorList.value = []
  try {
    const result = await aiAssistantGateway.testConnection()
    testResult.value = result
    showToast(result.ok ? '连接成功' : result.message || '连接失败', result.ok ? 'success' : 'error')
    emit('refresh')
  } catch (error) {
    captureError(error, '连接测试失败')
  } finally {
    testing.value = false
  }
}

async function handleClearKey() {
  if (clearing.value) return
  if (!window.confirm('确定清除已保存的 API Key 吗？清除后 AI 助教将暂停，直到重新填写 API Key。')) return
  clearing.value = true
  errorMessage.value = ''
  errorList.value = []
  try {
    const updated = await aiAssistantGateway.clearApiKey()
    emit('updated', updated)
    testResult.value = null
    showToast('API Key 已清除', 'success')
  } catch (error) {
    captureError(error, '清除 API Key 失败')
  } finally {
    clearing.value = false
  }
}
</script>

<style scoped>
.ai-config {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.ai-quick {
  background: linear-gradient(135deg, rgba(255, 241, 196, 0.55), rgba(221, 240, 202, 0.4));
}

.ai-quick__grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 18px;
  margin-top: 14px;
}

.ai-quick__models {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.ai-model-card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 14px;
  text-align: left;
  border-radius: 10px;
  border: 1.5px solid var(--ink);
  background: var(--paper-0);
  box-shadow: 2px 2px 0 var(--ink);
  transition: background var(--dur-fast), transform var(--dur-fast);
}

.ai-model-card:hover {
  background: var(--paper-2);
  transform: translate(-1px, -1px);
}

.ai-model-card.is-active {
  background: var(--lime);
}

.ai-model-card__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
}

.ai-model-card__name {
  font-weight: 800;
  font-size: 0.92rem;
  color: var(--ink);
}

.ai-model-card__id {
  font-family: var(--font-mono);
  font-size: 0.72rem;
  color: var(--text-2);
  background: rgba(255, 253, 246, 0.7);
  padding: 1px 6px;
  border-radius: 6px;
}

.ai-model-card__note {
  font-size: 0.78rem;
  color: var(--text-2);
  line-height: 1.45;
}

.ai-quick__form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.ai-quick__actions {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.ai-quick__busy {
  font-size: 0.78rem;
  color: var(--text-3);
}

.ai-result {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  margin-top: 14px;
  padding: 12px 14px;
  border-radius: 10px;
  border: 1.5px solid var(--ink);
  background: var(--paper-0);
}

.ai-result--ok {
  background: rgba(221, 240, 202, 0.7);
}

.ai-result--fail {
  background: rgba(255, 200, 185, 0.6);
}

.ai-result i {
  margin-top: 2px;
  font-size: 1rem;
}

.ai-result__title {
  font-weight: 800;
  font-size: 0.88rem;
  color: var(--ink);
}

.ai-result__text {
  margin-top: 2px;
  font-size: 0.8rem;
  color: var(--text-2);
  line-height: 1.5;
}

.ai-presets {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 14px;
}

.ai-preset {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 34px;
  padding: 0 12px;
  border-radius: 999px;
  border: 1.5px solid var(--ink);
  background: var(--paper-1);
  font-size: 0.8rem;
  font-weight: 700;
  color: var(--text-2);
  transition: background var(--dur-fast), color var(--dur-fast), box-shadow var(--dur-fast);
}

.ai-preset:hover {
  background: var(--paper-2);
  color: var(--ink);
}

.ai-preset.is-active {
  background: var(--butter);
  color: var(--ink);
  box-shadow: 2px 2px 0 var(--ink);
}

.ai-preset-note {
  margin-top: 10px;
  font-size: 0.8rem;
  color: var(--text-2);
  line-height: 1.55;
}

.ai-preset-note a {
  color: var(--cobalt, #2b52c9);
  font-weight: 700;
  text-decoration: underline;
  margin-left: 4px;
}

.ai-form {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 14px 16px;
  margin-top: 16px;
}

.ai-form__wide {
  grid-column: 1 / -1;
}

.ai-switch-row {
  display: flex;
  align-items: center;
  gap: 14px;
  flex-wrap: wrap;
}

.ai-switch {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  cursor: pointer;
  user-select: none;
}

.ai-switch input {
  position: absolute;
  opacity: 0;
  pointer-events: none;
}

.ai-switch__track {
  position: relative;
  display: inline-block;
  width: 42px;
  height: 24px;
  border-radius: 999px;
  border: 1.5px solid var(--ink);
  background: var(--paper-3, #e6dfcf);
  transition: background var(--dur-fast);
}

.ai-switch__thumb {
  position: absolute;
  top: 2px;
  left: 2px;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  border: 1.5px solid var(--ink);
  background: var(--paper-0);
  transition: transform var(--dur-fast);
}

.ai-switch input:checked + .ai-switch__track {
  background: var(--lime);
}

.ai-switch input:checked + .ai-switch__track .ai-switch__thumb {
  transform: translateX(18px);
}

.ai-switch input:focus-visible + .ai-switch__track {
  outline: 2px solid var(--cobalt, #2b52c9);
  outline-offset: 2px;
}

.ai-switch__label {
  font-size: 0.85rem;
  font-weight: 700;
  color: var(--ink);
}

.ai-error {
  margin-top: 14px;
  padding: 11px 14px;
  border-radius: 10px;
  border: 1.5px solid var(--vermilion, #d63f2b);
  background: rgba(255, 200, 185, 0.5);
  color: var(--ink);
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
  gap: 10px;
  margin-top: 16px;
}

.ai-verify {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
  font-size: 0.8rem;
  color: var(--text-2);
  line-height: 1.5;
}

.ai-verify.is-ok i {
  color: #2f8a3d;
}

.ai-verify.is-fail i {
  color: var(--vermilion, #d63f2b);
}

.ai-verify__meta {
  font-family: var(--font-mono);
  font-size: 0.72rem;
  color: var(--text-3);
}

.ai-security-note {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin: 0;
  padding: 0 4px;
  font-size: 0.78rem;
  color: var(--text-3);
  line-height: 1.55;
}

@media (max-width: 860px) {
  .ai-quick__grid,
  .ai-form {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>