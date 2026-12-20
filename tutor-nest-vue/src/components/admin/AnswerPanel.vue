<!-- src/components/admin/AnswerPanel.vue -->
<template>
    <div class="panel answer-panel" :class="{ 'has-detail': detail && selectedArticle }">
        <div class="panel-body answer-body">
            <div v-if="coursewareStatus === 'loading'" class="answer-skeletons" aria-hidden="true">
                <div class="skeleton answer-skeleton"></div>
                <div class="skeleton answer-skeleton"></div>
                <div class="skeleton answer-skeleton"></div>
            </div>

            <EmptyState v-else-if="coursewareStatus === 'error'" icon="fas fa-triangle-exclamation"
                title="课件目录加载失败" :text="coursewareStore.error || '请稍后重试。'">
                <button type="button" class="btn btn--soft btn--sm" @click="reloadCourseware">
                    <i aria-hidden="true" class="fas fa-rotate"></i> 重新加载
                </button>
            </EmptyState>

            <EmptyState v-else-if="coursewareStatus === 'empty'" icon="fas fa-hand-holding-heart"
                title="你还没有可见课件" />

            <template v-else>
                <button v-if="selectedArticle && dirty" type="button" class="answer-resume btn btn--soft btn--sm"
                    @click="showDetail">继续编辑 · {{ selectedArticle.title }}</button>
                <div class="answer-subjects" role="group" aria-label="学科筛选">
                    <button v-for="item in subjectStats" :key="item.subject" type="button" class="answer-subject"
                        :class="[`is-tone-${item.tone}`, { 'is-active': currentSubject === item.subject }]"
                        :aria-pressed="currentSubject === item.subject" @click="selectSubject(item.subject)">
                        <i aria-hidden="true" class="fas fa-book-open"></i>
                        {{ item.subject }}
                    </button>
                </div>

                <div class="answer-toolbar">
                    <div class="seg" role="group" aria-label="答案设置状态筛选">
                        <button v-for="filter in filters" :key="filter.value" type="button" class="seg__btn"
                            :class="{ 'is-active': activeFilter === filter.value }"
                            :aria-pressed="activeFilter === filter.value" @click="activeFilter = filter.value">
                            {{ filter.label }}
                            <span class="seg__count">{{ filter.count ?? '—' }}</span>
                        </button>
                    </div>
                    <div class="input-wrap answer-search">
                        <i aria-hidden="true" class="fas fa-magnifying-glass"></i>
                        <input v-model="keyword" class="input" type="search" placeholder="搜索文章标题"
                            aria-label="搜索文章标题" />
                    </div>
                </div>

                <div class="answer-layout">
                    <section ref="list" tabindex="-1" class="answer-list" @click.capture="rememberFile" aria-label="答案设置文章列表">
                        <div v-if="loadingKeys" class="answer-skeletons" aria-hidden="true">
                            <div class="skeleton answer-skeleton"></div>
                            <div class="skeleton answer-skeleton"></div>
                            <div class="skeleton answer-skeleton"></div>
                        </div>

                        <EmptyState v-else-if="keysError" icon="fas fa-triangle-exclamation" title="答案进度加载失败">
                            <button type="button" class="btn btn--soft btn--sm" @click="loadAnswerKeysCache">
                                重新加载答案进度
                            </button>
                        </EmptyState>

                        <EmptyState v-else-if="!currentSubject" icon="fas fa-folder-open" title="未选择学科" />

                        <EmptyState v-else-if="filteredArticles.length === 0" icon="fas fa-filter"
                            title="没有符合条件的文章" />

                        <div v-else class="answer-tree">
                            <ClickableTreeNode v-for="node in treeData" :key="node.name + (node.isFile ? node.blogId : '')"
                                :node="node" :marked-ids="completeArticleIds" marked-label="已设置" :tone="currentTone"
                                :badge-map="missingCounts" badge-label="题未填" :initially-expanded="true" @file-click="openArticle" />
                        </div>
                    </section>

                    <section v-if="selectedArticle || (!loadingKeys && !keysError && filteredArticles.length > 0)" class="answer-editor" aria-live="polite">
                        <button ref="back" type="button" class="answer-back btn btn--soft btn--sm" @click="returnToList">
                            <i class="fas fa-arrow-left" aria-hidden="true"></i>返回列表
                        </button>
                        <EmptyState v-if="!selectedArticle" icon="fas fa-pen-to-square"
                            title="选择一篇文章开始设置答案"
                            text="从文章列表选择后，这里会出现题目与答案编辑区。" />

                        <div v-else-if="selectedArticle.loading" class="answer-editor__loading">
                            <div class="answer-editor__loading-head">
                                <div class="answer-editor__title-wrap">
                                    <h3 class="answer-editor__title">{{ selectedArticle.title }}</h3>
                                </div>
                                <button type="button" class="btn btn--soft btn--sm" @click="openOriginal">
                                    <i aria-hidden="true" class="fas fa-pen-to-square"></i>
                                    进入文章设置
                                </button>
                            </div>
                            <div class="skeleton answer-editor__skeleton"></div>
                            <div class="skeleton answer-editor__skeleton"></div>
                        </div>

                        <div v-else-if="selectedArticle.error" class="answer-editor__error">
                            <p class="field-error">
                                <i aria-hidden="true" class="fas fa-triangle-exclamation"></i>
                                {{ selectedArticle.error }}
                            </p>
                            <div class="row row--wrap">
                                <button type="button" class="btn btn--ghost btn--sm" @click="reloadArticle">
                                    <i aria-hidden="true" class="fas fa-rotate"></i> 重新加载
                                </button>
                                <button type="button" class="btn btn--soft btn--sm" @click="openOriginal">
                                    <i aria-hidden="true" class="fas fa-pen-to-square"></i> 进入文章设置
                                </button>
                            </div>
                        </div>

                        <template v-else>
                            <header class="answer-editor__head">
                                <div class="answer-editor__title-wrap">
                                    <h3 class="answer-editor__title">{{ selectedArticle.title }}</h3>
                                    <div class="row row--wrap answer-editor__meta">
                                        <span class="chip" :class="`chip--${currentTone}`">{{ selectedArticle.series }}</span>
                                        <span v-if="selectedArticle.date" class="tag">{{ selectedArticle.date }}</span>
                                        <span class="tag">{{ selectedArticle.questions.length }} 道题</span>
                                        <span v-if="unfilledCount" class="chip chip--amber">还差 {{ unfilledCount }} 题</span>
                                    </div>
                                </div>
                                <div class="answer-editor__head-actions">
                                    <span class="chip" :class="dirty ? 'chip--amber' : 'chip--lime'">
                                        <i aria-hidden="true" class="fas" :class="dirty ? 'fa-pen' : 'fa-circle-check'"></i>
                                        {{ dirty ? '待保存' : '已同步' }}
                                    </span>
                                    <button v-if="!selectedArticle.noQuestions" type="button"
                                        class="btn btn--soft btn--sm" @click="openOriginal">
                                        <i aria-hidden="true" class="fas fa-pen-to-square"></i>
                                        进入文章设置
                                    </button>
                                </div>
                            </header>

                            <EmptyState v-if="selectedArticle.questions.length === 0 && selectedArticle.noQuestions"
                                icon="fas fa-circle-info" title="该文章暂无题目"
                                text="正文里没有【@题号】占位符，无需设置答案。" />

                            <EmptyState v-else-if="selectedArticle.questions.length === 0" icon="fas fa-circle-question"
                                title="这篇文章里没有识别到题目"
                                text="可以点击「进入文章设置」进入整页答案设置模式。">
                                <button type="button" class="btn btn--soft btn--sm" @click="openOriginal">
                                    <i aria-hidden="true" class="fas fa-pen-to-square"></i>
                                    进入文章设置
                                </button>
                            </EmptyState>

                            <div v-else class="answer-questions">
                                <article v-for="question in selectedArticle.questions" :key="question.questionId"
                                    class="answer-card" :class="`is-tone-${currentTone}`">
                                    <header class="answer-card__head">
                                        <span class="answer-card__index">第 {{ question.index }} 题</span>
                                        <span class="tag mono">#{{ question.questionId }}</span>
                                        <span v-if="question.wasSet && hasAnswer(question)" class="chip chip--lime">
                                            <i aria-hidden="true" class="fas fa-circle-check"></i>
                                            已设置
                                        </span>
                                        <label class="answer-switch"
                                            :title="question.autoGrade ? '关闭自动批阅' : '开启自动批阅'">
                                            <input v-model="question.autoGrade" type="checkbox" role="switch"
                                                class="switch-input" :aria-label="`第 ${question.index} 题自动批阅`" />
                                            <span class="switch-track" aria-hidden="true">
                                                <span class="switch-thumb"></span>
                                            </span>
                                            <span class="answer-switch__text">自动批阅</span>
                                        </label>
                                    </header>
                                    <textarea v-model="question.answerText" class="textarea answer-card__input" rows="3"
                                        :placeholder="`填写第 ${question.index} 题的标准答案`"></textarea>
                                </article>
                            </div>

                            <footer v-if="!selectedArticle.noQuestions" class="answer-editor__footer">
                                <div class="answer-editor__state">
                                    <span class="chip" :class="dirty ? 'chip--amber' : 'chip--lime'">
                                        <i aria-hidden="true" class="fas" :class="dirty ? 'fa-pen' : 'fa-circle-check'"></i>
                                        {{ dirty ? '有未保存改动' : '已同步' }}
                                    </span>
                                    <span class="text-sm text-muted">
                                        共 {{ selectedArticle.questions.length }} 题 · 自动批阅
                                        {{ autoGradeCount }} 题
                                    </span>
                                </div>
                                <div class="answer-editor__actions">
                                    <button type="button" class="btn btn--primary"
                                        :disabled="saving || selectedArticle.questions.length === 0"
                                        @click="saveAnswerKeys">
                                        <i aria-hidden="true" class="fas"
                                            :class="saving ? 'fa-circle-notch fa-spin' : 'fa-cloud-arrow-up'"></i>
                                        {{ saving ? '保存中…' : '批量保存' }}
                                    </button>
                                </div>
                            </footer>
                        </template>
                    </section>
                </div>
            </template>
        </div>
    </div>
