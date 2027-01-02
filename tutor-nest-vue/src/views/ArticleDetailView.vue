<template>
    <div class="reader" :class="['reader--fs-' + fontScale,
        { 'reader--focus': focusMode, 'reader--split': hasSidebar && layoutMode === 'both' }]">
        <div v-if="isPreviewMode" class="reader-preview-nav">
            <button @click="closePreview"><i class="fas fa-arrow-left"></i> 返回课件</button>
            <button @click="openPreviewEditor"><i class="fas fa-pen"></i> 编辑这篇</button>
            <button @click="printArticle" :disabled="printBusy"><i class="fas fa-file-pdf"></i> 导出 PDF</button>
        </div>

        <div class="reader-shell">
            <article class="reader-sheet" ref="sheet">
                <header class="reader-cover">
                    <div class="cover-copy">
                        <div class="cover-meta">
                            <router-link v-if="currentMode === 'study' && subject" :to="{ path: '/category', query: { subject } }"
                                :aria-label="'返回' + subject + '目录'">
                                <i class="fas fa-arrow-left"></i>{{ subject }}
                            </router-link>
                            <span v-else-if="subject">{{ subject }}</span>
                            <span class="reader-mode"><i class="fas" :class="modeIcon"></i>{{ modeLabel }}</span>
                        </div>
                        <h1 class="reader-title">{{ blogTitle }}</h1>
                        <div class="cover-meta cover-stats">
                            <span v-if="tocData.length"><i class="fas fa-layer-group"></i>{{ tocData.length }} 个章节</span>
                            <span v-if="questionCount"><i class="fas fa-pen-to-square"></i>{{ questionCount }} 道题</span>
                            <span v-if="dateLabel"><i class="far fa-calendar"></i>{{ dateLabel }}</span>
                            <span v-if="previewNote">{{ previewNote }}</span>
                        </div>
                    </div>
                    <ReaderArtwork class="cover-art" />
                </header>

                <div class="reader-tools" ref="tools" role="group" aria-label="阅读工具">
                    <button v-if="tocData.length" aria-label="目录" aria-haspopup="dialog" title="课件目录"
                        @click="navigation.open()">
                        <i class="fas fa-list-ul"></i><span>目录</span>
                    </button>
                    <div v-if="hasSidebar" class="layout-options" role="group" aria-label="课件布局">
                        <button v-for="option in layoutOptions" :key="option.id" :title="option.title"
                            :aria-pressed="layoutMode === option.id" @click="setLayout(option.id)">
                            <i aria-hidden="true" class="fas" :class="option.icon"></i>{{ option.label }}
                        </button>
                    </div>
                    <label v-if="hasSidebar" class="compact-select compact-layout" title="课件布局">
                        <i class="fas fa-columns"></i>
                        <select aria-label="课件布局" :value="layoutMode" @change="setLayout($event.target.value)">
                            <option v-for="option in layoutOptions" :key="option.id" :value="option.id">
                                {{ option.id === 'both' ? '全部' : option.label }}
                            </option>
                        </select>
                    </label>
                    <div class="tool-space"></div>
                    <label class="compact-select" title="正文字号">
                        <i class="fas fa-text-height"></i>
                        <select aria-label="正文字号" :value="fontScale" @change="setFontScale($event.target.value)">
                            <option v-for="option in FONT_SCALE_OPTIONS" :key="option.value" :value="option.value">
                                {{ option.label }}号
                            </option>
                        </select>
                    </label>
                    <button :aria-pressed="focusMode" :title="focusMode ? '退出专注' : '专注阅读'"
                        aria-label="专注阅读" @click="toggleFocusMode">
                        <i class="fas" :class="focusMode ? 'fa-compress' : 'fa-expand'"></i>
                        <span class="tool-detail">{{ focusMode ? '退出专注' : '专注' }}</span>
                    </button>
                    <button :disabled="printBusy || !renderedContent" title="导出 PDF" aria-label="导出 PDF" @click="printArticle">
                        <i class="fas" :class="printBusy ? 'fa-circle-notch fa-spin' : 'fa-file-pdf'"></i>
                        <span class="tool-detail">{{ printBusy ? '生成中' : 'PDF' }}</span>
                    </button>
                    <button v-if="answerSheet.length" class="answer-trigger" aria-label="答题卡" aria-haspopup="dialog"
                        :title="'答题卡 · 已提交 ' + submittedCount + '/' + answerSheet.length" @click="navigation.open(true)">
                        <i class="fas fa-table-cells"></i><span>答题卡</span>
                        <span class="answer-count">{{ submittedCount }}/{{ answerSheet.length }}</span>
                    </button>
                    <button v-if="showSubmit" class="quick-submit" :disabled="isSubmitting" @click="submitAnswers"
                        :aria-label="currentMode === 'answer' ? '保存标准答案' : '提交答案'">
                        <i class="fas" :class="currentMode === 'answer' ? 'fa-save' : 'fa-paper-plane'"></i>
                        <span>{{ currentMode === 'answer' ? '保存标准答案' : '提交答案' }}</span>
                    </button>
                    <div class="reader-progress" role="progressbar" aria-label="阅读进度"
                        :aria-valuenow="progressPercent" :style="{ width: progressPercent + '%' }"></div>
                </div>

                <ReferenceControls v-if="currentMode === 'review' && questionCount"
                    class="reader-references" @change="setReferences" />
                <div v-if="!renderedContent" class="reader-loading" role="status">
                    <span class="spinner"></span>正在展开讲义…
                </div>
                <div class="detail-layout-wrapper" :class="['layout-' + layoutMode, { 'has-sidebar-content': hasSidebar }]">
                    <div class="detail-body" ref="detailBodyRef" v-html="renderedContent"></div>
                </div>
                <div v-if="showSubmit" class="reader-submit">
                    <button class="btn btn--primary" :disabled="isSubmitting" @click="submitAnswers">
                        <i class="fas" :class="currentMode === 'answer' ? 'fa-save' : 'fa-paper-plane'"></i>
                        {{ currentMode === 'answer' ? '保存标准答案' : '提交答案' }}
                    </button>
                </div>
                <button v-show="showBackToTop" class="reader-up" title="回到顶部" aria-label="回到顶部" @click="scrollToTop">
                    <i class="fas fa-arrow-up"></i>
                </button>
            </article>
            <ReaderNavigation v-if="tocData.length || answerSheet.length" ref="navigation"
                :chapters="tocData" :active="activeHeading" :progress="progressPercent"
                :answers="answerSheet" :submitted="submittedCount" :busy="isSubmitting"
                @heading="scrollToHeading" @question="scrollToQuestion" @submit="submitAnswers" />
        </div>

        <AnnotationDock v-if="showAnnotationDock" :mode="annotationPenMode" :can-undo="annotationCanUndo"
            :can-clear="annotationCanClear" @select-mode="setAnnotationPenMode" @undo="undoAnnotation"
            @clear="clearAnnotation" />

        <!-- PDF 导出专用版面：屏幕外渲染，不参与阅读交互 -->
        <div class="pdf-export-stage" aria-hidden="true">
            <div ref="pdfStagePaperRef" class="pdf-export-paper">
                <h1 class="pdf-export-title">{{ blogTitle }}</h1>
                <div ref="pdfStageBodyRef"></div>
            </div>
        </div>

        <!-- PDF 导出结果：移动端生成文件后由用户点击保存 -->
        <dialog v-if="pdfExport" ref="pdfModalRef" class="pdf-modal-overlay" aria-label="PDF 已生成"
            @click.self="closePdfExport" @cancel.prevent="closePdfExport">
            <div class="pdf-modal">
                <div class="pdf-modal__head">
                    <span class="pdf-modal__icon" aria-hidden="true"><i class="fas fa-file-pdf"></i></span>
                    <div class="pdf-modal__heading">
                        <h2 class="pdf-modal__title">PDF 已生成</h2>
                        <p class="pdf-modal__meta mono">{{ pdfExport.pages }} 页 · {{ pdfExport.sizeLabel }}</p>
                    </div>
                    <button type="button" class="pdf-modal__close" aria-label="关闭" @click="closePdfExport">
                        <i class="fas fa-times"></i>
                    </button>
                </div>
                <div class="pdf-modal__file">
                    <i class="fas fa-file-pdf" aria-hidden="true"></i>
                    <span>{{ pdfExport.filename }}</span>
                </div>
                <p class="pdf-modal__hint">
                    点击下方按钮下载课件。如果下载没有开始，可以长按按钮选择「保存链接」。
                </p>
                <div class="pdf-modal__actions">
                    <a data-pdf-save class="btn btn--primary btn--block" :href="pdfExport.url"
                        :download="pdfExport.filename" target="_blank" rel="noopener" @click="handlePdfSave">
                        <i class="fas fa-download"></i>保存 PDF
                    </a>
                    <button type="button" class="btn btn--ghost btn--block" @click="closePdfExport">关闭</button>
                </div>
            </div>
        </dialog>
    </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, watch, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/authStore'
