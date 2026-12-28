<!-- src/components/admin/assistant/AssistantCoursewarePanel.vue -->
<template>
  <div class="ai-courseware">
    <div v-if="!ready" class="ai-setup-hint panel panel--pad">
      <i class="fas fa-robot" aria-hidden="true"></i>
      <div>
        <p class="ai-setup-hint__title">还没有可用的 AI 模型</p>
        <p class="ai-setup-hint__text">先在「模型配置」中填写 API Key，或使用 DeepSeek 一键配置，然后再回来整理课件。</p>
      </div>
      <button type="button" class="btn btn--primary btn--sm" @click="emit('go-config')">去配置</button>
    </div>

    <section class="panel panel--pad">
      <div class="section-head">
        <div>
          <h2 class="section-title"><i class="fas fa-file-pen" aria-hidden="true"></i> AI 课件整理</h2>
          <p class="section-note">
            把讲义、备课本或现有 Markdown 交给 AI，自动整理成平台课件格式（# 标题、分节讲解、LaTeX 公式、【题干N】与【@N】占位符），并生成每道题的参考答案。
          </p>
        </div>
      </div>

      <div class="ai-mode-seg seg" role="tablist" aria-label="整理方式">
        <button type="button" class="seg__btn" :class="{ 'is-active': form.mode === 'material' }" role="tab"
          :aria-selected="form.mode === 'material'" @click="form.mode = 'material'">
          <i class="fas fa-wand-magic-sparkles" aria-hidden="true"></i> 原始讲义 → 课件
        </button>
        <button type="button" class="seg__btn" :class="{ 'is-active': form.mode === 'normalize' }" role="tab"
          :aria-selected="form.mode === 'normalize'" @click="form.mode = 'normalize'">
          <i class="fas fa-broom" aria-hidden="true"></i> 规范化现有 Markdown
        </button>
      </div>
      <p class="ai-mode-note">
        {{ form.mode === 'material'
          ? 'AI 会梳理知识点、按需出题，并输出对应参考答案；适合纯文本教案、Word 摘要或零散笔记。'
          : '保留原文知识点与题目，只规范标题层级、公式写法与【题干N】/【@N】标记，不新增题目。' }}
      </p>

      <form class="ai-form" @submit.prevent="run(false)">
        <label class="field">
          <span class="field-label">课件标题{{ form.mode === 'material' ? ' *' : '（可选）' }}</span>
          <input v-model.trim="form.title" class="input" type="text" maxlength="80"
            :placeholder="form.mode === 'material' ? '例如：二次函数图像与性质（第一课时）' : '留空则沿用正文一级标题'" aria-label="课件标题" />
        </label>

        <label class="field">
          <span class="field-label">学科</span>
          <input v-model.trim="form.subject" class="input" type="text" maxlength="40" list="ai-subject-options"
            placeholder="例如：高中数学" aria-label="学科" />
          <datalist id="ai-subject-options">
            <option v-for="subject in subjectOptions" :key="subject" :value="subject"></option>
          </datalist>
        </label>

        <label class="field">
          <span class="field-label">新增练习题数量</span>
          <select v-model.number="form.questionCount" class="select" :disabled="form.mode === 'normalize'" aria-label="新增练习题数量">
            <option v-for="count in questionChoices" :key="count" :value="count">
              {{ count === 0 ? '不新增（仅整理已有题目）' : `新增 ${count} 题` }}
            </option>
          </select>
          <span class="field-hint">题目由易到难，题干可独立作答；讲义里已有的题目会保留。</span>
        </label>

        <label class="field">
          <span class="field-label">保存路径（可选）</span>
          <input v-model.trim="form.logicalPath" class="input mono" type="text" maxlength="200"
            placeholder="留空自动生成：学科/标题.md" aria-label="保存路径" />
          <span class="field-hint">保存到「我的课件」时使用，格式为 学科/文件名.md，已存在的路径会提示冲突。</span>
        </label>

        <label class="field ai-form__wide">
          <span class="field-label">
            讲义内容 *
            <button type="button" class="ai-file-btn" :disabled="busy" @click="triggerFile">
              <i class="fas fa-folder-open" aria-hidden="true"></i> 读取 .md / .txt 文件
            </button>
            <input ref="fileInput" class="ai-file-input" type="file" accept=".md,.markdown,.txt,text/markdown,text/plain"
              @change="handleFilePick" />
          </span>
          <textarea v-model="form.sourceText" class="textarea mono ai-source" rows="12"
            :maxlength="maxChars * 2" :placeholder="sourcePlaceholder" aria-label="讲义内容"></textarea>
          <span class="field-hint" :class="{ 'is-over': overLimit }">
            已输入 {{ sourceLength }} / {{ maxChars }} 字{{ overLimit ? '（超出上限，请拆分后分次整理）' : '' }}
          </span>
        </label>
      </form>

      <div v-if="errorMessage || errorList.length" class="ai-error" role="alert">
        <p class="ai-error__title"><i class="fas fa-triangle-exclamation" aria-hidden="true"></i> {{ errorMessage }}</p>
        <ul v-if="errorList.length" class="ai-error__list">
          <li v-for="(item, index) in errorList" :key="index">{{ item }}</li>
        </ul>
      </div>

      <div class="ai-actions">
        <button type="button" class="btn btn--soft" :disabled="busy || !canGenerate" @click="run(false)">
          <i class="fas" :class="busy && !savingMode ? 'fa-circle-notch fa-spin' : 'fa-wand-magic-sparkles'" aria-hidden="true"></i>
          {{ busy && !savingMode ? 'AI 正在整理…' : '生成课件（预览）' }}
        </button>
        <button type="button" class="btn btn--primary" :disabled="busy || !canSave" @click="run(true)">
          <i class="fas" :class="busy && savingMode ? 'fa-circle-notch fa-spin' : 'fa-cloud-arrow-up'" aria-hidden="true"></i>
          {{ busy && savingMode ? 'AI 正在整理并保存…' : '生成并保存到我的课件' }}
        </button>
        <span v-if="busy" class="ai-busy-note">AI 正在阅读讲义并生成课件，通常需要 20~60 秒，请勿关闭页面。</span>
      </div>
    </section>

    <section v-if="result" class="panel panel--pad ai-result-panel">
      <div class="section-head">
        <div>
          <h2 class="section-title">
            <i class="fas" :class="result.valid ? 'fa-circle-check' : 'fa-triangle-exclamation'" aria-hidden="true"></i>
            {{ result.saved ? '已保存到我的课件' : result.valid ? '课件已生成（仅预览）' : '课件未通过平台校验' }}
          </h2>
          <p class="section-note">
            《{{ result.title || form.title || '未命名课件' }}》
            <template v-if="result.subject"> · 学科 {{ result.subject }}</template>
            <template v-if="result.logicalPath"> · 路径 {{ result.logicalPath }}</template>
            <template v-if="result.model"> · 模型 {{ result.model }}</template>
          </p>
        </div>
        <div class="ai-result-panel__actions">
          <button type="button" class="btn btn--soft btn--sm" @click="copyMarkdown">
            <i class="fas" :class="copied ? 'fa-check' : 'fa-copy'" aria-hidden="true"></i>
            {{ copied ? '已复制' : '复制 Markdown' }}
          </button>
          <router-link v-if="result.saved && result.articleId" class="btn btn--primary btn--sm"
            :to="{ name: 'AdminEditor', query: { articleId: result.articleId } }">
            <i class="fas fa-pen-to-square" aria-hidden="true"></i> 在编辑器里打开
          </router-link>
        </div>
      </div>

      <div v-if="result.saved && result.articleId" class="ai-saved-banner" role="status">
        <i class="fas fa-circle-check" aria-hidden="true"></i>
        已发布为课件 #{{ result.articleId }}，学员需在「学员 → 开通课件」后可见；可继续在编辑器里手动润色。
      </div>

      <div v-if="result.validationErrors?.length" class="ai-error" role="alert">
        <p class="ai-error__title">
          <i class="fas fa-triangle-exclamation" aria-hidden="true"></i>
          AI 自动修复一轮后仍有 {{ result.validationErrors.length }} 处未通过校验，可点「生成课件」重试：
        </p>
        <ul class="ai-error__list">
          <li v-for="(item, index) in result.validationErrors" :key="index">{{ item }}</li>
        </ul>
      </div>

      <div class="ai-result-grid">
        <div>
          <h3 class="ai-subtitle"><i class="fas fa-file-lines" aria-hidden="true"></i> 课件正文预览</h3>
          <pre class="ai-md">{{ result.markdown }}</pre>
        </div>
        <div>
          <h3 class="ai-subtitle"><i class="fas fa-key" aria-hidden="true"></i> 参考答案（{{ result.answers?.length || 0 }} 题）</h3>
          <p v-if="!(result.answers?.length)" class="field-hint">
            本次没有生成参考答案；保存后可在「参考答案」标签页为这篇课件一键生成。
          </p>
          <ul v-else class="ai-answer-list">
            <li v-for="item in result.answers" :key="item.questionId" class="ai-answer-item">
              <span class="ai-answer-item__id">第 {{ item.questionId }} 题</span>
              <p class="ai-answer-item__text">{{ item.answer }}</p>
              <p v-if="item.explanation" class="ai-answer-item__note">{{ item.explanation }}</p>
            </li>
          </ul>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { aiAssistantGateway } from '@/gateways/aiAssistantGateway'