</template>

<script setup>
import { ref, computed, watch, onMounted, nextTick } from 'vue'
import { useRouter, onBeforeRouteLeave } from 'vue-router'
import { useArticleStore } from '@/stores/blogStore'
import { useCoursewareStore } from '@/stores/coursewareStore'
import { loadArticleMarkdown } from '@/utils/articleContent'
import { extractAnswerIds } from '@/utils/questionText'
import { answerProgress } from '@/utils/coursewareAnswerFilter'
import { learningGateway } from '@/gateways/learningGateway'
import { showToast } from '@/utils/toast'
import EmptyState from '@/components/ui/EmptyState.vue'
import ClickableTreeNode from './ClickableTreeNode.vue'
import { buildArticlePicker } from '@/utils/coursewareTree'

const props = defineProps({
    blogData: { type: Array, default: () => [] },
    allSubjects: { type: Array, default: () => [] }
})

const router = useRouter()
const articleStore = useArticleStore()
const coursewareStore = useCoursewareStore()

const currentSubject = ref('')
const activeFilter = ref('unset')
const keyword = ref('')

const answerKeyCounts = ref(new Map())
const loadingKeys = ref(true)
const keysError = ref(false)

const selectedArticle = ref(null)
const saving = ref(false)
const snapshot = ref('')

