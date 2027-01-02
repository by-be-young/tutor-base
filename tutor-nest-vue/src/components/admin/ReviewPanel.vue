<!-- src/components/admin/ReviewPanel.vue -->
<template>
    <div class="panel review-panel" :class="{ 'has-detail': selectedArticle }">
        <header class="panel-head review-head">
            <div class="review-head__copy">
                <h2 class="panel-title">
                    <i aria-hidden="true" class="fas fa-pen-nib"></i>
                    批阅中心
                </h2>
            </div>
            <div class="review-head__chips">
                <span class="chip chip--cyan">
                    <i aria-hidden="true" class="fas fa-user-graduate"></i>
                    当前学员 · {{ currentStudentName }}
                </span>
            </div>
        </header>

        <div class="panel-body review-body-wrap">
            <div class="review-subjects" role="group" aria-label="学科筛选">
                <button v-for="item in subjectStats" :key="item.subject" type="button" class="review-subject"
                    :class="[`is-tone-${item.tone}`, { 'is-active': currentSubject === item.subject }]"
                    :aria-pressed="currentSubject === item.subject" @click="selectSubject(item.subject)">
                    <i aria-hidden="true" class="fas fa-book-open"></i>
                    {{ item.subject }}
                </button>
            </div>

            <div class="review-toolbar">
                <div class="seg" role="group" aria-label="批阅状态筛选">
                    <button v-for="filter in filters" :key="filter.value" type="button" class="seg__btn"
                        :class="{ 'is-active': activeFilter === filter.value }"
                        :aria-pressed="activeFilter === filter.value" @click="activeFilter = filter.value">
                        {{ filter.label }}
                        <span class="seg__count" :title="filter.count == null ? '进度暂不可用' : filter.count + ' 篇'">
                            {{ filter.count ?? '—' }}
                        </span>
                    </button>
                </div>
                <div class="input-wrap review-search">
                    <i aria-hidden="true" class="fas fa-magnifying-glass"></i>
                    <input v-model="keyword" class="input" type="search" placeholder="搜索文章标题"
                        aria-label="搜索文章标题" />
                </div>
            </div>

            <p v-if="progressError" class="field-error review-error">
                <i aria-hidden="true" class="fas fa-circle-exclamation"></i> {{ progressError }}
                <button type="button" class="btn btn--soft btn--sm" @click="loadSubmissionStatus">重新加载进度</button>
            </p>

            <div class="review-layout">
                <section ref="list" tabindex="-1" class="review-list" aria-label="批阅文章列表">
                    <div v-if="loadingProgress" class="review-skeletons" aria-hidden="true">
                        <div class="skeleton review-skeleton"></div>
                        <div class="skeleton review-skeleton"></div>
                        <div class="skeleton review-skeleton"></div>
                    </div>

                    <EmptyState v-else-if="!selectedStudentId" icon="fas fa-user-graduate" title="尚未选择学员"
                        text="在顶部切换学员。" />

                    <div v-else-if="coursewareStatus === 'loading'" class="review-skeletons" aria-hidden="true">
                        <div class="skeleton review-skeleton"></div>
                        <div class="skeleton review-skeleton"></div>
                        <div class="skeleton review-skeleton"></div>
                    </div>

                    <EmptyState v-else-if="coursewareStatus === 'error'" icon="fas fa-triangle-exclamation"
                        title="课件目录加载失败" :text="coursewareStore.error || '请稍后重试。'">
                        <button type="button" class="btn btn--soft btn--sm" @click="reloadCourseware">
                            <i aria-hidden="true" class="fas fa-rotate"></i> 重新加载
                        </button>
                    </EmptyState>

                    <EmptyState v-else-if="coursewareStatus === 'empty'" icon="fas fa-hand-holding-heart"
                        title="你还没有可见课件"
                        text="先到课件页发布课件。" />

                    <EmptyState v-else-if="grantedArticleCount === 0" icon="fas fa-shield-halved"
                        title="该学员尚未开通内容授权"
                        text="先到「权限管理」开通内容授权。" />

                    <EmptyState v-else-if="!currentSubject" icon="fas fa-folder-open" title="未选择学科"
                        text="选择一个学科。" />

                    <EmptyState v-else-if="progressError && activeFilter !== 'all'" icon="fas fa-circle-exclamation"
                        title="暂时无法筛选" text="请重新加载进度，或切换至全部文章。" />

                    <EmptyState v-else-if="filteredArticles.length === 0" icon="fas fa-mug-hot"
                        title="没有符合条件的文章" text="切换筛选条件。" />

                    <div v-else class="review-tree">
                        <ClickableTreeNode v-for="node in treeData" :key="node.name + (node.isFile ? node.blogId : '')"
                            :node="node" :badge-map="scopedPendingCountMap" badge-label="题待批阅" :tone="currentTone"
                            :initially-expanded="true" @file-click="openArticle" />
                    </div>
                </section>

                <section ref="detail" tabindex="-1" class="review-detail" aria-label="批阅详情">
                    <div v-if="selectedArticle" class="review-navigation">
                        <span class="review-context" :title="currentStudentName + ' · ' + selectedArticle.title">
                            {{ currentStudentName }} · {{ selectedArticle.title }}
                        </span>
                        <button type="button" class="btn btn--ghost btn--sm review-back" @click="backToList">
                            <i class="fas fa-arrow-left" aria-hidden="true"></i> 文章列表
                        </button>
                        <button v-if="pendingQuestions.length" type="button" class="btn btn--warm btn--sm"
                            @click="nextPending">定位待批题 · {{ pendingQuestions.length }}
                            <i class="fas fa-crosshairs" aria-hidden="true"></i>
                        </button>
                        <span v-else-if="selectedArticle.questions.length" class="chip chip--lime" role="status">暂无待批题</span>
                    </div>
                    <EmptyState v-if="!selectedArticle" icon="fas fa-hand-pointer" title="选择一篇文章开始批阅"
                        text="点击文章后，这里会显示学员作答与参考答案。" />

                    <div v-else-if="selectedArticle.loading" class="review-detail__loading">
                        <div class="skeleton review-detail__skeleton"></div>
                        <div class="skeleton review-detail__skeleton"></div>
                    </div>

                    <div v-else-if="selectedArticle.error" class="review-detail__error">
                        <p class="field-error">
                            <i aria-hidden="true" class="fas fa-triangle-exclamation"></i>
                            {{ selectedArticle.error }}
                        </p>
                        <button type="button" class="btn btn--soft btn--sm" @click="reloadDetail">
                            <i aria-hidden="true" class="fas fa-rotate"></i> 重新加载
                        </button>
                    </div>

                    <template v-else>
                        <header class="review-detail__head">
                            <div class="review-detail__title-wrap">
                                <h3 class="review-detail__title">{{ selectedArticle.title }}</h3>
                                <div class="row row--wrap review-detail__meta">
                                    <span class="chip" :class="`chip--${currentTone}`">{{ selectedArticle.series }}</span>
                                    <span v-if="selectedArticle.date" class="tag">{{ selectedArticle.date }}</span>
                                    <span v-if="selectedSubmission && selectedSubmission.total > 0 && selectedSubmission.pending > 0"
                                        class="chip chip--coral">
                                        <i aria-hidden="true" class="fas fa-inbox"></i>
                                        已交 {{ selectedSubmission.submitted }}/{{ selectedSubmission.total }} 题
                                    </span>
                                    <span v-if="selectedSubmission && selectedSubmission.total > 0 && !selectedArticle.hasAnswerKeys"
                                        class="tag">尚未设置答案</span>
                                    <span v-if="pendingOf(selectedArticle.id) > 0" class="chip chip--amber">
                                        <i aria-hidden="true" class="fas fa-hourglass-half"></i>
                                        {{ pendingOf(selectedArticle.id) }} 题待批阅
                                    </span>
                                </div>
                            </div>
                            <div class="review-detail__actions">
                                <ReferenceControls v-if="selectedArticle.questions.length" @change="setReferences" />
                                <button type="button" class="btn btn--ghost btn--sm" @click="reloadDetail">
                                    <i aria-hidden="true" class="fas fa-rotate"></i> 刷新
                                </button>
                                <button type="button" class="btn btn--soft btn--sm" @click="openOriginal">
                                    <i aria-hidden="true" class="fas fa-arrow-up-right-from-square"></i> 打开原文批阅
                                </button>
                            </div>
                        </header>

                        <EmptyState v-if="selectedArticle.questions.length === 0" icon="fas fa-inbox"
                            :title="selectedProgress ? '这篇文章还没有可批阅的作答' : '这篇课件还没有设置答案'"
                            :text="selectedProgress ? '学员提交作答后，题目会出现在这里。' : '答案设置好后学员才能提交，作答会出现在这里。'" />

                        <div v-else class="review-questions">
                            <article tabindex="-1" v-for="question in selectedArticle.questions" :key="question.questionId"
                                :id="`review-question-${question.questionId}`"
                                class="review-card" :class="[`is-tone-${currentTone}`, { 'is-deep-linked': highlightedQuestionId === question.questionId }]">
                                <header class="review-card__head">
                                    <span class="review-card__index">第 {{ question.index }} 题</span>
                                    <span class="tag mono">#{{ question.questionId }}</span>
                                    <span v-if="question.autoGrade" class="tag">自动批阅</span>
                                    <span class="review-card__status" :class="statusTone(question)">
                                        <i aria-hidden="true" class="fas" :class="statusIcon(question)"></i>
                                        {{ statusText(question) }}
                                    </span>
                                </header>

                                <div class="review-card__answers">
                                    <div class="review-answer">
                                        <span class="review-answer__label">学员作答</span>
                                        <p class="review-answer__text" :class="{ 'is-empty': !question.studentAnswer }">
                                            {{ question.studentAnswer || '未提交作答' }}
                                        </p>
                                    </div>
                                    <div class="review-answer is-reference">
                                        <button type="button" class="review-answer__label"
                                            :aria-expanded="question.referenceOpen"
                                            @click="question.referenceOpen = !question.referenceOpen">
                                            参考答案 <i aria-hidden="true" class="fas" :class="question.referenceOpen ? 'fa-chevron-up' : 'fa-chevron-down'"></i>
                                        </button>
                                        <p v-if="question.referenceOpen" class="review-answer__text" :class="{ 'is-empty': !question.referenceAnswer }">
                                            {{ question.referenceAnswer || '未设置标准答案' }}
                                        </p>
                                    </div>
                                </div>

                                <footer class="review-card__options">
                                    <span class="text-xs text-dim">批阅结果</span>
                                    <div class="review-choices">
                                        <button v-for="option in reviewOptions" :key="option.value" type="button"
                                            class="review-choice" :aria-pressed="question.reviewResult === option.value"
                                            :class="[`is-${option.value}`, { 'is-active': question.reviewResult === option.value }]"
                                            :disabled="!question.submitted || question.saving"
                                            @click="reviewQuestion(question, option.value)">
                                            <i aria-hidden="true" class="fas" :class="option.icon"></i>
                                            {{ option.label }}
                                        </button>
                                    </div>
                                </footer>
                            </article>
                        </div>
                    </template>
                </section>
            </div>
        </div>
    </div>
