<template>
  <section class="ak" aria-labelledby="agent-kit-title">
    <header class="ak__head">
      <span class="ak__stamp"><i class="fas fa-wand-magic-sparkles" aria-hidden="true"></i> AI 交接包</span>
      <h3 id="agent-kit-title">不用拉仓库，复制这段给 AI 就行</h3>
      <p>在线规范 + 上传接口 + 预检步骤都写在里面；AI 先自检，通过了再上传。</p>
    </header>

    <div class="ak__steps" aria-label="使用步骤">
      <span class="ak__pill ak__pill--butter"><b>①</b> 粘贴令牌（可选）</span>
      <span class="ak__arrow" aria-hidden="true">→</span>
      <span class="ak__pill ak__pill--lime"><b>②</b> 复制给 AI</span>
      <span class="ak__arrow" aria-hidden="true">→</span>
      <span class="ak__pill ak__pill--sky"><b>③</b> AI 预检后上传</span>
    </div>

    <div class="ak__grid">
      <div class="ak__prompt">
        <div class="ak__bar">
          <span class="ak__dots" aria-hidden="true"><i></i><i></i><i></i></span>
          <span class="ak__name">给 AI 的交接卡</span>
          <span class="ak__tag">含格式规范</span>
        </div>
        <pre ref="promptRef" class="ak__code">{{ previewPrompt }}</pre>
        <div class="ak__foot">
          <label class="ak__token">
            <i class="fas fa-key" aria-hidden="true"></i>
            <input
              v-model="token"
              type="password"
              aria-label="教师接入令牌"
              autocomplete="off"
              spellcheck="false"
              placeholder="可选：粘贴 tbt_pat_… 令牌（只在本机拼接，不上传）"
              @keydown.enter.prevent="copyPrompt"
            >
          </label>
          <button type="button" class="ak__copy" @click="copyPrompt">
            <i class="fas fa-copy" aria-hidden="true"></i>
            {{ token.trim() ? '复制给 AI（带令牌）' : '复制给 AI（不含令牌）' }}
          </button>
        </div>
        <p class="ak__hint">
          <i class="fas fa-circle-info" aria-hidden="true"></i>
          粘贴令牌后复制的指令会自动带上令牌，但画面上不显示；不粘贴也行，复制后把令牌单独发给 AI。
        </p>
      </div>

      <aside class="ak__side">
        <a class="ak__doc ak__doc--ink" :href="docUrl" target="_blank" rel="noopener">
          <span class="ak__doc-ic"><i class="fas fa-book-open" aria-hidden="true"></i></span>
          <span>
            <b>在线 AI 操作手册</b>
            <small>格式规范 · 字段 · 错误码 · 预检</small>
          </span>
          <i class="fas fa-arrow-up-right-from-square" aria-hidden="true"></i>
        </a>
        <a class="ak__doc ak__doc--paper" :href="formatUrl" target="_blank" rel="noopener">
          <span class="ak__doc-ic"><i class="fas fa-file-lines" aria-hidden="true"></i></span>
          <span>
            <b>完整排版规范</b>
            <small>布局 A/B/C 示例与检查清单</small>
          </span>
          <i class="fas fa-arrow-up-right-from-square" aria-hidden="true"></i>
        </a>
        <div class="ak__note">
          <span class="ak__note-ic"><i class="fas fa-shield-halved" aria-hidden="true"></i></span>
          <div>
            <b>只动你自己的课件</b>
            <p>令牌只属于你本人；AI 只能读写你的科目，改密码或吊销后立即失效。</p>
          </div>
        </div>
      </aside>
    </div>
  </section>
</template>

<script setup>
import { computed, ref } from 'vue'
import { showToast } from '@/utils/toast'

const TOKEN_PLACEHOLDER = '请向老师索取教师接入令牌（tbt_pat_ 开头）'

const token = ref('')
const promptRef = ref(null)

const basePath = (import.meta.env?.BASE_URL || '/').replace(/\/?$/, '/')
const origin = typeof window !== 'undefined' ? window.location.origin : ''
const apiBase = (import.meta.env?.VITE_API_BASE_URL || `${origin}/api/v1`).replace(/\/$/, '')
const docUrl = `${origin}${basePath}agent/agent-guide.md`
const formatUrl = `${origin}${basePath}${encodeURIComponent('课件规范文档.md')}`