function subjectTone(subject) {
    if (!subject) return 'violet'
    if (subject.includes('初中英语')) return 'amber'
    if (subject.includes('高中英语')) return 'violet'
    if (subject.includes('高中化学')) return 'cyan'
    return 'pink'
}

const currentTone = computed(() => subjectTone(currentSubject.value))

const coursewareStatus = computed(() => {
    if (!coursewareStore.loaded) return coursewareStore.error ? 'error' : 'loading'
    return coursewareStore.visibleArticleIds.size === 0 ? 'empty' : 'ready'
})

function reloadCourseware() {
    coursewareStore.loadWorkspace(props.blogData).catch(() => {})
}

watch(() => [props.blogData, articleStore.loaded, articleStore.isLoading],
    ([articles, loaded, loading]) => {
        if (!loaded || loading) return
        coursewareStore.ensureWorkspace(Array.isArray(articles) ? articles : []).catch(() => {})
    }, { immediate: true })

// 答案属于课件本身，不再按学员授权过滤。
const scopedArticles = computed(() => props.blogData
    .filter(blog => coursewareStore.visibleArticleIds.has(Number(blog.id))))

const subjectArticles = computed(() => scopedArticles.value.filter(blog => blog.series === currentSubject.value))

// 当前发布正文的题数优先于历史清单。未确认题数时不凭已有答案推断整篇已完成。
const progressById = computed(() => {
    const result = new Map()
    for (const article of subjectArticles.value) {
        const saved = answerKeyCounts.value.get(Number(article.id))
        const questionCount = saved?.questionCount ?? article.questionCount
        result.set(Number(article.id), answerProgress({ questionCount }, saved?.answerCount))
    }
    return result
})