</template>

<script setup>
import ReferenceControls from './ReferenceControls.vue'
import { ref, computed, watch, onMounted, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { useArticleStore } from '@/stores/blogStore'
import { useCoursewareStore } from '@/stores/coursewareStore'
import { learningGateway } from '@/gateways/learningGateway'
import { buildProgressMap, isPending as progressIsPending, isUnsubmitted as progressIsUnsubmitted, isReviewed as progressIsReviewed, pendingQuestionCount, questionCountOf, submittedCountOf } from '@/utils/submissionStatus'
import { showToast } from '@/utils/toast'
import EmptyState from '@/components/ui/EmptyState.vue'
import ClickableTreeNode from './ClickableTreeNode.vue'
import { buildArticlePicker } from '@/utils/coursewareTree'

const props = defineProps({
    students: { type: Array, default: () => [] },
    selectedStudentId: { type: [String, Number], default: null },
    blogData: { type: Array, default: () => [] },
    allSubjects: { type: Array, default: () => [] },
    initialArticleId: { type: [String, Number], default: null },
    initialQuestionId: { type: String, default: '' },
    initialFilter: { type: String, default: '' },
    initialStudentId: { type: [String, Number], default: null }
})

const router = useRouter()
const articleStore = useArticleStore()
const coursewareStore = useCoursewareStore()

const currentSubject = ref('')
const activeFilter = ref(props.initialFilter || 'all')
const keyword = ref('')
const highlightedQuestionId = ref('')
const deepLinkArticleId = ref(Number(props.initialArticleId) || null)
const deepLinkQuestionId = ref(props.initialQuestionId || '')

// 每篇文章的进度：总题数 / 已提交题数 / 待批阅题数；后端已按学员权限与我的课件范围下发。
const articleProgress = ref(new Map())
const loadingProgress = ref(false)
const progressError = ref('')

const selectedArticle = ref(null)

function setReferences(open) {
    for (const question of selectedArticle.value.questions) question.referenceOpen = open
}

const list = ref(null)
const detail = ref(null)
const pendingQuestions = computed(() => (selectedArticle.value?.questions || [])
    .filter(question => question.reviewStatus === 'pending'))
let previousFile = null

function reveal(element, block = 'start') {
    element?.focus({ preventScroll: true })
    element?.scrollIntoView({ block })
}

function focusQuestion(id) {
    const card = document.getElementById(`review-question-${id}`)
    if (!card) return
    highlightedQuestionId.value = String(id)
    reveal(card, 'center')
}

function nextPending() {
    const rows = selectedArticle.value.questions
    const start = rows.findIndex(row => row.questionId === highlightedQuestionId.value)
    const next = rows.slice(start + 1).find(row => row.reviewStatus === 'pending') || pendingQuestions.value[0]
    if (next) focusQuestion(next.questionId)
}

async function backToList() {
    selectedArticle.value = null
    await nextTick()
    reveal(previousFile?.isConnected ? previousFile : list.value, 'nearest')
}

const reviewOptions = [
    { value: 'correct', label: '正确', icon: 'fa-check' },
    { value: 'partial', label: '半对', icon: 'fa-circle-half-stroke' },
    { value: 'wrong', label: '错误', icon: 'fa-xmark' }
]

function subjectTone(subject) {
    if (!subject) return 'violet'
    if (subject.includes('初中英语')) return 'amber'
    if (subject.includes('高中化学')) return 'cyan'
    if (subject.includes('高中英语')) return 'violet'
    return 'pink'
}

const currentStudent = computed(() => props.students
    .find(item => String(item.id) === String(props.selectedStudentId)) || null)

const currentStudentName = computed(() => currentStudent.value?.username || '未选择')

// 当前学员已开放权限的文章 ID；无学员或未授权时为空集合。
const grantedIds = computed(() => {
    const permissions = currentStudent.value?.permissions
    if (!Array.isArray(permissions)) return new Set()
    return new Set(permissions.map(Number).filter(Number.isFinite))
})

// 批阅范围 = 学员已授权 ∩ 我的课件；目录未加载完成前不渲染列表。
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

const grantedArticles = computed(() => props.blogData.filter(blog =>
    grantedIds.value.has(Number(blog.id))
    && coursewareStore.visibleArticleIds.has(Number(blog.id))))

const grantedArticleCount = computed(() => grantedArticles.value.length)

const grantedSubjects = computed(() => {
    const subjects = new Set()
    grantedArticles.value.forEach(blog => { if (blog.series) subjects.add(blog.series) })
    return Array.from(subjects)
})

function scopeByGrant(source) {
    const scoped = new Map()
    source.forEach((value, blogId) => {
        const id = Number(blogId)
        if (grantedIds.value.has(id)) scoped.set(id, value)
    })
    return scoped
}

// progress 已按授权范围返回；权限变更或缓存残留时仍只保留授权文章，避免筛选项与列表不一致。
const scopedProgress = computed(() => scopeByGrant(articleProgress.value))

// 目录徽标只显示积压的待批阅题数。
const scopedPendingCountMap = computed(() => {
    const map = new Map()
    scopedProgress.value.forEach((progress, articleId) => {
        if (progress.pendingReviews > 0) map.set(articleId, progress.pendingReviews)
    })
    return map
})

// 提交状态优先使用正文题数。未设置参考答案的作答也参与统计。
function progressOf(blogId) {
    return scopedProgress.value.get(Number(blogId))
}

// 待批阅：有已提交但还没批的题。
function isPendingOf(blog) {
    return progressIsPending(progressOf(blog.id))
}

// 未提交：有题目，但一题未交或没交齐。
function isUnsubmittedOf(blog) {
    return progressIsUnsubmitted(blog, progressOf(blog.id))
}

// 已批阅：题目全部交齐，且没有积压待批。
function isReviewedOf(blog) {
    return progressIsReviewed(blog, progressOf(blog.id))
}

function matchesFilter(blog, value) {
    if (value === 'pending') return isPendingOf(blog)
    if (value === 'reviewed') return isReviewedOf(blog)
    if (value === 'unsubmitted') return isUnsubmittedOf(blog)
    return true
}

const currentTone = computed(() => subjectTone(currentSubject.value))

const selectedProgress = computed(() => {
    const article = selectedArticle.value
    return article ? scopedProgress.value.get(Number(article.id)) || null : null
})

const selectedSubmission = computed(() => {
    const article = selectedArticle.value
    if (!article) return null
    const progress = selectedProgress.value
    return {
        submitted: submittedCountOf(article, progress),
        total: questionCountOf(article, progress),
        pending: pendingQuestionCount(article, progress)
    }
})

const subjectArticles = computed(() => grantedArticles.value.filter(blog => blog.series === currentSubject.value))

const subjectStats = computed(() => props.allSubjects
    .filter(subject => grantedArticles.value.some(blog => blog.series === subject))
    .map(subject => {
        const articles = grantedArticles.value.filter(blog => blog.series === subject)
        const pending = articles.filter(blog => isPendingOf(blog)).length
        return { subject, tone: subjectTone(subject), pending }
    }))

const filteredArticles = computed(() => {
    const search = keyword.value.trim().toLowerCase()
    return subjectArticles.value.filter(blog => {
        if (!matchesFilter(blog, activeFilter.value)) return false
        if (!search) return true
        return String(blog.title || '').toLowerCase().includes(search)
    })
})

// 筛选标签右侧保留数量（待批阅/已批阅/未提交/全部），只针对当前学科
const filters = computed(() => {
    const articles = subjectArticles.value
    const countBy = (value) => loadingProgress.value || progressError.value
        ? null
        : articles.filter(blog => matchesFilter(blog, value)).length
    return [
        { value: 'pending', label: '待批阅', count: countBy('pending') },
        { value: 'reviewed', label: '已批阅', count: countBy('reviewed') },
        { value: 'unsubmitted', label: '未提交', count: countBy('unsubmitted') },
        { value: 'all', label: '全部', count: articles.length }
    ]
})

const treeData = computed(() => buildArticlePicker(currentSubject.value, filteredArticles.value))

function selectSubject(subject) {
    if (currentSubject.value !== subject) selectedArticle.value = null
    currentSubject.value = subject
    keyword.value = ''
}

function pendingOf(blogId) {
    return Number(scopedPendingCountMap.value.get(Number(blogId))) || 0
}

function statusText(question) {
    if (!question.submitted) return '未提交'
    if (question.reviewStatus === 'pending') return '待批阅'
    const labels = { correct: '正确', partial: '半对', wrong: '错误' }
    return labels[question.reviewResult] || '已批阅'
}

function statusTone(question) {
    if (!question.submitted) return 'is-idle'
    if (question.reviewStatus === 'pending') return 'is-pending'
    return `is-${question.reviewResult || 'reviewed'}`
}

function statusIcon(question) {
    if (!question.submitted) return 'fa-minus'
    if (question.reviewStatus === 'pending') return 'fa-hourglass-half'
    const icons = { correct: 'fa-circle-check', partial: 'fa-circle-half-stroke', wrong: 'fa-circle-xmark' }
    return icons[question.reviewResult] || 'fa-circle-check'
}

let progressRequest = 0
async function loadSubmissionStatus() {
    const request = ++progressRequest
    loadingProgress.value = Boolean(props.selectedStudentId)
    progressError.value = ''
    if (!props.selectedStudentId) {
        articleProgress.value = new Map()
        return
    }
    try {
        const data = await learningGateway.getAdministratorProgress(props.selectedStudentId)
        if (request === progressRequest) articleProgress.value = buildProgressMap(data)
    } catch (error) {
        if (request !== progressRequest) return
        console.error('加载提交记录失败:', error)
        articleProgress.value = new Map()
        progressError.value = '提交记录加载失败。'
    } finally {
        if (request === progressRequest) loadingProgress.value = false
    }
}

async function openArticle(blogId) {
    if (!props.selectedStudentId) return
    const blog = props.blogData.find(item => Number(item.id) === Number(blogId))
    if (!blog) return

    if (list.value?.contains(document.activeElement)) previousFile = document.activeElement
    highlightedQuestionId.value = ''
    selectedArticle.value = { ...blog, questions: [], loading: true, error: '' }
    const request = selectedArticle.value
    if (window.matchMedia('(max-width: 1024px)').matches) {
        await nextTick()
        if (request !== selectedArticle.value) return
        reveal(detail.value)
    }
    try {
        const state = await learningGateway.getAdministratorState(blogId, props.selectedStudentId)
        if (request !== selectedArticle.value) return
        const questions = (state?.questions || []).map(item => {
            const submission = item.submission || null
            return {
                questionId: String(item.questionId),
                studentAnswer: submission?.answerText || '',
                submitted: Boolean(submission),
                reviewStatus: submission?.reviewStatus || 'unsubmitted',
                reviewResult: submission?.reviewResult || null,
                referenceAnswer: item.answerText || '',
                referenceOpen: true,
                autoGrade: Boolean(item.autoGrade),
                saving: false
            }
        })
        questions.sort((left, right) => {
            const leftNumber = Number(left.questionId)
            const rightNumber = Number(right.questionId)
            if (Number.isFinite(leftNumber) && Number.isFinite(rightNumber)) return leftNumber - rightNumber
            return left.questionId.localeCompare(right.questionId)
        })
        questions.forEach((question, index) => { question.index = index + 1 })
        // 学员可能在目录加载后提交。详情接口包含全部题号，用本次快照同步当前篇。
        articleProgress.value.set(Number(blog.id), {
            totalQuestions: questions.length,
            submittedQuestions: questions.filter(question => question.submitted).length,
            pendingReviews: questions.filter(question => question.reviewStatus === 'pending').length
        })
        const hasAnswerKeys = questions.some(question => question.referenceAnswer.trim())
        selectedArticle.value = { ...blog, questions, hasAnswerKeys, loading: false, error: '' }
        return selectedArticle.value
    } catch (error) {
        if (request !== selectedArticle.value) return
        selectedArticle.value = {
            ...blog,
            questions: [],
            loading: false,
            error: error.message || '加载批阅数据失败，请稍后重试。'
        }
    }
}

function reloadDetail() {
    if (selectedArticle.value) openArticle(selectedArticle.value.id)
}

async function openDeepLinkedArticle() {
    if (!deepLinkArticleId.value || loadingProgress.value) return
    if (props.initialStudentId && Number(props.selectedStudentId) !== Number(props.initialStudentId)) return
    if (coursewareStatus.value !== 'ready') return
    const blog = grantedArticles.value.find(item => Number(item.id) === Number(deepLinkArticleId.value))
    if (!blog) return

    currentSubject.value = blog.series
    if (props.initialFilter) activeFilter.value = props.initialFilter
    deepLinkArticleId.value = null
    const article = await openArticle(blog.id)
    await nextTick()
    if (article && article === selectedArticle.value && deepLinkQuestionId.value) {
        focusQuestion(deepLinkQuestionId.value)
    }
}

watch(
    [grantedArticles, coursewareStatus, loadingProgress, () => props.selectedStudentId],
    () => { openDeepLinkedArticle() },
    { flush: 'post' }
)

function openOriginal() {
    if (!selectedArticle.value || !props.selectedStudentId) return
    router.push(`/blog/${selectedArticle.value.id}?mode=review&studentId=${props.selectedStudentId}&from=admin`)
}

async function reviewQuestion(question, result) {
    const article = selectedArticle.value
    if (!article || !props.selectedStudentId || question.saving) return
    if (!question.submitted) {
        showToast('该题尚未提交，无法批阅', 'info')
        return
    }

    question.saving = true
    try {
        await learningGateway.review(article.id, props.selectedStudentId, question.questionId, result)
        if (article !== selectedArticle.value) {
            await loadSubmissionStatus()
            return
        }
        question.reviewStatus = 'reviewed'
        question.reviewResult = result
        const labels = { correct: '正确', partial: '半对', wrong: '错误' }
        showToast(`第 ${question.index} 题已批阅为「${labels[result] || result}」`, 'success')
        await loadSubmissionStatus()
    } catch (error) {
        showToast(error.message || '批阅保存失败，请稍后重试', 'error')
    } finally {
        question.saving = false
    }
}

watch(() => props.selectedStudentId, () => {
    selectedArticle.value = null
    articleProgress.value = new Map()
    previousFile = null
    loadSubmissionStatus()
})

watch(() => props.allSubjects, (subjects) => {
    if (subjects.length > 0 && !currentSubject.value) {
        currentSubject.value = subjects[0]
    }
}, { immediate: true })

// 学员切换或授权变化后，保证当前学科仍在授权范围内。
watch(grantedSubjects, (subjects) => {
    if (!subjects.includes(currentSubject.value)) {
        currentSubject.value = subjects[0] || ''
    }
}, { immediate: true })

// 授权被收回或课件移出我的认领范围时，关闭不再可批阅的详情。
watch([grantedIds, () => coursewareStore.visibleArticleIds], ([ids]) => {
    const article = selectedArticle.value
    if (!article) return
    const articleId = Number(article.id)
    if (!ids.has(articleId) || !coursewareStore.visibleArticleIds.has(articleId)) {
        selectedArticle.value = null
    }
})

onMounted(() => {
    loadSubmissionStatus()
})
</script>

<style scoped>
.review-panel {
    overflow: clip;
}

.review-head {
    align-items: flex-start;
}

.review-head__copy {
    display: flex;
    flex-direction: column;
    gap: 6px;
}

.review-head__chips {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
}

.review-body-wrap {
    display: flex;
    flex-direction: column;
    gap: 16px;
}

.review-subjects {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
}

.review-subject {
    display: inline-flex;
    align-items: center;
    gap: 8px;
    padding: 0 14px;
    border-radius: var(--r-full);
    border: 1px solid var(--line);
    background: rgba(255, 255, 255, 0.03);
    color: var(--text-2);
    font-size: 0.8rem;
    font-weight: 600;
    white-space: normal;
    overflow-wrap: anywhere;
    min-height: 40px;
    height: auto;
    transition: border-color var(--dur), background var(--dur), color var(--dur), box-shadow var(--dur);
}

.review-subject i {
    color: var(--tone-color, var(--violet-2));
    font-size: 0.74rem;
}

.review-subject:hover {
    color: var(--text-1);
    border-color: var(--tone-line, var(--line-strong));
}

.review-subject.is-active {
    color: #fff;
    border-color: var(--tone-line, rgba(139, 92, 246, 0.4));
    background: linear-gradient(120deg, var(--tone-soft, rgba(139, 92, 246, 0.16)), rgba(255, 255, 255, 0.03));
    box-shadow: 0 14px 30px -24px var(--tone-color, var(--violet));
}

.review-toolbar {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    flex-wrap: wrap;
}

.review-search {
    width: min(260px, 100%);
}

.review-search .input {
    height: 40px;
    border-radius: var(--r-full);
    font-size: 0.82rem;
}

.review-error {
    display: inline-flex;
    align-items: center;
    gap: 8px;
}

.review-navigation {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 8px;
    justify-content: space-between;
    position: sticky;
    top: 66px;
    padding-block: 6px;
    background: var(--paper-0);
    z-index: 2;
}

.review-context {
    min-width: 0;
    flex: 1 1 0;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
    font-size: .82rem;
    font-weight: 700;
}

.review-card:focus { outline-offset: -4px; }
.review-back { display: none; }
.review-layout {
    overflow-wrap: anywhere;
    display: grid;
    grid-template-columns: minmax(0, 0.95fr) minmax(0, 1.25fr);
    gap: 16px;
    align-items: start;
}

.review-list {
    display: flex;
    flex-direction: column;
    gap: 10px;
    max-height: 620px;
    overflow-y: auto;
    padding-right: 4px;
}

.review-tree {
    display: flex;
    flex-direction: column;
    gap: 8px;
}

.review-skeletons {
    display: flex;
    flex-direction: column;
    gap: 8px;
}

.review-skeleton {
    height: 58px;
    border-radius: var(--r-sm);
}

.review-detail {
    border-radius: var(--r-lg);
    border: 1px solid var(--line);
    background: rgba(255, 255, 255, 0.02);
    padding: 18px;
    min-height: 320px;
    display: flex;
    flex-direction: column;
    gap: 14px;
}

.review-detail__loading {
    display: flex;
    flex-direction: column;
    gap: 10px;
}

.review-detail__skeleton {
    height: 120px;
    border-radius: var(--r-md);
}

.review-detail__error {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
}

.review-detail__head {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 14px;
    flex-wrap: wrap;
}

.review-detail__title-wrap {
    display: flex;
    flex-direction: column;
    gap: 6px;
    min-width: 0;
}

.review-detail__title {
    font-family: var(--font-display);
    font-size: 1.1rem;
    font-weight: 800;
    line-height: 1.3;
}

.review-detail__meta {
    gap: 6px;
}

.review-detail__actions {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
}

.review-questions {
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

.review-card {
    padding: 14px;
    border-radius: var(--r-md);
    border: 1px solid var(--line);
    background: linear-gradient(160deg, rgba(255, 255, 255, 0.045), rgba(255, 255, 255, 0.012));
    display: flex;
    flex-direction: column;
    gap: 12px;
    transition: box-shadow 0.2s var(--ease-out), border-color 0.2s var(--ease-out);
}

.review-card.is-deep-linked {
    border-color: var(--cobalt);
    box-shadow: 3px 3px 0 var(--cobalt);
}

.review-card__head {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
}

.review-card__index {
    font-family: var(--font-mono);
    font-size: 0.72rem;
    font-weight: 700;
    color: var(--tone-color, var(--violet-2));
    letter-spacing: 0.06em;
}

.review-card__status {
    margin-left: auto;
    display: inline-flex;
    align-items: center;
    gap: 6px;
    height: 24px;
    padding: 0 10px;
    border-radius: var(--r-full);
    font-size: 0.68rem;
    font-weight: 700;
    border: 1px solid var(--line);
    background: rgba(255, 255, 255, 0.04);
    color: var(--text-3);
    white-space: nowrap;
}

.review-card__status.is-pending {
    color: #fde68a;
    border-color: rgba(251, 191, 36, 0.32);
    background: rgba(251, 191, 36, 0.1);
}

.review-card__status.is-correct {
    color: #d9f99d;
    border-color: rgba(163, 230, 53, 0.32);
    background: rgba(163, 230, 53, 0.1);
}

.review-card__status.is-partial {
    color: #fde68a;
    border-color: rgba(251, 191, 36, 0.32);
    background: rgba(251, 191, 36, 0.1);
}

.review-card__status.is-wrong {
    color: #fecdd3;
    border-color: rgba(251, 113, 133, 0.34);
    background: rgba(251, 113, 133, 0.1);
}

.review-card__status.is-idle {
    color: var(--text-4);
}

.review-card__answers {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
}

.review-answer {
    display: flex;
    flex-direction: column;
    gap: 6px;
    padding: 11px 12px;
    border-radius: var(--r-sm);
    border: 1px solid var(--line);
    background: rgba(255, 255, 255, 0.025);
    min-width: 0;
}

.review-answer.is-reference {
    border-style: dashed;
    border-color: var(--line-strong);
    background: rgba(255, 255, 255, 0.015);
}

.review-answer__label {
    font-size: 0.66rem;
    letter-spacing: 0.12em;
    text-transform: uppercase;
    color: var(--text-4);
    font-family: var(--font-mono);
}

.review-answer__text {
    font-size: 0.84rem;
    color: var(--text-1);
    white-space: pre-wrap;
    word-break: break-word;
    max-height: 180px;
    overflow-y: auto;
}

.review-answer__text.is-empty {
    color: var(--text-4);
    font-style: italic;
}

.review-card__options {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    flex-wrap: wrap;
    padding-top: 4px;
}

.review-choices {
    display: flex;
    align-items: center;
    gap: 6px;
    flex-wrap: wrap;
}

.review-choice {
    min-height: 40px;
    display: inline-flex;
    align-items: center;
    gap: 6px;
    height: 32px;
    padding: 0 13px;
    border-radius: var(--r-full);
    border: 1px solid var(--line);
    background: rgba(255, 255, 255, 0.03);
    color: var(--text-2);
    font-size: 0.78rem;
    font-weight: 600;
    transition: border-color var(--dur), background var(--dur), color var(--dur), transform var(--dur) var(--ease-out);
}

.review-choice:hover:not(:disabled) {
    transform: translateY(-1px);
    color: var(--text-1);
}

.review-choice:disabled {
    opacity: 0.45;
}

.review-choice.is-correct.is-active {
    color: #d9f99d;
    border-color: rgba(163, 230, 53, 0.45);
    background: rgba(163, 230, 53, 0.16);
}

.review-choice.is-partial.is-active {
    color: #fde68a;
    border-color: rgba(251, 191, 36, 0.45);
    background: rgba(251, 191, 36, 0.16);
}

.review-choice.is-wrong.is-active {
    color: #fecdd3;
    border-color: rgba(251, 113, 133, 0.45);
    background: rgba(251, 113, 133, 0.16);
}

/* 学科色调变量 */
.is-tone-cyan { --tone-color: var(--cyan); --tone-soft: rgba(34, 211, 238, 0.13); --tone-line: rgba(34, 211, 238, 0.34); }
.is-tone-violet { --tone-color: var(--violet-2); --tone-soft: rgba(139, 92, 246, 0.15); --tone-line: rgba(139, 92, 246, 0.36); }
.is-tone-amber { --tone-color: var(--amber); --tone-soft: rgba(251, 191, 36, 0.13); --tone-line: rgba(251, 191, 36, 0.34); }
.is-tone-pink { --tone-color: var(--pink); --tone-soft: rgba(244, 114, 182, 0.13); --tone-line: rgba(244, 114, 182, 0.34); }

/* 深色选择器内联样式兼容 */
.review-search .input::-webkit-search-cancel-button {
    filter: invert(0.7);
}

@media (max-width: 1024px) {
    .review-layout {
        grid-template-columns: minmax(0, 1fr);
    }

    .review-back { display: inline-flex; }
    .has-detail .review-list,
    .has-detail .review-toolbar,
    .has-detail .review-subjects,
    .review-panel:not(.has-detail) .review-detail,
    .review-head { display: none; }

    .review-panel.has-detail .review-body-wrap { padding: 0; }
    .review-detail {
        padding: 8px 12px 14px;
        scroll-margin-top: 8px;
        animation: fade-up var(--dur) var(--ease-out);
    }
    .review-card { scroll-margin-block: 90px 12px; }
    .review-navigation .btn { padding-inline: 6px; font-size: .76rem; gap: 4px; }
    .review-navigation { gap: 4px; }
    .review-context { flex-basis: 100%; }
    .review-list {
        max-height: none;
        overflow: visible;
    }

    /* 单列布局下跟随页面滚动，避免嵌套滚动 */
    .review-questions {
        max-height: none;
        overflow: visible;
        padding-right: 0;
    }
}

@media (max-width: 760px) {
    .review-body-wrap {
        padding: 18px;
    }

    .review-choices { width: 100%; }
    .review-choices .review-choice { flex: 1; padding: 0 4px; justify-content: center; }
    .review-card__answers {
        grid-template-columns: minmax(0, 1fr);
    }

    .review-detail__actions {
        width: 100%;
    }

    .review-detail__actions .btn {
        flex: 1 1 auto;
    }
}

</style>

<style scoped>
/* ==========================================================================
   Riso Campus：纸白批阅卡、墨线、三态实色印章。
   ========================================================================== */
.panel-title i {
    color: var(--vermilion);
}

.review-head .chip {
    box-shadow: 2px 2px 0 var(--ink);
}

.review-subject {
    border: 1.5px solid var(--ink);
    background: var(--paper-1);
    color: var(--text-2);
    box-shadow: 2px 2px 0 var(--ink);
}

.review-subject:hover {
    color: var(--ink);
    border-color: var(--ink);
    background: var(--paper-2);
}

.review-subject.is-active {
    color: var(--tone-text);
    border-color: var(--ink);
    background: var(--tone-color);
    box-shadow: 2px 2px 0 var(--ink);
}

.review-subject.is-active i {
    color: var(--tone-text);
}

.review-detail {
    border: 1.5px solid var(--ink);
    background: var(--paper-0);
    box-shadow: 3px 3px 0 var(--ink);
}

.review-detail__title {
    color: var(--ink);
}

.review-card {
    border: 1.5px solid var(--ink);
    background: var(--paper-1);
    box-shadow: 2px 2px 0 var(--ink);
}

.review-card__index {
    color: var(--tone-color);
}

.review-card .tag {
    background: var(--paper-2);
}

.review-card__status {
    border: 1.5px solid var(--ink);
    background: var(--paper-2);
    color: var(--text-3);
    box-shadow: 1px 1px 0 var(--ink);
}

.review-card__status.is-pending {
    color: var(--ink);
    background: var(--butter);
    border-color: var(--ink);
}

.review-card__status.is-correct {
    color: var(--ink);
    background: var(--lime);
    border-color: var(--ink);
}

.review-card__status.is-partial {
    color: var(--ink);
    background: var(--butter);
    border-color: var(--ink);
}

.review-card__status.is-wrong {
    color: var(--ink);
    background: var(--coral);
    border-color: var(--ink);
}

.review-card__status.is-idle {
    color: var(--text-3);
    background: var(--paper-2);
}

.review-answer {
    border: 1.5px solid var(--line-strong);
    background: var(--paper-1);
}

.review-answer.is-reference {
    border: 1.5px dashed var(--ink);
    background: var(--paper-2);
}

.review-answer__text {
    color: var(--ink);
}

.review-answer__label {
    color: var(--text-3);
}

.review-choice {
    border: 1.5px solid var(--ink);
    background: var(--paper-1);
    color: var(--ink);
    box-shadow: 2px 2px 0 var(--ink);
}

.review-choice:hover:not(:disabled) {
    color: var(--ink);
    background: var(--paper-2);
    transform: translate(-1px, -1px);
    box-shadow: 3px 3px 0 var(--ink);
}

.review-choice.is-correct.is-active {
    color: var(--ink);
    border-color: var(--ink);
    background: var(--lime);
}

.review-choice.is-partial.is-active {
    color: var(--ink);
    border-color: var(--ink);
    background: var(--butter);
}

.review-choice.is-wrong.is-active {
    color: var(--ink);
    border-color: var(--ink);
    background: var(--coral);
}

/* 学科色 */
.is-tone-cyan { --tone-color: var(--teal); --tone-text: var(--paper-1); }
.is-tone-violet { --tone-color: var(--cobalt); --tone-text: var(--paper-1); }
.is-tone-amber { --tone-color: var(--butter); --tone-text: var(--ink); }
.is-tone-pink { --tone-color: var(--pink); --tone-text: var(--ink); }

.review-search .input::-webkit-search-cancel-button {
    filter: none;
}

@media (max-width: 760px) {
    .review-head {
        gap: 10px;
    }

    /* 学员切换器已显示当前学员，这里不再重复一枚胶囊 */
    .review-head__chips {
        display: none;
    }

    .review-body-wrap {
        padding: 16px 18px;
        gap: 12px;
    }

    .review-toolbar {
        gap: 8px;
    }

    /* 四个批阅筛选项在窄屏改为 2×2，文字完整展示 */
    .review-toolbar .seg {
        border-radius: var(--r-lg);
        display: grid;
        grid-template-columns: repeat(2, minmax(0, 1fr));
        gap: 4px;
        width: 100%;
        padding: 5px;
    }

    .review-toolbar .seg__btn {
        width: 100%;
        min-width: 0;
        min-height: 40px;
        padding: 0 4px;
        justify-content: center;
        white-space: nowrap;
        font-size: 0.78rem;
    }

    .review-toolbar .seg__count {
        margin-left: 4px;
    }

    .review-search {
        width: 100%;
    }
}
</style>
