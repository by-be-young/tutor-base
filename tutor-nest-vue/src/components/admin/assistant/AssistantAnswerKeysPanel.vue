<!-- src/components/admin/assistant/AssistantAnswerKeysPanel.vue -->
<template>
  <div class="ai-answerkeys">
    <div v-if="!ready" class="ai-setup-hint panel panel--pad">
      <i class="fas fa-robot" aria-hidden="true"></i>
      <div>
        <p class="ai-setup-hint__title">还没有可用的 AI 模型</p>
        <p class="ai-setup-hint__text">先在「模型配置」中填写 API Key，或使用 DeepSeek 一键配置，再回来为课件生成参考答案。</p>
      </div>
      <button type="button" class="btn btn--primary btn--sm" @click="emit('go-config')">去配置</button>
    </div>

    <section class="panel panel--pad">
      <div class="section-head">
        <div>
          <h2 class="section-title"><i class="fas fa-key" aria-hidden="true"></i> AI 生成参考答案</h2>
          <p class="section-note">
            选择一篇已发布的课件，AI 会按题号读取题干并写出标准答案与简明解析；写入后可在「课件 → 答案」里手动修改或开启自动批改。
          </p>
        </div>
        <button type="button" class="btn btn--soft btn--sm" :disabled="loadingArticles" @click="loadArticles">
          <i class="fas" :class="loadingArticles ? 'fa-circle-notch fa-spin' : 'fa-rotate'" aria-hidden="true"></i>
          {{ loadingArticles ? '加载中…' : '刷新课件' }}
        </button>
      </div>

      <div class="ai-form">
        <label class="field ai-form__wide">
          <span class="field-label">选择课件</span>
          <select v-model="articleId" class="select" :disabled="loadingArticles || !articles.length" aria-label="选择课件">
            <option value="">{{ loadingArticles ? '正在加载我的课件…' : articles.length ? '请选择要生成参考答案的课件' : '还没有已发布的课件' }}</option>
            <option v-for="article in articles" :key="article.articleId" :value="String(article.articleId)">
              {{ articleLabel(article) }}
            </option>
          </select>
          <span v-if="selectedArticle" class="field-hint">
            课件 #{{ selectedArticle.articleId }}
            <template v-if="selectedArticle.subject"> · {{ selectedArticle.subject }}</template>
            <template v-if="selectedArticle.questionCount != null">
              · 正文作答空位 {{ selectedArticle.questionCount }} 个
            </template>
          </span>
        </label>

        <div class="ai-options ai-form__wide">
          <label class="ai-check">
            <input v-model="overwrite" type="checkbox" :disabled="busy" />
            <span>覆盖已有答案（默认只补全空答案，保留你已写好的答案）</span>
          </label>
          <label class="ai-check">
            <input v-model="apply" type="checkbox" :disabled="busy" />
            <span>直接写入参考答案（不勾选则只在下方预览建议）</span>
          </label>
        </div>
      </div>

      <div v-if="errorMessage || errorList.length" class="ai-error" role="alert">
        <p class="ai-error__title"><i class="fas fa-triangle-exclamation" aria-hidden="true"></i> {{ errorMessage }}</p>
        <ul v-if="errorList.length" class="ai-error__list">
          <li v-for="(item, index) in errorList" :key="index">{{ item }}</li>
        </ul>
      </div>

      <div class="ai-actions">
        <button type="button" class="btn btn--primary" :disabled="busy || !articleId || !ready" @click="run">
          <i class="fas" :class="busy ? 'fa-circle-notch fa-spin' : 'fa-wand-magic-sparkles'" aria-hidden="true"></i>
          {{ busy ? 'AI 正在书写参考答案…' : apply ? '生成并写入参考答案' : '生成参考答案（预览）' }}
        </button>
        <span v-if="busy" class="ai-busy-note">会逐题作答，题目较多时需要 30~90 秒，请勿关闭页面。</span>
      </div>
    </section>

    <section v-if="result" class="panel panel--pad">
      <div class="section-head">
        <div>
          <h2 class="section-title">
            <i class="fas" :class="result.applied ? 'fa-circle-check' : 'fa-eye'" aria-hidden="true"></i>
            {{ result.applied ? '参考答案已写入' : result.generated > 0 ? '参考答案建议（未写入）' : '无需生成' }}
          </h2>
          <p class="section-note">
            《{{ result.articleTitle }}》 · {{ result.message }}
            <template v-if="result.model"> · 模型 {{ result.model }}</template>
            <template v-if="result.durationMs"> · 耗时 {{ formatDuration(result.durationMs) }}</template>
          </p>
        </div>
        <router-link class="btn btn--soft btn--sm" :to="{ name: 'AdminEditor', query: { articleId: result.articleId } }">
          <i class="fas fa-pen-to-square" aria-hidden="true"></i> 在编辑器里查看
        </router-link>
      </div>

      <div v-if="result.applied" class="ai-saved-banner" role="status">
        <i class="fas fa-circle-check" aria-hidden="true"></i>
        已写入 {{ result.generated }} 题参考答案（自动批改开关保持关闭，可在「课件 → 答案」里开启或修改）。
      </div>

      <ul v-if="result.items?.length" class="ai-answer-list">
        <li v-for="item in result.items" :key="item.questionId" class="ai-answer-item">
          <span class="ai-answer-item__id">第 {{ item.questionId }} 题</span>
          <p class="ai-answer-item__text">{{ item.answer }}</p>
          <p v-if="item.explanation" class="ai-answer-item__note"><i class="fas fa-lightbulb" aria-hidden="true"></i> {{ item.explanation }}</p>
        </li>
      </ul>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { aiAssistantGateway } from '@/gateways/aiAssistantGateway'