function buildPrompt(tokenValue) {
  const tokenLine = tokenValue ? `令牌：${tokenValue}` : `令牌：${TOKEN_PLACEHOLDER}`
  return `你是我的 NEST 课件上传助手。先读在线手册：${docUrl}（本地文件也可参考）。请把我的资料整理成符合格式的 Markdown 课件并上传。

【接口】
API_BASE=${apiBase}
${tokenLine}
鉴权：请求头 Authorization: Bearer <令牌>；不需要 Cookie，不需要 X-CSRF-TOKEN。

【硬性格式规范】
1. 每道题必须成对出现：【题干N】……【@N】，编号一一对应且唯一；多个小问共用材料用【题干N-M】；纯讲义可以没有题目。
2. 【题干N】、【@N】、选项行必须顶格，行首不能有 4 个空格或 Tab（否则变成代码块）；所有块之间空一行，四个选项之间各空一行。
3. 不要顶部总标题、页码、来源、年份、难度星级；化学式/公式用 $...$ 包裹；选择题括号留空（ ）；填空用 ______；禁止 <script 标签、javascript:、内联事件和外链图片；站内图片写 ![[文件名]]。
4. 一个 # 对应一个模块。讲义（布局 A）：# 下 知识点 → --- → 例题（题干与【@N】交替）；练习（布局 B）：# 下先列全部题干 → --- → 只放【@N】的答题区 → ---。
5. logicalPath 形如 学科/目录/文件名.md，不含 .. 和反斜杠；单篇正文 UTF-8 ≤ 1 MB。
6. answers 必须覆盖每一道题：{"questionId":"1","answer":"B","autoGrade":true}；没有答案也要传空字符串 ""。

【必须按顺序执行】
1) GET ${apiBase}/admin/courseware/workspace/manifest?subject=<学科>：404 且 code=courseware_not_found 时 baseVersion=0；否则取响应的 version。
2) 生成 files（logicalPath + markdown + answers）后，先 POST ${apiBase}/admin/courseware/workspace/validate（body 带 subject、baseVersion、files、deletedPaths）。返回 {ok, errors, warnings, files}；ok=false 时按 errors 逐条修改并重新预检，warnings 也尽量清零。
3) 预检 ok=true 后，再 POST ${apiBase}/admin/courseware/workspace/push（同一个 body，baseVersion 必填）正式发布，记下返回的 version。
4) 出错处理：409 版本冲突 → 重新 GET manifest 比对后再试；400 → 按 errors[] 修正；401 → 请老师重新发令牌；403 → 只用本手册里的接口。
5) 完成后汇报 version、changedPaths、deletedPaths；回复和日志里不要回显令牌。
如果当前环境无法联网发请求：只输出每篇的 Markdown 和 answers JSON，并提醒老师交给能调用接口的 Agent 上传。`
}

const previewPrompt = computed(() => buildPrompt(''))

async function writeClipboard(text) {
  if (navigator.clipboard?.writeText) {
    await navigator.clipboard.writeText(text)
    return
  }
  const el = promptRef.value
  const area = document.createElement('textarea')
  area.value = text
  area.setAttribute('readonly', '')
  area.style.position = 'fixed'
  area.style.opacity = '0'
  document.body.appendChild(area)
  area.select()
  document.execCommand('copy')
  area.remove()
  el?.focus?.()
}

async function copyPrompt() {
  const raw = token.value.trim()
  const text = buildPrompt(raw)
  try {
    await writeClipboard(text)
    showToast(raw ? '已复制带令牌的交接卡，别外传' : '已复制交接卡；记得把令牌单独发给 AI', 'success')
  } catch {
    showToast('复制失败，请手动选中上方文字复制', 'error')
  }
}
</script>