const isComplete = article => progressById.value.get(Number(article.id))?.complete
const needsAnswer = article => progressById.value.get(Number(article.id))?.pending
const completeArticleIds = computed(() => subjectArticles.value.filter(isComplete).map(article => Number(article.id)))
const missingCounts = computed(() => {
    const missing = new Map()
    for (const [id, progress] of progressById.value) {
        if (progress.total > progress.answered) missing.set(id, progress.total - progress.answered)
    }
    return missing
})

const subjectStats = computed(() => props.allSubjects
    .filter(subject => scopedArticles.value.some(blog => blog.series === subject))
    .map(subject => ({ subject, tone: subjectTone(subject) })))

// 筛选标签右侧保留数量（待设置/已设置/全部），只针对当前学科；纯讲义不进入待设置。
const filters = computed(() => {
    const articles = subjectArticles.value
    const available = !loadingKeys.value && !keysError.value
    const setCount = available ? articles.filter(isComplete).length : null
    const pendingCount = available ? articles.filter(needsAnswer).length : null
    return [
        { value: 'unset', label: '待设置', count: pendingCount },
        { value: 'set', label: '已设置', count: setCount },
        { value: 'all', label: '全部', count: articles.length }
    ]
})

const filteredArticles = computed(() => {
    const search = keyword.value.trim().toLowerCase()
    let articles = subjectArticles.value

    if (activeFilter.value === 'set') {
        articles = articles.filter(isComplete)
    } else if (activeFilter.value === 'unset') {
        articles = articles.filter(needsAnswer)
    }

    if (search) {
        articles = articles.filter(blog => String(blog.title || '').toLowerCase().includes(search))
    }

    return articles
})

const treeData = computed(() => buildArticlePicker(currentSubject.value, filteredArticles.value))

const dirty = computed(() => {
    const article = selectedArticle.value
    if (!article || article.loading || !article.questions?.length || !snapshot.value) return false
    return JSON.stringify(article.questions.map(rowsOf)) !== snapshot.value
})

const unfilledCount = computed(() => (selectedArticle.value?.questions || [])
    .filter(question => !hasAnswer(question)).length)

const autoGradeCount = computed(() => {
    const questions = selectedArticle.value?.questions || []
    return questions.filter(question => question.autoGrade && hasAnswer(question)).length
})

function rowsOf(question) {
    return {
        questionId: question.questionId,
        answerText: question.answerText,
        autoGrade: Boolean(question.autoGrade)
    }
}

function hasAnswer(row) {
    return String(row.answerText ?? '').trim().length > 0
}

function rememberProgress(articleId, rows) {
    answerKeyCounts.value.set(Number(articleId), {
        questionCount: rows.length,
        answerCount: rows.filter(hasAnswer).length
    })
}

const detail = ref(false)
const list = ref(null)
const back = ref(null)
let lastFile = null

function canLeave() {
    return !saving.value && (!dirty.value || window.confirm('当前讲义的答案还没有保存，确定放弃修改吗？'))
}
onBeforeRouteLeave(canLeave)

// 触屏浏览器点击按钮时不一定移动焦点，直接记录触发入口。
function rememberFile(event) {
    lastFile = event.target.closest('.click-file') || lastFile
}

async function showDetail() {
    detail.value = true
    await nextTick()
    if (!back.value?.offsetWidth) return
    back.value.focus({ preventScroll: true })
    back.value.scrollIntoView({ block: 'start', behavior: 'instant' })
}

async function returnToList() {
    detail.value = false
    await nextTick()
    const target = lastFile?.isConnected ? lastFile : list.value
    target?.focus({ preventScroll: true })
    target?.scrollIntoView({ block: 'center', behavior: 'instant' })
}