import { useCoursewareStore } from '@/stores/coursewareStore'
import { showToast } from '@/utils/toast'
import { canSubmitCourseware, describeAiError, readTextFile } from '@/utils/aiAssistant'

const props = defineProps({
  config: { type: Object, default: null }
})
const emit = defineEmits(['go-config'])

const coursewareStore = useCoursewareStore()

const form = reactive({
  mode: 'material',
  title: '',
  subject: '',
  logicalPath: '',
  questionCount: 4,
  sourceText: ''
})
const questionChoices = [0, 2, 4, 6, 8, 10]
const fileInput = ref(null)
const busy = ref(false)
const savingMode = ref(false)
const result = ref(null)
const copied = ref(false)
const errorMessage = ref('')
const errorList = ref([])

const ready = computed(() => Boolean(props.config?.ready))
const maxChars = computed(() => Number(props.config?.limits?.maxInputChars) || 20000)
const sourceLength = computed(() => form.sourceText.trim().length)
const overLimit = computed(() => sourceLength.value > maxChars.value)
const subjectOptions = computed(() => {
  const list = coursewareStore.visibleSubjects
  return Array.isArray(list) ? list.filter(Boolean) : []
})
const canGenerate = computed(() => canSubmitCourseware({ ...form, save: false }, props.config?.limits || {}))
const canSave = computed(() => canSubmitCourseware({ ...form, save: true }, props.config?.limits || {}))
const sourcePlaceholder = computed(() => (form.mode === 'material'
  ? '把讲义正文粘贴到这里，例如：\n一、知识点\n1. 二次函数的定义……\n二、例题\n例 1 ……\n\n也可以点右上角读取 .md / .txt 文件。'
  : '把需要规范化的 Markdown 课件正文粘贴到这里，例如：\n# 一次函数复习\n## 知识点\n……\n【题干1】……\n【@1】'))