import { useArticleStore } from '@/stores/blogStore'
import { useWrongQuestionsStore } from '@/stores/wrongQuestionsStore'
import { useKatex } from '@/composables/useKatex'
import { useImageEmbed } from '@/composables/useImageEmbed'
import { useCoursewareAnnotation } from '@/composables/useDrawing'
import ReferenceControls from '@/components/admin/ReferenceControls.vue'
import { setupReaderPaging } from '@/utils/readerPaging'
import { prepareReaderQuestions } from '@/utils/readerChoices'
import { arrangeReaderCards } from '@/utils/readerCards'
import ReaderArtwork from '@/components/articles/ReaderArtwork.vue'
import ReaderNavigation from '@/components/articles/ReaderNavigation.vue'
import AnnotationDock from '@/components/articles/AnnotationDock.vue'
import { learningGateway } from '@/gateways/learningGateway'
import { backendClient } from '@/gateways/backendClient'
import { showToast } from '@/utils/toast'
import { createCoursewarePdf, prefersClientPdf, canUseBrowserPrint, formatFileSize } from '@/utils/coursewarePdf'
import { loadArticleMarkdown } from '@/utils/articleContent'
import { loadArticleMarkdownForEditing, loadCoursewareLibrary } from '@/utils/coursewareLibrary'
import { ANSWER_TOKEN, STEM_TOKEN, STEM_TOKEN_ONE, buildQuestionTextMap, normalizeMarkerIndentation } from '@/utils/questionText'
import { marked } from 'marked'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const blogStore = useArticleStore()
const wrongQuestionsStore = useWrongQuestionsStore()
const { renderMath } = useKatex()
const { processMarkdown, observe, disconnect } = useImageEmbed()
const {
    isActive: annotationActive,
    penMode: annotationPenMode,
    hasPenInput: annotationHasPenInput,
    canUndo: annotationCanUndo,
    canClear: annotationCanClear,
    setPenMode: setAnnotationPenMode,
    undo: undoAnnotation,
    clear: clearAnnotation
} = useCoursewareAnnotation()
const showAnnotationDock = computed(
    () => authStore.isAdministrator && annotationActive.value && annotationHasPenInput.value
)

// ========== 状态管理 ==========
const detailBodyRef = ref(null)
const pdfStagePaperRef = ref(null)
const pdfStageBodyRef = ref(null)
const pdfModalRef = ref(null)
const pdfExport = ref(null)
let pdfExportUrl = ''
const blogTitle = ref('加载中...')
const renderedContent = ref('')
const currentMode = ref('study') // study, review, answer, preview
const isSubmitting = ref(false)
const layoutMode = ref('both') // both, left, right
const hasSidebar = ref(false)

// 题目相关状态
const questionOrder = ref(new Map())
const questionCount = computed(() => questionOrder.value.size)
const answerKeyMap = ref(new Map())
const submissionMap = ref(new Map())
const slotNodes = ref(new Map())
const statusNodes = ref(new Map())
let loadedStudyState = null

const sheet = ref(null)
const tools = ref(null)
const navigation = ref(null)
const tocData = ref([])
const activeHeading = ref('')
let headings = []
let paging = null
// ========== 阅读体验（纯展示状态，不影响业务数据） ==========
const FONT_SCALE_KEY = 'nest-reader-font-scale'
const FONT_SCALE_OPTIONS = [
    { value: 'sm', label: '小', title: '小号正文' },
    { value: 'md', label: '中', title: '中号正文' },
    { value: 'lg', label: '大', title: '大号正文' }
]
const fontScale = ref(readStoredFontScale())
const focusMode = ref(false)
const readingProgress = ref(0)
const showBackToTop = ref(false)
let progressFrame = 0

function readStoredFontScale() {
    try {
        const stored = window.localStorage.getItem(FONT_SCALE_KEY)
        return FONT_SCALE_OPTIONS.some(option => option.value === stored) ? stored : 'md'
    } catch (error) {
        return 'md'
    }
}

function setFontScale(value) {
    if (!FONT_SCALE_OPTIONS.some(option => option.value === value)) return
    fontScale.value = value
    try {
        window.localStorage.setItem(FONT_SCALE_KEY, value)
    } catch (error) {
        /* localStorage 不可用时仅保留本次会话 */
    }
}

function toggleFocusMode() {
    focusMode.value = !focusMode.value
}

function scrollToTop() {
    window.scrollTo({ top: 0, behavior: 'smooth' })
}

function updateReadingProgress() {
    if (!sheet.value) return
    showBackToTop.value = window.scrollY > window.innerHeight / 2
    const page = paging?.mobileProgress()
    if (page) {
        activeHeading.value = page.heading
        readingProgress.value = page.progress
        return
    }
    const bottom = sheet.value.getBoundingClientRect().bottom + window.scrollY
    const range = bottom - window.innerHeight
    readingProgress.value = range > 0 ? Math.min(100, Math.max(0, window.scrollY / range * 100)) : 100

    const cutoff = getStickyChromeOffset() + 32
    let current = ''
    for (const el of headings) {
        if (!el.getClientRects().length) continue
        if (current && el.getBoundingClientRect().top > cutoff && range > window.scrollY + 1) break
        current = el.id
        if (range <= 0) break
    }
    activeHeading.value = current
}

function handleReaderScroll() {
    if (progressFrame) return
    progressFrame = requestAnimationFrame(() => {
        progressFrame = 0
        updateReadingProgress()
    })
}

function handleReaderKeydown(event) {
    if (document.querySelector('dialog[open], [aria-modal="true"]')) return
    if (event.key === 'Escape') focusMode.value = false
    else if (paging && layoutMode.value !== 'left') paging.keydown(event, getStickyChromeOffset())
}

// ========== 计算属性 ==========
// App.vue 以 route.path 为实例键。离场时全局路由已指向下一篇，保存仍须使用本篇 ID。
const blogId = ref(Number(route.params.id) || null)

const currentArticle = computed(() => {
    return blogStore.blogData.find(b => b.id === blogId.value)
})

// ---- 管理端预览（mode=preview）：完全复用学员阅读器，只换正文来源 ----
// 正文按「草稿 → 已发布正文」取，只读展示，不写任何学习数据。
const previewArticle = ref(null)
const previewSource = ref('')

const isPreviewMode = computed(() => currentMode.value === 'preview')

const activeArticle = computed(() => (isPreviewMode.value ? previewArticle.value : currentArticle.value))

const previewNote = computed(() => {
    if (!isPreviewMode.value) return ''
    if (previewSource.value === 'local') return '未保存预览 · 学员还看不到'
    return '已发布 · 学员看到的就是这版'
})

function closePreview() {
    router.push('/admin/courseware')
}

/** 预览里直接跳到编辑器改这一篇。 */
function openPreviewEditor() {
    router.push({
        path: '/admin/editor',
        query: {
            subject: previewArticle.value?.series || undefined,
            articleId: blogId.value
        }
    })
}

const showSubmit = computed(() => slotNodes.value.size > 0 && ['study', 'answer'].includes(currentMode.value))

const studentId = computed(() => {
    if (currentMode.value === 'study') {
        const user = authStore.currentUser
        if (user) {
            const numericId = Number(user.id)
            return Number.isFinite(numericId) ? numericId : null
        }
    } else if (currentMode.value === 'review') {
        const param = route.query.studentId
        if (param) {
            const num = Number(param)
            return Number.isFinite(num) ? num : null
        }
    }
    return null
})

const answerSheet = computed(() => {
    if (currentMode.value !== 'study') return []
    return [...questionOrder.value].filter(([id]) => slotNodes.value.has(id)).map(([questionId, index]) => {
        const { status, text } = buildStatusPill(submissionMap.value.get(questionId))
        return { questionId, index, status, statusLabel: text }
    })
})

const layoutOptions = [
    { id: 'both', icon: 'fa-columns', label: '双栏', title: '同时显示正文和答题区' },
    { id: 'left', icon: 'fa-align-left', label: '正文', title: '仅显示正文' },
    { id: 'right', icon: 'fa-pen', label: '答题区', title: '仅显示答题区' }
]

// ========== 阅读页展示信息 ==========
const modeLabel = computed(() => {
    if (currentMode.value === 'preview') return '预览模式'
    if (currentMode.value === 'review') return '批阅模式'
    if (currentMode.value === 'answer') return '答案设置'
    return '学习模式'
})

const modeIcon = computed(() => {
    if (currentMode.value === 'preview') return 'fa-eye'
    if (currentMode.value === 'review') return 'fa-clipboard-check'
    if (currentMode.value === 'answer') return 'fa-key'
    return 'fa-book-open'
})

const subject = computed(() => activeArticle.value?.series || '')

const dateLabel = computed(() => {
    const date = activeArticle.value?.date || ''
    return date ? date.replace(/-/g, '.') : ''
})

const progressPercent = computed(() => Math.round(readingProgress.value))

const submittedCount = computed(() => answerSheet.value.filter(q => q.status !== 'unsubmitted').length)

// ========== 工具函数 ==========
function escapeUnderscoresInMath(markdown) {
    return markdown.replace(/(\$\$[^$]*\$\$|\$[^$]*\$)/g, (match) => {
        return match.replace(/_/g, '\\_')
    })
}

function renderMarkdown(markdown) {
    const safe = escapeUnderscoresInMath(markdown)
    return marked.parse(safe)
}

// ========== 题目占位符注入 ==========
// 题目文本映射：questionId → 题目内容（供错题本自动收集使用）
const questionTextMap = ref(new Map())