async function openArticle(blogId) {
    const blog = scopedArticles.value.find(item => Number(item.id) === Number(blogId))
    if (!blog) return
    if (selectedArticle.value && Number(selectedArticle.value.id) === Number(blogId) && !selectedArticle.value.error) {
        showDetail()
        return
    }
    if (!canLeave()) return
    showDetail()
    selectedArticle.value = { ...blog, questions: [], loading: true, error: '', noQuestions: false }
    const request = selectedArticle.value
    snapshot.value = ''
    try {
        const [markdown, keys] = await Promise.all([
            loadArticleMarkdown(blog),
            learningGateway.getAnswerKeys(blogId)
        ])
        if (selectedArticle.value !== request) return
        if (!markdown?.trim()) throw new Error('无法读取文章内容，请稍后重试。')
        const keyMap = new Map(keys.map(item => [String(item.questionId), item]))
        const questions = extractAnswerIds(markdown).map((questionId, index) => {
            const key = keyMap.get(questionId)
            keyMap.delete(questionId)
            return {
                questionId,
                index: index + 1,
                answerText: key?.answerText || '',
                autoGrade: Boolean(key?.autoGrade),
                wasSet: Boolean(key && hasAnswer(key))
            }
        })
        // 整组保存时原样保留历史题的设置，但不让它们冒充当前正文里的题目。
        const previousKeys = Array.from(keyMap.values(), rowsOf)
        rememberProgress(blog.id, questions)
        selectedArticle.value = { ...blog, questions, previousKeys, loading: false, error: '', noQuestions: !questions.length }
        snapshot.value = JSON.stringify(questions.map(rowsOf))
    } catch (error) {
        if (selectedArticle.value !== request) return
        selectedArticle.value = {
            ...blog, questions: [], noQuestions: false, loading: false,
            error: error.message || '加载文章题目失败，请稍后重试。'
        }
    }
}

function reloadArticle() {
    if (selectedArticle.value) openArticle(selectedArticle.value.id)
}

function openOriginal() {
    if (!selectedArticle.value) return
    router.push(`/blog/${selectedArticle.value.id}?mode=answer`)
}

function selectSubject(subject) {
    if (currentSubject.value === subject || !canLeave()) return
    currentSubject.value = subject
    keyword.value = ''
    selectedArticle.value = null
    snapshot.value = ''
}

async function loadAnswerKeysCache() {
    loadingKeys.value = true
    keysError.value = false
    try {
        const counts = await learningGateway.getAnswerKeyCounts()
        const next = new Map()
        for (const item of counts || []) {
            const id = Number(item.articleId)
            if (Number.isFinite(id)) next.set(id, {
                answerCount: Number(item.answerCount) || 0,
                questionCount: item.questionCount
            })
        }
        answerKeyCounts.value = next
    } catch (error) {
        keysError.value = true
        console.error('加载答案数据失败:', error)
    } finally {
        loadingKeys.value = false
    }
}

async function saveAnswerKeys() {
    const article = selectedArticle.value
    if (!article || saving.value || !article.questions.length) return

    const rows = article.questions.map(rowsOf)
    const empty = !rows.some(hasAnswer)
    if (empty && !article.questions.some(question => question.wasSet)) {
        showToast('请先填写至少一道题的标准答案', 'warn')
        return
    }
    if (empty && !window.confirm('确定清空这篇课件当前所有题目的参考答案吗？')) return

    saving.value = true
    try {
        await learningGateway.replaceAnswerKeys(article.id, [...rows, ...article.previousKeys])
        rememberProgress(article.id, rows)
        if (selectedArticle.value === article) {
            article.questions.forEach((question, index) => { question.wasSet = hasAnswer(rows[index]) })
            snapshot.value = JSON.stringify(rows)
        }
        showToast(`「${article.title}」答案已保存`, 'success')
    } catch (error) {
        showToast(error.message || '答案保存失败，请稍后重试', 'error')
    } finally {
        saving.value = false
    }
}

// 学科变化后保证当前学科仍有内容；文章列表变化时关闭已消失的文章。
watch(subjectStats, (stats) => {
    const subjects = stats.map(item => item.subject)
    if (!subjects.includes(currentSubject.value)) {
        currentSubject.value = subjects[0] || ''
    }
}, { immediate: true })

// 已选文章不在当前课件范围时关闭编辑器
watch([scopedArticles, () => articleStore.isLoading], ([articles, loading]) => {
    const article = selectedArticle.value
    if (!article || loading || articleStore.error) return
    if (!articles.some(blog => Number(blog.id) === Number(article.id))) {
        selectedArticle.value = null
        snapshot.value = ''
    }
})

onMounted(() => {
    loadAnswerKeysCache()
})
</script>