function captureError(error, fallback) {
  const described = describeAiError(error, fallback)
  errorMessage.value = described.message
  errorList.value = described.errors
}

function triggerFile() {
  if (busy.value) return
  fileInput.value?.click()
}

async function handleFilePick(event) {
  const file = event.target?.files?.[0]
  event.target.value = ''
  if (!file) return
  try {
    const text = await readTextFile(file, Math.max(maxChars.value * 4, 100 * 1024))
    form.sourceText = text
    if (!form.title) {
      form.title = String(file.name || '').replace(/\.(md|markdown|txt)$/i, '')
    }
    showToast(`已读取 ${file.name}（${text.length} 字）`, 'success')
  } catch (error) {
    showToast(error?.message || '文件读取失败', 'error')
  }
}

async function run(save) {
  if (busy.value) return
  if (save ? !canSave.value : !canGenerate.value) {
    showToast(save ? '请先补全标题、学科与讲义内容' : '请先填写标题与讲义内容', 'error')
    return
  }
  if (form.mode === 'normalize' && !form.title.trim() && !save) {
    // 规范化允许标题留空，由正文一级标题决定
  }
  busy.value = true
  savingMode.value = save
  copied.value = false
  errorMessage.value = ''
  errorList.value = []
  try {
    const payload = await aiAssistantGateway.organizeCourseware({
      mode: form.mode,
      title: form.title || undefined,
      subject: form.subject || undefined,
      logicalPath: form.logicalPath || undefined,
      questionCount: form.mode === 'normalize' ? 0 : Number(form.questionCount),
      sourceText: form.sourceText,
      save
    })
    result.value = payload
    if (payload?.saved) {
      showToast(`课件已保存（#${payload.articleId}）`, 'success')
      if (!form.logicalPath && payload.logicalPath) form.logicalPath = payload.logicalPath
    } else if (payload?.valid) {
      showToast('课件已生成，请查看预览后保存', 'success')
    } else {
      showToast('课件未通过校验，请查看错误提示后重试', 'error')
    }
  } catch (error) {
    captureError(error, '课件整理失败，请稍后重试')
    showToast(errorMessage.value, 'error')
  } finally {
    busy.value = false
    savingMode.value = false
  }
}