<style scoped>
.ak {
  position: relative;
  margin: 0;
  padding: 20px;
  background: var(--paper-1, #fffdf6);
  border: 2px solid var(--ink, #1c1a14);
  border-radius: 18px;
  box-shadow: 6px 6px 0 var(--ink, #1c1a14);
}

.ak__head {
  display: grid;
  gap: 6px;
  margin-bottom: 14px;
}

.ak__stamp {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  width: fit-content;
  padding: 4px 10px;
  background: var(--lime, #c9ef4a);
  border: 2px solid var(--ink, #1c1a14);
  border-radius: 999px;
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.04em;
}

.ak__head h3 {
  margin: 0;
  font-size: 20px;
  font-weight: 900;
  color: var(--ink, #1c1a14);
}

.ak__head p {
  margin: 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--muted, #6b6455);
}

.ak__steps {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
}

.ak__pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 11px;
  border: 2px solid var(--ink, #1c1a14);
  border-radius: 999px;
  font-size: 12px;
  font-weight: 800;
  white-space: nowrap;
}

.ak__pill b {
  display: inline-grid;
  place-items: center;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--ink, #1c1a14);
  color: var(--paper-1, #fffdf6);
  font-size: 11px;
}

.ak__pill--butter { background: var(--butter, #ffc53d); }
.ak__pill--lime { background: var(--lime, #c9ef4a); }
.ak__pill--sky { background: var(--sky, #7cc5f0); }

.ak__arrow {
  color: var(--ink, #1c1a14);
  font-weight: 900;
  opacity: 0.5;
}

.ak__grid {
  display: grid;
  grid-template-columns: minmax(0, 1.65fr) minmax(220px, 0.85fr);
  gap: 16px;
  align-items: start;
}

.ak__prompt {
  min-width: 0;
  overflow: hidden;
  background: #fbf7ea;
  border: 2px solid var(--ink, #1c1a14);
  border-radius: 14px;
}

.ak__bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  background: var(--ink, #1c1a14);
  color: var(--paper-1, #fffdf6);
  font-size: 12px;
}

.ak__dots {
  display: inline-flex;
  gap: 4px;
}

.ak__dots i {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--butter, #ffc53d);
}

.ak__dots i:nth-child(2) { background: var(--sky, #7cc5f0); }
.ak__dots i:nth-child(3) { background: var(--lime, #c9ef4a); }

.ak__name { font-weight: 800; }

.ak__tag {
  margin-left: auto;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--butter, #ffc53d);
  color: var(--ink, #1c1a14);
  font-weight: 800;
}

.ak__code {
  max-height: 310px;
  margin: 0;
  padding: 14px;
  overflow: auto;
  font-family: 'Cascadia Code', 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
  color: #2a271f;
  tab-size: 2;
}

.ak__foot {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 10px 12px;
  border-top: 2px dashed rgba(28, 26, 20, 0.25);
  background: var(--paper-1, #fffdf6);
}

.ak__token {
  display: flex;
  flex: 1 1 190px;
  align-items: center;
  gap: 7px;
  min-width: 0;
  padding: 0 10px;
  background: #fff;
  border: 2px solid var(--ink, #1c1a14);
  border-radius: 10px;
}

.ak__token i {
  flex: 0 0 auto;
  opacity: 0.65;
}

.ak__token input {
  width: 100%;
  min-width: 0;
  padding: 9px 0;
  border: 0;
  outline: 0;
  background: transparent;
  font-size: 13px;
  color: var(--ink, #1c1a14);
}

.ak__copy {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  gap: 7px;
  padding: 10px 16px;
  border: 2px solid var(--ink, #1c1a14);
  border-radius: 10px;
  background: var(--butter, #ffc53d);
  color: var(--ink, #1c1a14);
  font-size: 13px;
  font-weight: 900;
  cursor: pointer;
  box-shadow: 3px 3px 0 var(--ink, #1c1a14);
  transition: transform 0.12s ease, box-shadow 0.12s ease;
}

.ak__copy:hover { transform: translate(-1px, -1px); box-shadow: 4px 4px 0 var(--ink, #1c1a14); }
.ak__copy:active { transform: translate(2px, 2px); box-shadow: 1px 1px 0 var(--ink, #1c1a14); }
.ak__copy:focus-visible { outline: 3px solid var(--sky, #7cc5f0); outline-offset: 2px; }

.ak__hint {
  display: flex;
  gap: 6px;
  align-items: flex-start;
  margin: 0;
  padding: 0 12px 10px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--muted, #6b6455);
}

.ak__hint i { margin-top: 3px; }

.ak__side {
  display: grid;
  gap: 10px;
}

.ak__doc {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 12px;
  border: 2px solid var(--ink, #1c1a14);
  border-radius: 12px;
  color: var(--ink, #1c1a14);
  text-decoration: none;
  transition: transform 0.12s ease, box-shadow 0.12s ease;
}

.ak__doc:hover { transform: translate(-1px, -1px); box-shadow: 3px 3px 0 var(--ink, #1c1a14); }
.ak__doc > i { margin-left: auto; opacity: 0.7; }

.ak__doc--ink { background: var(--sky, #7cc5f0); }
.ak__doc--paper { background: var(--paper-1, #fffdf6); }

.ak__doc-ic {
  display: grid;
  flex: 0 0 auto;
  place-items: center;
  width: 34px;
  height: 34px;
  border: 2px solid var(--ink, #1c1a14);
  border-radius: 10px;
  background: var(--paper-1, #fffdf6);
}

.ak__doc span b {
  display: block;
  font-size: 13px;
  font-weight: 900;
}

.ak__doc span small {
  display: block;
  margin-top: 2px;
  font-size: 11px;
  line-height: 1.4;
  opacity: 0.8;
}

.ak__note {
  display: flex;
  gap: 9px;
  padding: 11px 12px;
  background: #f4efdf;
  border: 2px dashed rgba(28, 26, 20, 0.45);
  border-radius: 12px;
}

.ak__note-ic {
  flex: 0 0 auto;
  font-size: 16px;
}

.ak__note b { font-size: 12px; font-weight: 900; }
.ak__note p { margin: 3px 0 0; font-size: 11px; line-height: 1.55; color: var(--muted, #6b6455); }

@media (max-width: 860px) {
  .ak__grid { grid-template-columns: minmax(0, 1fr); }
}

@media (max-width: 620px) {
  .ak { padding: 14px; box-shadow: 4px 4px 0 var(--ink, #1c1a14); }
  .ak__head h3 { font-size: 17px; }
  .ak__code { max-height: 230px; font-size: 11.5px; }
  .ak__copy { width: 100%; }
}
</style>