import { coursewareGateway } from '@/gateways/coursewareGateway'
import { showToast } from '@/utils/toast'
import { describeAiError, formatDuration } from '@/utils/aiAssistant'

const props = defineProps({
  config: { type: Object, default: null }
})
const emit = defineEmits(['go-config'])

const articles = ref([])
const loadingArticles = ref(false)
const articleId = ref('')
const overwrite = ref(false)
const apply = ref(true)
const busy = ref(false)
const result = ref(null)
const errorMessage = ref('')
const errorList = ref([])

const ready = computed(() => Boolean(props.config?.ready))
const selectedArticle = computed(() => articles.value.find(item => String(item.articleId) === String(articleId.value)) || null)

function articleLabel(article) {
  const title = article.title || article.logicalPath || `课件 #${article.articleId}`
  const subject = article.subject ? `（${article.subject}）` : ''
  return `${title}${subject}${article.published ? '' : ' · 未发布'} · #${article.articleId}`
}

function captureError(error, fallback) {
  const described = describeAiError(error, fallback)
  errorMessage.value = described.message
  errorList.value = described.errors
}

async function loadArticles() {
  loadingArticles.value = true
  try {
    const list = await coursewareGateway.listArticles()
    articles.value = (Array.isArray(list) ? list : [])
      .map(item => ({
        articleId: item.articleId,
        title: item.title || '',
        subject: item.subject || '',
        logicalPath: item.logicalPath || '',
        published: item.published !== false,
        questionCount: item.questionCount
      }))
      .filter(item => item.articleId != null)
      .sort((a, b) => String(a.title || a.logicalPath).localeCompare(String(b.title || b.logicalPath), 'zh-CN'))
    if (articleId.value && !articles.value.some(item => String(item.articleId) === String(articleId.value))) {
      articleId.value = ''
    }
  } catch (error) {
    captureError(error, '课件列表加载失败')
  } finally {
    loadingArticles.value = false
  }
}

async function run() {
  if (busy.value || !articleId.value) return
  busy.value = true
  result.value = null
  errorMessage.value = ''
  errorList.value = []
  try {
    const payload = await aiAssistantGateway.generateAnswerKeys({
      articleId: Number(articleId.value),
      overwrite: overwrite.value,
      apply: apply.value
    })
    result.value = payload
    if (payload?.generated > 0) {
      showToast(payload.applied ? `已写入 ${payload.generated} 题参考答案` : `已生成 ${payload.generated} 题参考答案建议`, 'success')
    } else {
      showToast(payload?.message || '所有题目都已有参考答案', 'success')
    }
  } catch (error) {
    captureError(error, '生成参考答案失败，请稍后重试')
    showToast(errorMessage.value, 'error')
  } finally {
    busy.value = false
  }
}

onMounted(loadArticles)
</script>

<style scoped>
.ai-answerkeys {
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

.ai-form {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 14px;
  margin-top: 14px;
}

.ai-options {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ai-check {
  display: inline-flex;
  align-items: flex-start;
  gap: 8px;
  font-size: 0.82rem;
  color: var(--ink);
  line-height: 1.5;
  cursor: pointer;
}

.ai-check input {
  margin-top: 2px;
  accent-color: var(--ink);
  width: 15px;
  height: 15px;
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

.ai-answer-list {
  margin: 14px 0 0;
  padding: 0;
  list-style: none;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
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

@media (max-width: 760px) {
  .ai-answer-list {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>