function injectQuestionSlots(markdown) {
    questionTextMap.value = new Map()

    // 缩进 4 空格或制表符的独行占位符会被 Markdown 当成代码块（卡片变成一行纯文本），先归一化
    markdown = normalizeMarkerIndentation(markdown)

    // 第一遍：大题分组框。
    // 区间标记【题干N-M】与最后一个小题占位符之间没有 `---`（同一栏）时，
    // 用一个大框包住公共题干及全部小题（纯样式作用，不影响解析）
    const lines = markdown.split('\n')
    const openLines = new Map()   // 行号 → 打开次数
    const closeLines = new Map()  // 行号 → 关闭次数
    for (let i = 0; i < lines.length; i++) {
        const stemMatch = lines[i].match(STEM_TOKEN_ONE)
        if (!stemMatch) continue
        const n = Number(stemMatch[1])
        const m = stemMatch[2] ? Number(stemMatch[2]) : n
        if (m <= n) continue // 单题标记或非法区间不分组

        // 找区间终点：
        //   优先用区间内最后一个小题的题干标记行，再向后扫描到其内容结束
        //   （遇到 `---`、下一个题干标记、`#` 标题或文档末尾为止；答题占位符行不结束，便于同栏混排）
        let lastStemLine = -1    // 区间内最后一个小题（单题）题干标记行
        let lastAnswerLine = -1  // 区间内最后一个答题占位符行
        for (let j = i + 1; j < lines.length; j++) {
            const sm = lines[j].match(STEM_TOKEN_ONE)
            if (sm && sm[2] === undefined) {
                const id = Number(sm[1])
                if (id >= n && id <= m) lastStemLine = j
            }
            for (const am of lines[j].matchAll(ANSWER_TOKEN)) {
                const id = am[1] === '' ? null : Number(am[1])
                if (id !== null && id >= n && id <= m) lastAnswerLine = j
            }
        }

        let closeLine
        if (lastStemLine !== -1) {
            // 从最后小题题干标记之后扫描内容结束位置
            closeLine = lastStemLine
            for (let j = lastStemLine + 1; j < lines.length; j++) {
                const t = lines[j].trim()
                if (t === '---' || STEM_TOKEN_ONE.test(lines[j]) || /^#\s/.test(t)) {
                    closeLine = j - 1
                    break
                }
                closeLine = j
            }
        } else if (lastAnswerLine !== -1) {
            closeLine = lastAnswerLine
        } else {
            continue
        }

        // 区间起点到终点之间出现 `---` 说明跨栏（如布局 B），不分组
        let hasSep = false
        for (let j = i; j <= closeLine; j++) {
            if (lines[j].trim() === '---') {
                hasSep = true
                break
            }
        }
        if (hasSep) continue

        openLines.set(i, (openLines.get(i) || 0) + 1)
        closeLines.set(closeLine, (closeLines.get(closeLine) || 0) + 1)
    }

    // 按行重建：组开始行前插入 `<div class="question-group">` + 空行，组结束行后插入 空行 + `</div>`
    const groupedLines = []
    for (let i = 0; i < lines.length; i++) {
        for (let k = 0; k < (openLines.get(i) || 0); k++) {
            groupedLines.push('<div class="question-group">', '')
        }
        groupedLines.push(lines[i])
        for (let k = 0; k < (closeLines.get(i) || 0); k++) {
            groupedLines.push('', '</div>')
        }
    }
    const groupedMarkdown = groupedLines.join('\n')

    // 第二遍：渲染 markdown
    //   答题标记 → 答题卡片（构建 questionId → 显示顺序号 映射）
    //   题干标记 → 样式化题号标签（显示顺序号，如「第 1 题」「第 1-3 题」，与实际 id 无关）
    let autoCounter = 1
    const usedIndices = new Set()
    const idOrderMap = new Map()      // questionId → 显示顺序号（从 1 按出现顺序递增）

    const processed = groupedMarkdown
        .replace(ANSWER_TOKEN, (_, numericId) => {
            let questionId
            if (numericId !== '') {
                questionId = String(numericId)
                usedIndices.add(Number(numericId))
            } else {
                while (usedIndices.has(autoCounter)) autoCounter++
                questionId = String(autoCounter)
                usedIndices.add(autoCounter)
                autoCounter++
            }
            idOrderMap.set(questionId, idOrderMap.size + 1)
            return `<div class="question-slot" data-question-id="${questionId}"></div>`
        })
        .replace(STEM_TOKEN, (_, n, m2) => {
            const on = idOrderMap.get(String(n))
            const om = m2 ? idOrderMap.get(String(m2)) : undefined
            const start = on ?? Number(n)
            const end = m2 ? (om ?? Number(m2)) : null
            return `<span class="stem-label" data-stem-id="${n}" data-stem-end="${m2 || n}">第 ${start}${end !== null ? '-' + end : ''} 题</span>`
        })

    // 题干映射与错题本 / 错题训练共用同一套解析规则（含旧课件的紧邻题目回退）
    questionTextMap.value = buildQuestionTextMap(markdown)

    return { markdown: processed, order: idOrderMap }
}

// ========== 双栏布局解析 ==========
function parseMarkdownWithSidebar(markdown) {
    const lines = markdown.split('\n')
    const sections = []
    let currentSection = null
    let i = 0

    while (i < lines.length) {
        const trimmed = lines[i].trim()
        if (trimmed.startsWith('# ')) {
            if (currentSection) sections.push(currentSection)
            currentSection = {
                h1: trimmed,
                mainContent: [],
                sidebarContent: [],
                isCollectingMain: true,
                hasSeenFirstSep: false,
                hasSeenSecondSep: false
            }
            i++
            continue
        }

        if (!currentSection) { i++; continue }

        if (trimmed === '---') {
            if (!currentSection.hasSeenFirstSep) {
                currentSection.hasSeenFirstSep = true
                currentSection.isCollectingMain = false
                i++
                continue
            } else if (!currentSection.hasSeenSecondSep) {
                currentSection.hasSeenSecondSep = true
                currentSection.isCollectingMain = true
                i++
                continue
            }
        }

        if (currentSection.isCollectingMain) {
            currentSection.mainContent.push(lines[i])
        } else {
            currentSection.sidebarContent.push(lines[i])
        }
        i++
    }

    if (currentSection) sections.push(currentSection)
    return sections
}