<style scoped>
.answer-panel {
    overflow: hidden;
}

.answer-body {
    display: flex;
    flex-direction: column;
    gap: 16px;
}

.answer-subjects {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
}

.answer-subject {
    display: inline-flex;
    align-items: center;
    gap: 8px;
    height: 36px;
    padding: 0 14px;
    border-radius: var(--r-full);
    border: 1px solid var(--line);
    background: rgba(255, 255, 255, 0.03);
    color: var(--text-2);
    font-size: 0.8rem;
    font-weight: 600;
    white-space: nowrap;
    transition: border-color var(--dur), background var(--dur), color var(--dur), box-shadow var(--dur);
}

.answer-subject i {
    color: var(--tone-color, var(--violet-2));
    font-size: 0.74rem;
}

.answer-subject:hover {
    color: var(--text-1);
    border-color: var(--tone-line, var(--line-strong));
}

.answer-subject.is-active {
    color: #fff;
    border-color: var(--tone-line, rgba(139, 92, 246, 0.4));
    background: linear-gradient(120deg, var(--tone-soft, rgba(139, 92, 246, 0.16)), rgba(255, 255, 255, 0.03));
    box-shadow: 0 14px 30px -24px var(--tone-color, var(--violet));
}

.answer-toolbar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    flex-wrap: wrap;
}

.answer-search {
    width: min(260px, 100%);
}

.answer-search .input {
    height: 40px;
    border-radius: var(--r-full);
    font-size: 0.82rem;
}

.answer-layout {
    display: grid;
    grid-template-columns: minmax(0, 0.85fr) minmax(0, 1.3fr);
    gap: 16px;
    align-items: start;
}

.answer-list {
    display: flex;
    flex-direction: column;
    gap: 10px;
    max-height: 640px;
    overflow-y: auto;
    padding-right: 4px;
}

.answer-tree {
    display: flex;
    flex-direction: column;
    gap: 8px;
}

.answer-skeletons {
    display: flex;
    flex-direction: column;
    gap: 8px;
}

.answer-skeleton {
    height: 58px;
    border-radius: var(--r-sm);
}

.answer-editor {
    border-radius: var(--r-lg);
    border: 1px solid var(--line);
    background: rgba(255, 255, 255, 0.02);
    padding: 18px;
    min-height: 320px;
    display: flex;
    flex-direction: column;
    gap: 14px;
}

.answer-editor__loading {
    display: flex;
    flex-direction: column;
    gap: 10px;
}

.answer-editor__skeleton {
    height: 130px;
    border-radius: var(--r-md);
}

.answer-editor__error {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
}

.answer-editor__head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 12px;
    flex-wrap: wrap;
}

.answer-editor__head-actions {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
}

.answer-editor__loading-head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 12px;
    flex-wrap: wrap;
}

.answer-editor__title-wrap {
    display: flex;
    flex-direction: column;
    gap: 6px;
    min-width: 0;
}

.answer-editor__title {
    font-family: var(--font-display);
    font-size: 1.1rem;
    font-weight: 800;
    line-height: 1.3;
}

.answer-editor__meta {
    gap: 6px;
}

.answer-questions {
    display: flex;
    flex-direction: column;
    gap: 12px;
    /* 题号/题目卡片较多时限制高度并内部滚动 */
    max-height: min(58vh, 560px);
    overflow-y: auto;
    overscroll-behavior: contain;
    padding-right: 4px;
    scrollbar-width: thin;
}

.answer-card {
    padding: 14px;
    border-radius: var(--r-md);
    border: 1px solid var(--line);
    background: linear-gradient(160deg, rgba(255, 255, 255, 0.045), rgba(255, 255, 255, 0.012));
    display: flex;
    flex-direction: column;
    gap: 10px;
}

.answer-card__head {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
}

.answer-card__index {
    font-family: var(--font-mono);
    font-size: 0.72rem;
    font-weight: 700;
    color: var(--tone-color, var(--violet-2));
    letter-spacing: 0.06em;
}

.answer-card__input {
    min-height: 84px;
    font-size: 0.86rem;
    line-height: 1.6;
    background: rgba(2, 4, 12, 0.35);
}

/* 自动批阅开关 */
.answer-switch {
    margin-left: auto;
    display: inline-flex;
    align-items: center;
    gap: 8px;
    cursor: pointer;
    user-select: none;
    padding: 4px 2px;
}