async function copyMarkdown() {
  if (!result.value?.markdown) return
  try {
    await navigator.clipboard.writeText(result.value.markdown)
    copied.value = true
    window.setTimeout(() => { copied.value = false }, 1800)
  } catch {
    showToast('复制失败，请手动选择正文复制', 'error')
  }
}
</script>

<style scoped>
.ai-courseware {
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
  color: var(--ink);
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

.ai-mode-seg {
  display: inline-flex;
  margin-top: 14px;
}

.ai-mode-note {
  margin-top: 10px;
  font-size: 0.8rem;
  color: var(--text-2);
  line-height: 1.55;
}

.ai-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px 16px;
  margin-top: 16px;
}

.ai-form__wide {
  grid-column: 1 / -1;
}

.ai-file-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-left: 8px;
  padding: 2px 9px;
  border-radius: 999px;
  border: 1.5px solid var(--ink);
  background: var(--paper-1);
  font-size: 0.72rem;
  font-weight: 700;
  color: var(--text-2);
  transition: background var(--dur-fast);
}

.ai-file-btn:hover {
  background: var(--butter);
  color: var(--ink);
}

.ai-file-input {
  display: none;
}

.ai-source {
  min-height: 220px;
  resize: vertical;
  line-height: 1.6;
}

.field-hint.is-over {
  color: var(--vermilion, #d63f2b);
  font-weight: 700;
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
  gap: 10px;
  margin-top: 16px;
}

.ai-busy-note {
  font-size: 0.78rem;
  color: var(--text-3);
}

.ai-result-panel__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.ai-saved-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
  padding: 10px 14px;
  border-radius: 10px;
  border: 1.5px solid var(--ink);
  background: rgba(221, 240, 202, 0.75);
  font-size: 0.82rem;
  font-weight: 600;
  color: var(--ink);
}

.ai-result-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(0, 1fr);
  gap: 18px;
  margin-top: 16px;
}

.ai-subtitle {
  display: flex;
  align-items: center;
  gap: 7px;
  margin: 0 0 8px;
  font-size: 0.86rem;
  font-weight: 800;
  color: var(--ink);
}

.ai-md {
  margin: 0;
  max-height: 520px;
  overflow: auto;
  padding: 14px;
  border-radius: 10px;
  border: 1.5px solid var(--ink);
  background: var(--paper-0);
  font-family: var(--font-mono);
  font-size: 0.76rem;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
  color: var(--ink);
}

.ai-answer-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 520px;
  overflow: auto;
}

.ai-answer-item {
  padding: 10px 12px;
  border-radius: 10px;
  border: 1.5px solid var(--ink);
  background: var(--paper-1);
}

.ai-answer-item__id {
  display: inline-block;
  padding: 1px 8px;
  border-radius: 999px;
  background: var(--butter);
  border: 1px solid var(--ink);
  font-family: var(--font-mono);
  font-size: 0.7rem;
  font-weight: 700;
  color: var(--ink);
}

.ai-answer-item__text {
  margin-top: 6px;
  font-size: 0.82rem;
  line-height: 1.55;
  color: var(--ink);
  white-space: pre-wrap;
  word-break: break-word;
}

.ai-answer-item__note {
  margin-top: 4px;
  font-size: 0.74rem;
  color: var(--text-3);
  line-height: 1.5;
}

@media (max-width: 900px) {
  .ai-form,
  .ai-result-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>