// 以每个h1 section为单位的双栏渲染（保持左右列一一对应）
function renderMarkdownWithSidebar(markdown, sections) {
    if (sections.length === 0) return renderMarkdown(markdown)

    // 保留第一个章节之前的导读和题目。
    const firstHeading = markdown.search(/^[ \t]*# /m)
    let html = renderMarkdown(markdown.slice(0, firstHeading))
    sections.forEach(section => {
        const mainMd = section.mainContent.join('\n').trim()
        const sidebarMd = section.sidebarContent.join('\n').trim()
        const hasSidebar = sidebarMd && sidebarMd.length > 0

        if (!hasSidebar) {
            html += renderMarkdown(section.h1 + '\n' + mainMd)
        } else {
            // h1 放在双栏容器外部，确保在"仅答题区"模式下仍可见
            const h1Html = renderMarkdown(section.h1)
            const mainHtml = renderMarkdown(mainMd)
            const sidebarHtml = renderMarkdown(sidebarMd)
            html += `
        ${h1Html}
        <div class="detail-section-two-column">
          <div class="detail-main-column">${mainHtml}</div>
          <div class="detail-sidebar-column">${sidebarHtml}</div>
        </div>
      `
        }
    })

    return html
}

// ========== 数据库操作 ==========
async function loadQuestionAnswerKeys(blogId) {
    if (!blogId) return new Map()
    try {
        if (currentMode.value === 'answer') {
            const keys = await learningGateway.getAnswerKeys(blogId)
            return new Map(keys.map(item => [String(item.questionId), {
                blog_id: blogId, question_id: String(item.questionId),
                answer_text: item.answerText, auto_grade: item.autoGrade, updated_at: item.updatedAt
            }]))
        }
        loadedStudyState = currentMode.value === 'review'
            ? await learningGateway.getAdministratorState(blogId, studentId.value)
            : await learningGateway.getLearnerState(blogId)
        return new Map((loadedStudyState.questions || []).map(item => [String(item.questionId), {
            blog_id: blogId, question_id: String(item.questionId),
            answer_text: item.answerText || '', auto_grade: Boolean(item.autoGrade)
        }]))
    } catch (error) {
        console.error('加载答案设置失败:', error)
        return new Map()
    }
}

async function loadQuestionSubmissions(blogId, studentId) {
    if (!blogId || !studentId) return new Map()

    try {
        if (!loadedStudyState) {
            loadedStudyState = currentMode.value === 'review'
                ? await learningGateway.getAdministratorState(blogId, studentId)
                : await learningGateway.getLearnerState(blogId)
        }
        const data = (loadedStudyState.questions || []).map(item => item.submission).filter(Boolean)
        const map = new Map()
        data.forEach(item => map.set(String(item.questionId), {
            id: item.id, blog_id: item.articleId, student_id: item.learnerId,
            question_id: String(item.questionId), answer_text: item.answerText,
            review_status: item.reviewStatus, review_result: item.reviewResult,
            submitted_at: item.submittedAt, reviewed_at: item.reviewedAt
        }))
        return map
    } catch (error) {
        console.error('加载学生提交失败:', error)
        return new Map()
    }
}

// ========== 题目卡片渲染 ==========
function buildStatusPill(submission) {
    let status = 'unsubmitted'
    if (submission) {
        status = submission.review_status === 'reviewed' ? submission.review_result || 'reviewed' : 'pending'
    }
    const labels = { unsubmitted: '未提交', pending: '待批阅', reviewed: '已批阅', correct: '正确', partial: '半对', wrong: '错误' }
    return { status, text: labels[status], cls: 'is-' + status }
}

function createPill(text, className = '') {
    const span = document.createElement('span')
    span.className = `question-pill${className ? ` ${className}` : ''}`
    span.textContent = text
    return span
}

function questionAnchorId(questionId) {
    return `q-${encodeURIComponent(String(questionId))}`
}

function renderStudySlot(questionId, index) {
    const isPreview = currentMode.value === 'preview'
    const wrapper = document.createElement('div')
    wrapper.className = 'question-card question-card-study'
    wrapper.dataset.questionId = questionId
    wrapper.id = questionAnchorId(questionId)

    const submission = submissionMap.value.get(questionId)
    const isReviewed = submission?.review_status === 'reviewed'
    const { text, cls } = buildStatusPill(submission)
    const badge = createPill(text, cls)
    statusNodes.value.set(questionId, badge)

    const head = document.createElement('span')
    head.className = 'study-heading'
    head.append(createPill('第 ' + index + ' 题', 'is-number'), badge)

    const field = document.createElement('textarea')
    field.className = 'question-textarea question-textarea-study'
    field.rows = 2
    field.setAttribute('aria-label', '第 ' + index + ' 题作答')
    field.placeholder = isPreview ? '学员在这里作答（预览不可编辑）' : '在这里填写答案'
    field.value = submission?.answer_text || ''
    field.readOnly = isPreview || isReviewed
    field.classList.toggle('is-locked', isReviewed)
    wrapper.append(head, field)
    const node = { wrapper, field, head, status: badge, mode: 'study' }

    if (!isPreview) {
        const wrongBtn = document.createElement('button')
        wrongBtn.type = 'button'
        wrongBtn.className = 'question-action-btn wrong-book-action'
        wrongBtn.innerHTML = '<i aria-hidden="true" class="fas fa-book-medical"></i><span>加入错题本</span>'
        wrongBtn.addEventListener('click', () => handleAddToWrongBook(questionId, wrongBtn))
        head.append(wrongBtn)
        node.wrongBtn = wrongBtn

        // 参考答案独立展示，避免改写学生作答或错题本收录的内容。
        const reference = document.createElement('span')
        reference.className = 'question-reference-wrapper'
        reference.hidden = true
        const actionBtn = document.createElement('button')
        actionBtn.type = 'button'
        actionBtn.className = 'question-action-btn'
        actionBtn.hidden = !isReviewed
        actionBtn.textContent = '查看答案'
        actionBtn.setAttribute('aria-expanded', 'false')
        actionBtn.addEventListener('click', () => {
            reference.hidden = !reference.hidden
            reference.textContent = reference.hidden ? '' : answerKeyMap.value.get(questionId)?.answer_text || '（未设置标准答案）'
            actionBtn.setAttribute('aria-expanded', String(!reference.hidden))
            actionBtn.textContent = reference.hidden ? '查看答案' : '收起答案'
        })
        wrapper.append(actionBtn, reference)
        node.actionBtn = actionBtn
    }
    slotNodes.value.set(questionId, node)

    return wrapper
}

function setReferences(open) {
    for (const node of slotNodes.value.values()) {
        if (node.refWrapper) node.refWrapper.open = open
    }
}

function renderReviewSlot(questionId, index) {
    const wrapper = document.createElement('div')
    wrapper.className = 'question-card question-card-review'
    wrapper.dataset.questionId = questionId
    wrapper.id = questionAnchorId(questionId)

    const numberBadge = createPill(`第 ${index} 题`, 'is-number')
    wrapper.appendChild(numberBadge)

    const submission = submissionMap.value.get(questionId)
    const answerKey = answerKeyMap.value.get(questionId)

    const header = document.createElement('div')
    header.className = 'question-card-header'

    const answerBox = document.createElement('textarea')
    answerBox.className = 'question-textarea question-textarea-review'
    answerBox.rows = 3
    answerBox.readOnly = true
    answerBox.value = submission?.answer_text ?? '学生尚未提交'

    const refWrapper = document.createElement('details')
    refWrapper.open = true
    refWrapper.className = 'question-reference-wrapper'
    const refLabel = document.createElement('summary')
    refLabel.className = 'question-reference-label'
    refLabel.textContent = '参考答案'
    const refText = document.createElement('div')
    refText.className = 'question-reference-text'
    refText.textContent = answerKey?.answer_text || '（未设置参考答案）'
    refWrapper.append(refLabel, refText)

    const toolbar = document.createElement('div')
    toolbar.className = 'question-review-toolbar'

    const { text, cls } = buildStatusPill(submission)
    const status = createPill(text, cls)
    statusNodes.value.set(questionId, status)

    const correctBtn = document.createElement('button')
    correctBtn.type = 'button'
    correctBtn.className = 'question-icon-btn is-correct'
    correctBtn.innerHTML = '<i class="fas fa-check-circle"></i>'
    correctBtn.title = '正确'
    correctBtn.addEventListener('click', () => persistReviewResult(questionId, 'correct'))

    const partialBtn = document.createElement('button')
    partialBtn.type = 'button'
    partialBtn.className = 'question-icon-btn is-partial'
    partialBtn.innerHTML = '<i class="fas fa-adjust"></i>'
    partialBtn.title = '半对'
    partialBtn.addEventListener('click', () => persistReviewResult(questionId, 'partial'))

    const wrongBtn = document.createElement('button')
    wrongBtn.type = 'button'
    wrongBtn.className = 'question-icon-btn is-wrong'
    wrongBtn.innerHTML = '<i class="fas fa-times-circle"></i>'
    wrongBtn.title = '错误'
    wrongBtn.addEventListener('click', () => persistReviewResult(questionId, 'wrong'))

    toolbar.append(status, correctBtn, partialBtn, wrongBtn)
    wrapper.append(header, answerBox, refWrapper, toolbar)
    slotNodes.value.set(questionId, { wrapper, answerBox, refWrapper, status, mode: 'review', correctBtn, partialBtn, wrongBtn })

    return wrapper
}

function renderAnswerSlot(questionId, index) {
    const wrapper = document.createElement('div')
    wrapper.className = 'question-card question-card-answer'
    wrapper.dataset.questionId = questionId
    wrapper.id = questionAnchorId(questionId)

    const numberBadge = createPill(`第 ${index} 题`, 'is-number')
    wrapper.appendChild(numberBadge)

    const key = answerKeyMap.value.get(questionId) || { answer_text: '', auto_grade: false }

    const header = document.createElement('div')
    header.className = 'question-card-header'

    const textarea = document.createElement('textarea')
    textarea.className = 'question-textarea question-textarea-answer'
    textarea.rows = 3
    textarea.placeholder = '设置标准答案'
    textarea.setAttribute('aria-label', `第 ${index} 题标准答案`)
    textarea.value = key.answer_text ?? ''

    textarea.addEventListener('input', () => {
        const existing = answerKeyMap.value.get(questionId) || { blog_id: blogId.value, question_id: questionId, answer_text: '', auto_grade: false }
        answerKeyMap.value.set(questionId, { ...existing, answer_text: textarea.value })
    })

    const footer = document.createElement('div')
    footer.className = 'question-card-footer question-card-footer-between'

    const status = createPill(key.auto_grade ? '自动批阅已开启' : '自动批阅关闭', key.auto_grade ? 'is-auto' : 'is-muted')
    statusNodes.value.set(questionId, status)

    const autoWrap = document.createElement('label')
    autoWrap.className = 'question-auto-grade'
    const checkbox = document.createElement('input')
    checkbox.type = 'checkbox'
    checkbox.checked = key.auto_grade || false
    checkbox.addEventListener('change', () => {
        const existing = answerKeyMap.value.get(questionId) || { blog_id: blogId.value, question_id: questionId, answer_text: '', auto_grade: false }
        answerKeyMap.value.set(questionId, { ...existing, auto_grade: checkbox.checked })
        status.textContent = checkbox.checked ? '自动批阅已开启' : '自动批阅关闭'
        status.className = `question-pill ${checkbox.checked ? 'is-auto' : 'is-muted'}`
    })
    autoWrap.appendChild(checkbox)
    autoWrap.appendChild(document.createTextNode('启用自动批阅'))

    footer.append(status, autoWrap)
    wrapper.append(header, textarea, footer)
    slotNodes.value.set(questionId, { wrapper, textarea, status, autoWrap, mode: 'answer' })

    return wrapper
}

// 正文中的一级、二级标题生成目录。开篇没有一级标题时，二级标题也能独立导航。
function setupNavigation(container) {
    const chapters = []
    let parent = null
    headings = Array.from(container.querySelectorAll('h1, h2'))
    headings.forEach((el, index) => {
        el.id = `toc-heading-${index}`
        const item = { id: el.id, text: el.textContent.trim(), children: [] }
        if (el.tagName === 'H1') parent = item
        if (parent && el.tagName === 'H2') parent.children.push(item)
        else chapters.push(item)
    })
    tocData.value = chapters
}

async function revealColumn(el) {
    if (!el.getClientRects().length && hasSidebar.value) {
        layoutMode.value = 'both'
        await nextTick()
    }
}

async function scrollToHeading(headingId) {
    const el = headings.find(heading => heading.id === headingId)
    if (!el) return
    paging?.reveal(el)
    if (el.matches('.paged-heading')) {
        const section = el.closest('.paged-heading-row')?.nextElementSibling
        const mainColumn = section?.querySelector('.detail-main-column')
        if (mainColumn) mainColumn.scrollTop = 0
    }
    await revealColumn(el)
    alignReaderTarget(el.closest('.reader-block') || el)
}

async function scrollToQuestion(questionId) {
    const node = slotNodes.value.get(String(questionId))?.wrapper
    if (!node) return
    paging?.reveal(node)
    await revealColumn(node)
    // 同栏时展示题干，分栏时定位到实际可填写的卡片。
    const label = detailBodyRef.value?.querySelector(`.stem-label[data-stem-id="${CSS.escape(String(questionId))}"]`)
    const sameColumn = label && label.closest('.detail-sidebar-column') === node.closest('.detail-sidebar-column')
    const stemBlock = label?.closest('.stem-block')
    // 答题区式布局的题干随正文连续展示，定位时滚动到对应题干并同时高亮答题卡。
    const showStem = Boolean(stemBlock && !sameColumn && layoutMode.value !== 'right')
    const anchor = sameColumn ? label.closest('p') || label : showStem ? stemBlock : node
    focusQuestionNode(anchor.closest('.reader-block, .stem-block') || anchor, node, showStem ? stemBlock : null)
}

let clearHighlightTimer
function focusQuestionNode(node, card, stemBlock = null) {
    detailBodyRef.value?.querySelectorAll('.is-route-target').forEach(el => el.classList.remove('is-route-target'))
    window.clearTimeout(clearHighlightTimer)
    card.classList.add('is-route-target')
    stemBlock?.classList.add('is-route-target')
    clearHighlightTimer = window.setTimeout(() => {
        card.classList.remove('is-route-target')
        stemBlock?.classList.remove('is-route-target')
    }, 3200)
    alignReaderTarget(node, card)
}

// 双栏时题栏有自己的滚动位置。长题干超出一屏时优先露出作答框。
function alignReaderTarget(node, card = node) {
    const section = node.closest('.paged-section')
    if (section && window.matchMedia('(max-width: 768px)').matches) {
        const pane = node.closest('.detail-main-column, .detail-sidebar-column')
        const offset = pane?.querySelector('.question-pager')?.offsetHeight || 0
        if (pane && node.matches('h2, .reader-block, .stem-block') && !node.closest('.detail-sidebar-column')) {
            pane.scrollTop += node.getBoundingClientRect().top - pane.getBoundingClientRect().top - offset
        }
        node = section.previousElementSibling
    }
    const sidebar = node.closest('.detail-sidebar-column')
    let anchor = node
    if (sidebar && sidebar.scrollHeight > sidebar.clientHeight) {
        const stemTop = node.getBoundingClientRect().top
        const targetTop = card.getBoundingClientRect().bottom - stemTop > sidebar.clientHeight - 16
            ? card.getBoundingClientRect().top : stemTop
        sidebar.scrollBy({ top: targetTop - sidebar.getBoundingClientRect().top - 8, behavior: 'smooth' })
        anchor = sidebar
    }
    window.scrollBy({ top: anchor.getBoundingClientRect().top - getStickyChromeOffset(), behavior: 'smooth' })
}

/** 进入阅读器时若带 ?q=题号，等题卡渲染完成后精准定位并短暂高亮 */
function focusQuestionFromRoute() {
    const questionId = route.query.q
    if (!questionId) return
    scrollToQuestion(questionId)
}

function getStickyChromeOffset() {
    const toolbarHeight = tools.value && getComputedStyle(tools.value).position === 'sticky' ? tools.value.offsetHeight : 0
    return (document.querySelector('.site-header')?.offsetHeight || 0) + toolbarHeight + 16
}

function findCenterHeading() {
    const headings = detailBodyRef.value?.querySelectorAll('h1')
    if (!headings?.length) return null

    const viewCenter = window.scrollY + window.innerHeight / 2
    let closest = headings[0]
    let minDist = Infinity

    headings.forEach(h => {
        if (!h.getClientRects().length) return
        const rect = h.getBoundingClientRect()
        const hCenter = rect.top + rect.height / 2 + window.scrollY
        const dist = Math.abs(hCenter - viewCenter)
        if (dist < minDist) {
            minDist = dist
            closest = h
        }
    })

    return closest.id || null
}

// ========== 加入错题本 ==========
/**
 * 答题卡片上的「加入错题本」按钮：把当前题主动加入错题本
 * 同一来源已有记录时提示，不重复添加
 */
async function handleAddToWrongBook(questionId, btn) {
    if (!blogId.value || !studentId.value) {
        showToast('当前没有可用的学生身份，无法添加', 'error')
        return
    }

    const key = String(questionId)
    const node = slotNodes.value.get(key)
    const submission = submissionMap.value.get(key)
    const answer = node?.field?.value ?? submission?.answer_text ?? ''
    btn.disabled = true
    try {
        await wrongQuestionsStore.collectManual({
            sourceArticleId: blogId.value,
            sourceQuestionId: key,
            myAnswer: answer
        })
        showToast('已加入错题本', 'success')
        btn.innerHTML = '<i aria-hidden="true" class="fas fa-check"></i><span>已加入</span>'
    } catch (error) {
        btn.disabled = false
        if (error.code === 'wrong_book_entry_exists') {
            showToast('该题已在错题本中', 'info')
            return
        }
        console.error('加入错题本失败:', error)
        showToast(`添加失败：${error.message || '请稍后重试'}`, 'error', 5000)
    }
}

// ========== 数据持久化 ==========
async function persistStudyAnswers({ silent = false, targetQuestionId = null, keepalive = false } = {}) {
    if (isSubmitting.value) return false
    isSubmitting.value = true

    try {
        if (!blogId.value || !studentId.value) {
            if (!silent) notifyResult(false, '当前文章没有可用的学生身份，无法提交')
            return false
        }

        const rows = []
        slotNodes.value.forEach((node, questionId) => {
            if (targetQuestionId && String(targetQuestionId) !== String(questionId)) return

            const submission = submissionMap.value.get(questionId)
            if (submission?.review_status === 'reviewed') return

            // 点选题需学员明确确认，切换标签或离开页面不触发自动批阅。
            if (silent && node.choices) return
            const answer = node.field?.value || ''
            if (!submission && answer.trim() === '') return

            rows.push({
                question_id: questionId,
                answer_text: answer
            })
        })

        if (!rows.length) {
            if (!silent) notifyResult(true, '没有需要提交的内容')
            return true
        }

        await Promise.all(rows.map(row => learningGateway.submit(
            blogId.value, row.question_id, row.answer_text, { keepalive })))
        loadedStudyState = null

        if (!silent) notifyResult(true, '提交成功！')
        return true
    } finally {
        isSubmitting.value = false
    }
}

async function persistAnswerKeys({ silent = false, keepalive = false } = {}) {
    if (isSubmitting.value) return false
    isSubmitting.value = true

    try {
        if (!blogId.value) {
            if (!silent) notifyResult(false, '当前文章无效，无法保存')
            return false
        }

        const rows = []
        let hasAnyContent = false

        slotNodes.value.forEach((node, questionId) => {
            const answerText = node.textarea?.value || ''
            const autoGrade = Boolean(node.autoWrap?.querySelector('input[type="checkbox"]')?.checked)

            if (answerText.trim() !== '' || autoGrade) hasAnyContent = true
            rows.push({
                blog_id: blogId.value,
                question_id: questionId,
                answer_text: answerText,
                auto_grade: autoGrade
            })
        })

        if (!rows.length) {
            if (!silent) notifyResult(true, '没有可保存的答案设置')
            return true
        }

        if (!hasAnyContent) {
            if (!silent) notifyResult(false, '请先填写标准答案内容再保存')
            return false
        }

        await learningGateway.replaceAnswerKeys(blogId.value, rows.map(row => ({
            questionId: row.question_id,
            answerText: row.answer_text,
            autoGrade: row.auto_grade
        })), { keepalive })

        if (!silent) notifyResult(true, '保存成功！')
        return true
    } finally {
        isSubmitting.value = false
    }
}

async function persistReviewResult(questionId, reviewResult) {
    if (!blogId.value || !studentId.value) {
        notifyResult(false, '请先从管理员页面选择学生后再批阅')
        return false
    }

    const submission = submissionMap.value.get(questionId) || {}
    let reviewed
    try {
        reviewed = await learningGateway.review(blogId.value, studentId.value, questionId, reviewResult)
    } catch (error) {
        console.error('保存批阅结果失败:', error)
        notifyResult(false, '批阅保存失败，请重试')
        return false
    }

    submissionMap.value.set(questionId, {
        ...submission,
        review_status: reviewed.reviewStatus,
        review_result: reviewed.reviewResult,
        reviewed_at: reviewed.reviewedAt
    })

    const status = statusNodes.value.get(questionId)
    if (status) {
        const { text, cls } = buildStatusPill(submissionMap.value.get(questionId))
        status.textContent = text
        status.className = `question-pill ${cls}`
    }

    notifyResult(true, '批阅已保存')
    return true
}

function notifyResult(success, message) {
    showToast(message, success ? 'success' : 'error')
}

// ========== 刷新提交状态 ==========
async function refreshSubmissionStatus() {
    const blogIdValue = blogId.value
    const studentIdValue = studentId.value

    if (!blogIdValue || !studentIdValue) return

    // 刚自动批阅的题可能首次返回参考答案。与提交状态共用同一次读取。
    answerKeyMap.value = await loadQuestionAnswerKeys(blogIdValue)
    const newSubmissions = await loadQuestionSubmissions(blogIdValue, studentIdValue)
    submissionMap.value = newSubmissions

    slotNodes.value.forEach((node, questionId) => {
        const submission = submissionMap.value.get(questionId)
        const statusNode = statusNodes.value.get(questionId)

        if (statusNode) {
            const { text, cls } = buildStatusPill(submission)
            statusNode.textContent = text
            statusNode.className = `question-pill ${cls}`
        }

        if (node.mode === 'study') {
            const locked = submission?.review_status === 'reviewed'
            if (locked) node.field.value = submission.answer_text ?? ''
            if (node.choices) node.choices.sync(locked)
            else {
                node.field.readOnly = locked
                node.field.classList.toggle('is-locked', locked)
            }
            if (node.actionBtn) node.actionBtn.hidden = !locked
        }
    })
}

// ========== 初始化题目槽位（扫描所有列，包括侧栏） ==========
function initializeQuestionSlots() {
    if (!detailBodyRef.value) return

    const slotElements = Array.from(detailBodyRef.value.querySelectorAll('.question-slot'))

    // 双栏可能改变 DOM 顺序，保存时仍按占位符的原始编号取题。
    slotElements.forEach(slotEl => {
        const questionId = slotEl.dataset.questionId
        const order = questionOrder.value.get(questionId)
        if (!order) return

        let node = null
        if (currentMode.value === 'study' || currentMode.value === 'preview') {
            node = renderStudySlot(questionId, order)
        } else if (currentMode.value === 'review') {
            node = renderReviewSlot(questionId, order)
        } else if (currentMode.value === 'answer') {
            node = renderAnswerSlot(questionId, order)
        }

        if (node) {
            slotEl.replaceWith(node)
        }
    })
}

// ========== 重置状态 ==========
function resetDetailState() {
    paging = null
    questionOrder.value = new Map()
    questionTextMap.value = new Map()
    answerKeyMap.value = new Map()
    submissionMap.value = new Map()
    slotNodes.value = new Map()
    statusNodes.value = new Map()
    loadedStudyState = null
    isSubmitting.value = false
    renderedContent.value = ''
    layoutMode.value = 'both'
    hasSidebar.value = false
    tocData.value = []
    headings = []
    activeHeading.value = ''
}

// ========== 加载内容 ==========
let isRendering = false

/**
 * 管理端预览：从「我的课件」清单找到这一篇，读取当前发布版本正文。
 * 清单里没有时（例如刚导入还没刷新）用路由 query 里的元信息兜底；正文仍只走后端。
 */
async function loadPreviewArticle() {
    const query = route.query
    const localPreview = query.localPreview === '1'
    if (localPreview) {
        const key = `courseware-preview:${blogId.value}`
        const markdown = window.localStorage.getItem(key)
        if (markdown != null) {
            window.localStorage.removeItem(key)
            previewSource.value = 'local'
            previewArticle.value = {
                id: blogId.value,
                title: typeof query.title === 'string' ? query.title : `课件 ${blogId.value}`,
                series: typeof query.subject === 'string' ? query.subject : '',
                date: ''
            }
            return { article: previewArticle.value, markdown }
        }
    }

    const { articles } = await loadCoursewareLibrary()
    const found = (articles || []).find(item => Number(item.articleId) === Number(blogId.value)) || null
    const target = found || {
        articleId: blogId.value,
        title: typeof query.title === 'string' ? query.title : '',
        series: typeof query.subject === 'string' ? query.subject : '',
        logicalPath: typeof query.path === 'string' ? query.path : ''
    }

    const loaded = await loadArticleMarkdownForEditing(target)
    previewSource.value = loaded.source
    previewArticle.value = {
        id: blogId.value,
        title: target.title || `课件 ${blogId.value}`,
        series: target.series || target.subject || '',
        date: ''
    }
    return { article: previewArticle.value, markdown: loaded.markdown }
}

async function loadContent() {
    if (isRendering) return
    isRendering = true
    try {
        resetDetailState()

        // 确定模式
        const mode = route.query.mode || 'study'
        currentMode.value = ['study', 'review', 'answer', 'preview'].includes(mode) ? mode : 'study'

        if (!blogId.value) {
            renderedContent.value = '<p>文章不存在。</p>'
            blogTitle.value = '文章不存在'
            isRendering = false
            return
        }

        let blog = currentArticle.value
        let content = null

        if (currentMode.value === 'preview') {
            // 管理端预览：正文按「草稿 → 已发布正文」取，不依赖学员可见清单
            const preview = await loadPreviewArticle()
            if (!preview) {
                renderedContent.value = '<p>课件不存在或没有可读正文。</p>'
                blogTitle.value = '未找到课件'
                isRendering = false
                return
            }
            blog = preview.article
            content = preview.markdown
        } else {
            if (!blog) {
                renderedContent.value = '<p>文章未找到。</p>'
                blogTitle.value = '未找到'
                isRendering = false
                return
            }

            // 检查权限（学习模式）
            if (currentMode.value === 'study') {
                if (!authStore.isLoggedIn) {
                    renderedContent.value = '<p>请先登录后查看。</p>'
                    blogTitle.value = '请登录'
                    isRendering = false
                    return
                }
            }

            // 加载 Markdown 内容：只从数据库托管版本读取
            content = await loadArticleMarkdown(blog)
        }
        if (!content) throw new Error('文件加载失败')

        // 模板头是编辑器元数据。只去掉文首含课件字段的块，保留普通导读和分栏线。
        content = content.replace(/^\uFEFF?---[ \t]*\r?\n([\s\S]*?)\r?\n---[ \t]*(?:\r?\n|$)/,
            (block, fields) => /^(?:defaultLayout|subject|title):/m.test(fields) ? '' : block)
        content = processMarkdown(content)

        // 2. 注入题目占位符
        const slotResult = injectQuestionSlots(content)
        questionOrder.value = slotResult.order

        // 3. 检测侧栏并渲染 Markdown
        const sections = parseMarkdownWithSidebar(slotResult.markdown)
        hasSidebar.value = sections.some(s => s.sidebarContent.join('').trim().length > 0)
        renderedContent.value = renderMarkdownWithSidebar(slotResult.markdown, sections)
        blogTitle.value = blog.title
        const suffix = currentMode.value === 'study' ? ''
            : currentMode.value === 'review' ? ' · 批阅'
                : currentMode.value === 'answer' ? ' · 答案设置' : ' · 预览'
        document.title = `${blog.title}${suffix}`

        // 4. 等待 DOM 更新
        await nextTick()

        // 5. 表格独立滚动，公式在最终容器内排版。
        if (detailBodyRef.value) {
            for (const table of detailBodyRef.value.querySelectorAll('table')) {
                const frame = document.createElement('div')
                frame.className = 'reader-table'
                table.replaceWith(frame)
                frame.append(table)
            }
            await renderMath(detailBodyRef.value)
        }

        // 6. 加载答案和提交数据（预览模式不写也不读任何学习数据）
        if (currentMode.value !== 'preview') {
            answerKeyMap.value = await loadQuestionAnswerKeys(blogId.value)

            if (currentMode.value === 'study' || currentMode.value === 'review') {
                if (studentId.value) {
                    submissionMap.value = await loadQuestionSubmissions(blogId.value, studentId.value)
                }
            }
        }

        // 7. 初始化题目槽位（扫描主栏和侧栏中的全部题目）
        await nextTick()
        initializeQuestionSlots()

        if (detailBodyRef.value) {
            arrangeReaderCards(detailBodyRef.value)
            prepareReaderQuestions(detailBodyRef.value, slotNodes.value, questionTextMap.value)
            setupNavigation(detailBodyRef.value)
            paging = setupReaderPaging(detailBodyRef.value, handleReaderScroll)
            observe(detailBodyRef.value)
        }
        await nextTick()
        focusQuestionFromRoute()

        // 8. 从编辑页「导出 PDF」跳转过来时自动打开打印（浏览器里选「另存为 PDF」）
        if (currentMode.value === 'preview' && route.query.print === '1') {
            window.setTimeout(() => { printArticle() }, 400)
        }

    } catch (e) {
        console.error('加载内容失败:', e)
        blogTitle.value = '课件加载失败'
        const text = e?.code === 'courseware_content_missing'
            ? '这篇课件的正文在服务端缺失，请联系管理员恢复后再试。'
            : '无法读取文章内容，请稍后重试。'
        renderedContent.value = `<p>${text}</p>`
    } finally {
        isRendering = false
        nextTick(updateReadingProgress)
    }
}

// 导出 PDF：桌面端走浏览器打印；手机端直接生成 PDF 文件并下载
const PRINT_ASSET_TIMEOUT = 1200
const printBusy = ref(false)

/** 等公式字体与正文图片就绪，避免桌面端打印时出现空白图 */
function waitForPrintAssets() {
    if (!detailBodyRef.value) return Promise.resolve()

    const imageTasks = Array.from(detailBodyRef.value.querySelectorAll('img')).map(img => {
        if (img.complete) return Promise.resolve()
        return new Promise(resolve => {
            img.addEventListener('load', resolve, { once: true })
            img.addEventListener('error', resolve, { once: true })
        })
    })
    const tasks = [document.fonts?.ready, ...imageTasks].filter(Boolean)
    if (!tasks.length) return Promise.resolve()

    return Promise.race([
        Promise.all(tasks),
        new Promise(resolve => window.setTimeout(resolve, PRINT_ASSET_TIMEOUT))
    ])
}

function closePdfExport() {
    pdfModalRef.value?.close()
    if (pdfExportUrl) {
        URL.revokeObjectURL(pdfExportUrl)
        pdfExportUrl = ''
    }
    pdfExport.value = null
}

function handlePdfSave() {
    showToast('已开始保存，请在浏览器「下载 / 文件」中查看', 'success', 4000)
}

/** 把当前正文复制到隐藏的导出版面：单栏、无答题框、无交互控件 */
function buildPdfStage() {
    if (!detailBodyRef.value || !pdfStageBodyRef.value) return
    const clone = detailBodyRef.value.cloneNode(true)
    // 导出只使用原文排版，不包含屏幕上的卡片容器。
    clone.querySelectorAll('.reader-block').forEach(block => block.replaceWith(...block.childNodes))
    clone.classList.add('pdf-export-body')
    clone.removeAttribute('id')
    clone.querySelectorAll([
        '.question-card',
        '.question-slot',
        '.pane-divider',
        '.chapter-pager',
        '.question-pager',
        '.question-pill',
        '.question-textarea',
        '.question-card-footer',
        '.question-reference-wrapper',
        '.question-review-toolbar',
        'textarea',
        'input',
        'select',
        'button'
    ].join(',')).forEach(node => node.remove())
    clone.querySelectorAll('[id]').forEach(node => node.removeAttribute('id'))
    clone.querySelectorAll('img').forEach(img => {
        img.loading = 'eager'
        img.decoding = 'sync'
        img.classList.add('loaded')
    })
    pdfStageBodyRef.value.replaceChildren(clone)
}

async function exportPdfFile() {
    buildPdfStage()
    if (!pdfStagePaperRef.value) throw new Error('导出版面尚未准备好')
    await nextTick()
    let dismissProgress = null
    try {
        dismissProgress = showToast('正在生成 PDF，请稍候…', 'info', 3000)
        const result = await createCoursewarePdf({
            element: pdfStagePaperRef.value,
            title: blogTitle.value
        })
        closePdfExport()
        pdfExportUrl = URL.createObjectURL(result.blob)
        pdfExport.value = {
            url: pdfExportUrl,
            filename: result.filename,
            pages: result.pages,
            sizeLabel: formatFileSize(result.bytes)
        }
        await nextTick()
        pdfModalRef.value?.showModal()
        pdfModalRef.value?.querySelector('[data-pdf-save]')?.focus()
    } finally {
        if (typeof dismissProgress === 'function') dismissProgress()
    }
}

async function printArticle() {
    if (printBusy.value || !renderedContent.value) return
    printBusy.value = true
    try {
        if (prefersClientPdf() || !canUseBrowserPrint()) {
            await exportPdfFile()
            return
        }
        await waitForPrintAssets()
        await nextTick()
        window.print()
    } catch (error) {
        console.error('导出 PDF 失败:', error)
        const message = error?.code === 'content_too_long'
            ? '这篇内容过长，手机端无法一次生成 PDF，请改用电脑导出'
            : error?.code === 'empty_content'
                ? '正文为空，无法导出 PDF'
                : error?.code === 'render_failed'
                    ? '正文渲染失败，请稍后重试；若仍失败，请用系统浏览器打开'
                    : '生成 PDF 失败，请稍后重试；若仍失败，请用系统浏览器打开'
        showToast(message, 'error', 6000)
    } finally {
        printBusy.value = false
    }
}

// ========== 布局切换 ==========
function setLayout(value) {
    if (layoutMode.value === value) return
    // 首屏切换时不移动页面，长文中切换时保留正在阅读的章节。
    const current = sheet.value.getBoundingClientRect().top < 0 ? findCenterHeading() : null
    layoutMode.value = value
    if (current) nextTick(() => scrollToHeading(current))
}

async function submitAnswers() {
    if (isSubmitting.value) return
    try {
        if (currentMode.value === 'study') {
            if (await persistStudyAnswers()) await refreshSubmissionStatus()
        } else if (currentMode.value === 'answer') {
            await persistAnswerKeys()
        }
    } catch {
        notifyResult(false, '保存失败，请稍后重试')
    }
}

const resizeObserver = new ResizeObserver(handleReaderScroll)

// ========== 页面关闭前自动保存 ==========
let autoSavePromise = null
let lastAutoSaveAt = 0

function autoSaveCurrentMode() {
    if (autoSavePromise || isSubmitting.value) return
    const now = Date.now()
    if (now - lastAutoSaveAt < 1000) return
    lastAutoSaveAt = now

    let task = Promise.resolve(false)
    if (currentMode.value === 'study') {
        task = persistStudyAnswers({ silent: true, keepalive: true })
    } else if (currentMode.value === 'answer') {
        task = persistAnswerKeys({ silent: true, keepalive: true })
    }

    autoSavePromise = task
        .catch(() => {
            lastAutoSaveAt = 0
            return false
        })
        .finally(() => {
            autoSavePromise = null
        })
}

function handlePageHide() {
    autoSaveCurrentMode()
}

function handleVisibilityChange() {
    if (document.visibilityState === 'hidden') autoSaveCurrentMode()
}

// 独立作答区仅显示右栏时，将同一个错题本按钮移到可见题号旁。
watch(layoutMode, mode => {
    for (const node of slotNodes.value.values()) {
        if (!node.stemHead || !node.wrongBtn || node.choices) continue
        const target = mode === 'right' ? node.head : node.stemHead
        target.append(node.wrongBtn)
    }
})

// ========== 路由监听 ==========
watch(
    [() => route.query.mode, () => route.query.studentId],
    () => {
        autoSaveCurrentMode()
        closePdfExport()
        loadContent()
    }
)

// 同一篇课件内改 ?q= 时（例如答题卡/外链再次指定题号）只重新定位，不重新加载正文
watch(() => route.query.q, () => {
    nextTick(() => focusQuestionFromRoute())
})

// 服务端会话异步恢复完成后重新加载内容
watch(() => authStore.isLoggedIn, (loggedIn) => {
    if (loggedIn) loadContent()
})

// ========== 生命周期 ==========
onMounted(async () => {
    // 先缓存 CSRF token，离开页面时 keepalive 保存无需再发一次普通请求。
    void backendClient.prefetchCsrfToken()
    if (route.query.mode !== 'preview') {
        await blogStore.loadArticleData()
    }
    if (!detailBodyRef.value) return
    await loadContent()
    if (!detailBodyRef.value) return
    resizeObserver.observe(sheet.value)
    window.addEventListener('resize', handleReaderScroll)
    window.addEventListener('pagehide', handlePageHide)
    document.addEventListener('visibilitychange', handleVisibilityChange)
    window.addEventListener('scroll', handleReaderScroll, { passive: true })
    window.addEventListener('keydown', handleReaderKeydown)
    updateReadingProgress()
})

onUnmounted(() => {
    autoSaveCurrentMode()
    disconnect()
    closePdfExport()
    window.clearTimeout(clearHighlightTimer)
    resizeObserver.disconnect()
    window.removeEventListener('resize', handleReaderScroll)
    window.removeEventListener('pagehide', handlePageHide)
    document.removeEventListener('visibilitychange', handleVisibilityChange)
    window.removeEventListener('scroll', handleReaderScroll)
    window.removeEventListener('keydown', handleReaderKeydown)
    if (progressFrame) cancelAnimationFrame(progressFrame)
})
</script>

<style scoped src="./reader.css"></style>
<style scoped>
/* ---------- 客户端 PDF 导出：屏幕外版面 + 结果弹窗 ---------- */
.pdf-export-stage {
    position: fixed;
    top: 0;
    left: -10000px;
    z-index: -1;
    width: 682px;
    max-width: none;
    margin: 0;
    padding: 0;
    background: #fff;
    pointer-events: none;
    font-family: var(--font-body);
}

.pdf-export-paper {
    width: 682px;
    margin: 0;
    padding: 0;
    background: #fff;
    color: #1c1a14;
}

.pdf-export-title {
    margin: 0 0 22px;
    padding: 0 0 12px;
    border-bottom: 2px solid #1c1a14;
    font-family: var(--font-display);
    font-size: 27px;
    font-weight: 800;
    line-height: 1.32;
    color: #1c1a14;
}

/* 导出版面固定单栏：不继承阅读器的双栏 / 仅答题区 / 专注布局 */
.pdf-export-body {
    width: 682px !important;
    max-width: none !important;
    margin: 0 !important;
    padding: 0 !important;
    background: #fff !important;
    color: #1c1a14 !important;
    font-size: 16px !important;
    line-height: 1.75 !important;
    overflow: visible !important;
}

.pdf-export-body :deep(.detail-section-two-column) {
    display: block !important;
    margin: 0 0 20px !important;
    padding: 0 !important;
    border-bottom: 0 !important;
    gap: 0 !important;
}

.pdf-export-body :deep(.detail-main-column),
.pdf-export-body :deep(.detail-sidebar-column) {
    display: block !important;
    width: 100% !important;
    max-width: 100% !important;
    flex: none !important;
    position: static !important;
    max-height: none !important;
    overflow: visible !important;
    margin: 0 !important;
    padding: 0 !important;
    border: 0 !important;
    border-radius: 0 !important;
    background: transparent !important;
    box-shadow: none !important;
}

/* 双保险：答题框、作答控件一律不进 PDF */
.pdf-export-body :deep(.question-card),
.pdf-export-body :deep(.question-slot),
.pdf-export-body :deep(.question-pill),
.pdf-export-body :deep(.question-textarea),
.pdf-export-body :deep(.question-card-footer),
.pdf-export-body :deep(.question-reference-wrapper),
.pdf-export-body :deep(.question-review-toolbar),
.pdf-export-body :deep(textarea),
.pdf-export-body :deep(input),
.pdf-export-body :deep(select),
.pdf-export-body :deep(button) {
    display: none !important;
}

.pdf-export-body :deep(.reader-table) { overflow: visible; }
.pdf-export-body :deep(table) {
    display: table !important;
    width: 100% !important;
    max-width: 100% !important;
    overflow: visible !important;
    white-space: normal !important;
    font-size: 13px;
}

.pdf-export-body :deep(th),
.pdf-export-body :deep(td) {
    min-width: 0;
    padding: 7px 9px !important;
    white-space: normal !important;
    overflow-wrap: break-word;
    word-break: break-word;
}

.pdf-export-body :deep(pre) {
    white-space: pre-wrap;
    overflow: visible !important;
    padding: 14px 16px;
    font-size: 13px;
}

.pdf-export-body :deep(img) {
    max-width: 100% !important;
    height: auto !important;
    padding: 6px;
    border: 1px solid #d8d2c2;
    border-radius: 6px;
    background: #fff;
    box-shadow: none;
}

.pdf-export-body :deep(h1) {
    margin: 26px 0 12px;
    font-size: 24px;
    line-height: 1.35;
}

.pdf-export-body :deep(h2) {
    margin: 22px 0 10px;
    font-size: 20px;
    line-height: 1.4;
}

.pdf-export-body :deep(h3) {
    margin: 18px 0 8px;
    font-size: 17px;
    line-height: 1.45;
}

.pdf-export-body :deep(p) {
    margin: 0 0 12px;
}

.pdf-modal-overlay {
    width: min(440px, calc(100% - 32px));
    max-height: none;
    overflow: visible;
    margin: auto;
    border: none;
    background: transparent;
}

.pdf-modal-overlay::backdrop {
    background: rgba(28, 26, 20, 0.52);
}

.pdf-modal {
    max-height: 86dvh;
    overflow-y: auto;
    padding: 22px;
    border: 2px solid var(--ink);
    border-radius: var(--r-md);
    background: var(--paper-1);
    box-shadow: 6px 6px 0 var(--ink);
    color: var(--text-2);
}

.pdf-modal__head {
    display: flex;
    align-items: flex-start;
    gap: 12px;
}

.pdf-modal__icon {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 42px;
    height: 42px;
    flex-shrink: 0;
    border: 1.5px solid var(--ink);
    border-radius: var(--r-xs);
    background: var(--vermilion);
    box-shadow: 2px 2px 0 var(--ink);
    color: #fff;
    font-size: 1.1rem;
}

.pdf-modal__heading {
    flex: 1;
    min-width: 0;
}

.pdf-modal__title {
    margin: 0 0 4px;
    font-family: var(--font-display);
    font-size: 1.25rem;
    font-weight: 800;
    color: var(--ink);
}

.pdf-modal__meta {
    margin: 0;
    color: var(--text-3);
    font-size: 0.72rem;
    letter-spacing: 0.06em;
}

.pdf-modal__close {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 34px;
    height: 34px;
    flex-shrink: 0;
    border: 1.5px solid var(--ink);
    border-radius: var(--r-xs);
    background: var(--paper-1);
    color: var(--ink);
    font-size: 0.9rem;
    box-shadow: 2px 2px 0 var(--ink);
    cursor: pointer;
}

.pdf-modal__close:active {
    transform: translate(1px, 1px);
    box-shadow: 1px 1px 0 var(--ink);
}

.pdf-modal__file {
    display: flex;
    align-items: center;
    gap: 9px;
    margin: 18px 0 12px;
    padding: 12px 14px;
    border: 1.5px dashed var(--line-strong);
    border-radius: var(--r-xs);
    background: var(--paper-0);
    color: var(--ink);
    font-size: 0.86rem;
    overflow-wrap: anywhere;
}

.pdf-modal__file i {
    color: var(--vermilion);
}

.pdf-modal__hint {
    margin: 0 0 18px;
    color: var(--text-3);
    font-size: 0.8rem;
    line-height: 1.65;
}

.pdf-modal__actions {
    display: flex;
    flex-direction: column;
    gap: 10px;
}

.pdf-modal__actions .btn {
    text-decoration: none;
}

@media (max-width: 720px) {
    .pdf-modal {
        padding: 18px;
        box-shadow: 4px 4px 0 var(--ink);
    }
}

/* ---------- 打印 / 导出 PDF：只保留正文 ---------- */
@media print {
    @page {
        margin: 14mm;
    }

    .reader-tools,
    .reader-preview-nav,
    .reader-nav,
    .cover-art,
    .cover-meta,
    .reader-submit,
    .reader-up,
    .annotation-dock,
    .pdf-export-stage,
    .pdf-modal-overlay {
        display: none !important;
    }

    .reader,
    .reader-shell {
        display: block !important;
        background: #fff;
        padding: 0 !important;
        margin: 0 !important;
        max-width: none !important;
        transition: none !important;
    }

    .reader-cover {
        display: block;
        min-height: 0;
        margin: 0 0 12px;
        padding: 0;
        border: 0;
        background: #fff;
    }

    .reader-title {
        font-size: 20pt;
    }

    .reader-sheet {
        padding: 0;
        border: 0;
        border-radius: 0;
        box-shadow: none;
        background: #fff;
        max-width: none !important;
        margin: 0 !important;
        transition: none !important;
    }

    /* 布局归一：不论屏幕上是双栏 / 仅正文 / 仅答题区，导出时都展开为单栏 */
    .detail-layout-wrapper,
    .detail-layout-wrapper.layout-left,
    .detail-layout-wrapper.layout-right,
    .detail-layout-wrapper.has-sidebar-content,
    .detail-layout-wrapper:not(.has-sidebar-content) {
        display: block !important;
        max-width: none !important;
        margin: 0 !important;
        padding: 0 !important;
    }

    .detail-body :deep(.detail-section-two-column) {
        display: block !important;
        margin: 0 0 14pt;
        padding: 0;
        border-bottom: 0;
        gap: 0;
    }

    .detail-body :deep(.detail-main-column),
    .detail-body :deep(.detail-sidebar-column) {
        display: block !important;
        width: 100% !important;
        max-width: 100% !important;
        flex: none !important;
        position: static !important;
        max-height: none !important;
        overflow: visible !important;
        padding: 0 !important;
        border: 0 !important;
        border-radius: 0 !important;
        background: transparent !important;
        box-shadow: none !important;
    }

    .detail-body :deep(.detail-sidebar-column) {
        margin-top: 4pt;
    }

    /* 答题框（作答卡片）在任何布局、任何模式下都不上纸 */
    .detail-body :deep(.question-card),
    .detail-body :deep(.question-slot),
    .detail-body :deep(.question-pill),
    .detail-body :deep(.question-textarea),
    .detail-body :deep(.question-action-btn),
    .detail-body :deep(.question-card-footer),
    .detail-body :deep(.question-reference-wrapper),
    .detail-body :deep(.question-review-toolbar) {
        display: none !important;
    }

    .detail-body {
        font-size: 11pt;
        color: #000;
    }

    .detail-body :deep(h1),
    .detail-body :deep(h2),
    .detail-body :deep(h3) {
        break-after: avoid;
        page-break-after: avoid;
    }

    .detail-body :deep(.reader-table) { overflow: visible; }
    .detail-body :deep(td), .detail-body :deep(th) { min-width: 0; }

    /* 移动端打印：表格恢复为整页表格，不再横向滚动截断 */
    .detail-body :deep(table) {
        display: table !important;
        width: 100% !important;
        overflow: visible !important;
        white-space: normal !important;
        break-inside: auto;
        page-break-inside: auto;
    }

    .detail-body :deep(th) {
        white-space: normal !important;
    }

    .detail-body :deep(img) {
        break-inside: avoid;
        page-break-inside: avoid;
    }
}
</style>