.switch-input {
    position: absolute;
    width: 1px;
    height: 1px;
    opacity: 0;
    pointer-events: none;
}

.switch-track {
    position: relative;
    width: 38px;
    height: 22px;
    border-radius: var(--r-full);
    background: rgba(255, 255, 255, 0.1);
    border: 1px solid var(--line-strong);
    transition: background var(--dur), border-color var(--dur);
    flex-shrink: 0;
}

.switch-thumb {
    position: absolute;
    top: 2px;
    left: 2px;
    width: 16px;
    height: 16px;
    border-radius: 50%;
    background: var(--text-3);
    transition: transform var(--dur) var(--ease-spring), background var(--dur);
}

.switch-input:checked + .switch-track {
    background: var(--grad-primary);
    border-color: transparent;
}

.switch-input:checked + .switch-track .switch-thumb {
    transform: translateX(16px);
    background: #fff;
}

.switch-input:focus-visible + .switch-track {
    outline: 2px solid var(--cyan);
    outline-offset: 3px;
}

.answer-switch__text {
    font-size: 0.72rem;
    font-weight: 600;
    color: var(--text-2);
}

.answer-editor__footer {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    flex-wrap: wrap;
    padding-top: 14px;
    border-top: 1px solid var(--line);
}

.answer-editor__state {
    display: flex;
    align-items: center;
    gap: 10px;
    flex-wrap: wrap;
}

.answer-editor__actions {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
}

/* 学科色调变量 */
.is-tone-cyan { --tone-color: var(--cyan); --tone-soft: rgba(34, 211, 238, 0.13); --tone-line: rgba(34, 211, 238, 0.34); }
.is-tone-violet { --tone-color: var(--violet-2); --tone-soft: rgba(139, 92, 246, 0.15); --tone-line: rgba(139, 92, 246, 0.36); }
.is-tone-amber { --tone-color: var(--amber); --tone-soft: rgba(251, 191, 36, 0.13); --tone-line: rgba(251, 191, 36, 0.34); }
.is-tone-pink { --tone-color: var(--pink); --tone-soft: rgba(244, 114, 182, 0.13); --tone-line: rgba(244, 114, 182, 0.34); }

.answer-search .input::-webkit-search-cancel-button {
    filter: invert(0.7);
}

@media (max-width: 1024px) {
    .answer-layout {
        grid-template-columns: minmax(0, 1fr);
    }

    .answer-list {
        max-height: none;
        overflow: visible;
    }

    /* 单列布局下跟随页面滚动，避免嵌套滚动 */
    .answer-questions {
        max-height: none;
        overflow: visible;
        padding-right: 0;
    }
}

@media (max-width: 760px) {
    .answer-body {
        padding: 18px;
        gap: 12px;
    }

    /* 学科按钮并排等宽；390px 下不再变成三行大按钮 */
    .answer-subjects {
        display: grid;
        grid-template-columns: repeat(auto-fit, minmax(92px, 1fr));
        gap: 6px;
    }

    .answer-subject {
        width: 100%;
        min-width: 0;
        min-height: 40px;
        height: auto;
        white-space: normal;
        overflow-wrap: anywhere;
        padding: 5px 7px;
        justify-content: center;
        gap: 6px;
        font-size: 0.76rem;
    }

    .answer-toolbar {
        gap: 8px;
    }

    /* 三个筛选在窄屏仍保持一行，文字与数字完整显示 */
    .answer-toolbar .seg {
        display: grid;
        grid-template-columns: repeat(3, minmax(0, 1fr));
        gap: 4px;
        width: 100%;
        padding: 5px;
    }

    .answer-toolbar .seg__btn {
        min-width: 0;
        height: 38px;
        padding: 0 6px;
        justify-content: center;
        white-space: nowrap;
        font-size: 0.74rem;
    }

    .answer-toolbar .seg__count {
        margin-left: 3px;
    }

    .answer-search {
        width: 100%;
    }

    .answer-editor {
        padding: 16px;
        min-height: 0;
    }

    .answer-editor__head-actions,
    .answer-editor__loading-head {
        width: 100%;
    }

    .answer-editor__actions {
        width: 100%;
    }

    .answer-editor__actions .btn {
        flex: 1 1 auto;
    }
}

@media (max-width: 360px) {
    .answer-subjects {
        grid-template-columns: repeat(2, minmax(0, 1fr));
    }
}
</style>

<style scoped>
/* ==========================================================================
   Riso Campus：纸白答案卡、墨线、实色学科块与开关。
   ========================================================================== */
.panel-title i {
    color: var(--vermilion);
}

.answer-subject {
    border: 1.5px solid var(--ink);
    background: var(--paper-1);
    color: var(--text-2);
    box-shadow: 2px 2px 0 var(--ink);
}

.answer-subject:hover {
    color: var(--ink);
    border-color: var(--ink);
    background: var(--paper-2);
}

.answer-subject.is-active {
    color: var(--tone-text);
    border-color: var(--ink);
    background: var(--tone-color);
    box-shadow: 2px 2px 0 var(--ink);
}

.answer-subject.is-active i {
    color: var(--tone-text);
}

.answer-editor {
    border: 1.5px solid var(--ink);
    background: var(--paper-0);
    box-shadow: 3px 3px 0 var(--ink);
}

.answer-editor__title {
    color: var(--ink);
}

.answer-card {
    border: 1.5px solid var(--ink);
    background: var(--paper-1);
    box-shadow: 2px 2px 0 var(--ink);
}

.answer-card__index {
    color: var(--ink);
}

.answer-card .tag {
    background: var(--paper-2);
}

.answer-card__input {
    border: 1.5px solid var(--ink);
    background: var(--paper-1);
}

.switch-track {
    border: 1.5px solid var(--ink);
    background: var(--paper-2);
}

.switch-thumb {
    background: var(--ink);
}

.switch-input:checked + .switch-track {
    border-color: var(--ink);
    background: var(--lime);
}

.switch-input:checked + .switch-track .switch-thumb {
    background: var(--ink);
}

.answer-switch__text {
    color: var(--ink);
}

.answer-editor__footer {
    border-top: 1.5px solid var(--ink);
}

/* 学科色 */
.is-tone-cyan { --tone-color: var(--teal); --tone-text: var(--paper-1); }
.is-tone-violet { --tone-color: var(--cobalt); --tone-text: var(--paper-1); }
.is-tone-amber { --tone-color: var(--butter); --tone-text: var(--ink); }
.is-tone-pink { --tone-color: var(--pink); --tone-text: var(--ink); }

.answer-search .input::-webkit-search-cancel-button {
    filter: none;
}
.answer-back, .answer-resume { display: none; }
@media (max-width: 1024px) {
    .answer-panel { overflow: visible; }
    .answer-panel:not(.has-detail) .answer-editor,
    .has-detail .answer-subjects,
    .has-detail .answer-toolbar,
    .has-detail .answer-list { display: none; }
    .answer-panel:not(.has-detail) .answer-resume,
    .has-detail .answer-back {
        display: inline-flex;
        align-self: flex-start;
        scroll-margin-top: 90px;
        max-width: 100%;
        white-space: normal;
        overflow-wrap: anywhere;
    }
    .has-detail .answer-editor { min-width: 0; overflow-wrap: anywhere; }
    .answer-editor__footer {
        position: sticky;
        bottom: 8px;
        background: var(--paper-0);
        padding-block: 9px;
        z-index: 2;
    }
    .answer-card__input { scroll-margin-bottom: 165px; font-size: 16px; }
}
@media (max-width: 900px) {
    .answer-editor__footer { bottom: calc(var(--dock-h) + 18px + env(safe-area-inset-bottom)); }
}
@media (max-width: 760px) {
    .has-detail .answer-body { padding: 8px; }
    .answer-editor__state .text-sm { display: none; }
    .answer-editor__footer { gap: 4px; }
    .answer-editor__actions { width: auto; }
    .answer-editor__actions .btn { padding-inline: 12px; font-size: 13px; }
    .answer-editor__state .chip { padding-inline: 7px; font-size: 11px; }
}
@media (max-width: 1024px) {
    .answer-editor__head-actions > .chip { display: none; }
    .answer-search .input { font-size: 16px; }
    .answer-editor__title, .answer-editor__meta .chip { white-space: normal; overflow-wrap: anywhere; }
    .answer-editor__footer { border-bottom: 1px solid var(--line); }
}
@media (max-height: 620px) {
    .answer-editor__footer { position: static; }
    .answer-editor__head-actions > .chip { display: inline-flex; }
}
</style>
