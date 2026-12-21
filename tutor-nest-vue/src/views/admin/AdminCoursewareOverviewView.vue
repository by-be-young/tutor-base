<!-- src/views/admin/AdminCoursewareOverviewView.vue -->
<template>
  <div class="overview">
    <div class="overview__bar">
      <div class="seg overview__tabs" role="tablist" aria-label="课件工作区">
        <button v-for="tab in tabs" :key="tab.id" type="button" role="tab" class="seg__btn"
          :class="{ 'is-active': activeTab === tab.id }" :aria-selected="activeTab === tab.id"
          :aria-controls="`courseware-tab-${tab.id}`" @click="switchTab(tab.id)">
          <i :class="tab.icon" aria-hidden="true"></i>
          <span>{{ tab.label }}</span>
          <span v-if="tab.id === 'sharing' && data.pendingUpdates" class="seg__count"
            :aria-label="data.pendingUpdates + ' 篇有更新'">{{ data.pendingUpdates }}</span>
        </button>
      </div>
      <router-link to="/admin/guide" class="overview__guide">
        <i class="fas fa-graduation-cap" aria-hidden="true"></i>
        <span>上传指南</span>
      </router-link>
    </div>

    <CoursewareDirectory v-show="activeTab === 'tree'" id="courseware-tab-tree" role="tabpanel"
      :subjects="subjects" :loading="loading" :failed="failed" :acquired="data.acquiredCount"
      :updates="data.pendingUpdates" @sharing="openSharing" @reload="reload">
      <section class="overview__storage">
        <header class="overview__head">
          <h2 class="storage-title">存储空间</h2>
          <span class="chip" :class="usageChipClass">{{ usageLabel }}</span>
        </header>
        <div class="overview__usage">
          <div class="progress" :class="usageProgressClass" role="img"
            :aria-label="`已用 ${formatBytes(usage.totalBytes)}，配额 ${quotaText}`">
            <span class="progress__bar" :style="{ width: usageWidth }"></span>
          </div>
          <p class="overview__usage-line">
            <strong>{{ formatBytes(usage.totalBytes) }}</strong>
            <span class="text-muted"> / {{ quotaText }}</span>
            <span v-if="usage.orphanCount" class="text-dim">
              · 其中 {{ usage.orphanCount }} 个未引用文件（{{ formatBytes(usage.orphanBytes) }}）可回收
            </span>
          </p>
        </div>
      </section>
    </CoursewareDirectory>

    <section v-if="answersVisited" v-show="activeTab === 'answers'" id="courseware-tab-answers" role="tabpanel">
      <AnswerPanel :blog-data="blogData" :all-subjects="allSubjects" />
    </section>

    <section v-if="activeTab === 'sharing'" id="courseware-tab-sharing" role="tabpanel">
      <AdminSharingView :initial-tab="sharingTab" />
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import CoursewareDirectory from '@/components/admin/CoursewareDirectory.vue'
import AnswerPanel from '@/components/admin/AnswerPanel.vue'
import AdminSharingView from '@/views/admin/AdminSharingView.vue'
import { coursewareGateway } from '@/gateways/coursewareGateway'
import { useArticleStore } from '@/stores/blogStore'
import { useCoursewareStore } from '@/stores/coursewareStore'
import { loadCoursewareLibrary } from '@/utils/coursewareLibrary'
import { buildCoursewareTree } from '@/utils/coursewareTree'
import { showToast } from '@/utils/toast'

const router = useRouter()
const route = useRoute()
const blogStore = useArticleStore()
const coursewareStore = useCoursewareStore()

/** 课件 / 设置答案 / 共享 三个标签；答案与共享原本是独立导航项，现已并入本页。 */
const tabs = [
  { id: 'tree', label: '课件目录', icon: 'fas fa-folder-tree' },
  { id: 'answers', label: '设置答案', icon: 'fas fa-key' },
  { id: 'sharing', label: '共享', icon: 'fas fa-share-nodes' }
]
const TAB_IDS = tabs.map(tab => tab.id)
const activeTab = ref(TAB_IDS.includes(route.query.tab) ? route.query.tab : 'tree')

const answersVisited = ref(activeTab.value === 'answers')
const sharingTab = ref('shares')
function openSharing(tab) {
  sharingTab.value = tab
  switchTab('sharing')
}

watch(activeTab, (tab, previous) => {
  if (tab === 'answers') answersVisited.value = true
  if (previous === 'sharing') {
    sharingTab.value = 'shares'
    reload()
  }
})

function switchTab(tabId) {
  activeTab.value = tabId
  if (route.query.tab === tabId) return
  router.replace({ query: { ...route.query, tab: tabId === 'tree' ? undefined : tabId } })
}

// 旧链接 /admin/answers、/admin/sharing 会带 tab 进来；也支持浏览器前进后退
watch(() => route.query.tab, tab => {
  activeTab.value = TAB_IDS.includes(tab) ? tab : 'tree'
})

const blogData = computed(() => blogStore.blogData)
const allSubjects = computed(() => {
  const subjects = new Set()
  for (const blog of blogStore.blogData) {
    if (blog.series) subjects.add(blog.series)
  }
  return Array.from(subjects).sort((left, right) => left.localeCompare(right, 'zh-CN'))
})

const loading = ref(true)
const data = reactive({
  subjects: [],
  acquiredCount: 0,
  pendingUpdates: 0,
  unreadNotifications: 0
})
const usage = reactive({
  totalBytes: 0,
  orphanCount: 0,
  orphanBytes: 0,
  quotaBytes: 0,
  usageRatio: 0,
  level: 'ok'
})

// 科目目录：数据来自「我的课件」当前发布版本清单（正文由数据库托管）
const articles = ref([])
/** 已登记的空目录（`学科/子目录`）：课件目录树由路径推导，空目录靠这份登记留住。 */
const folders = ref([])
const failed = ref(false)
const articlesBySubject = computed(() => {
  const groups = new Map()
  for (const article of articles.value) {
    const key = article.subject || '未归类'
    if (!groups.has(key)) groups.set(key, [])
    groups.get(key).push(article)
  }
  return groups
})

function articlesOf(subjectValue) {
  return articlesBySubject.value.get(subjectValue) || []
}

function foldersOf(subjectValue) {
  return folders.value.filter(path => String(path || '').split('/')[0] === subjectValue)
}

/** 概览给的科目 + 只在「我的课件」清单或目录登记里出现的科目 */
const subjects = computed(() => {
  const base = [...data.subjects]
  const known = new Set(base.map(item => item.subject))
  const extra = new Set()
  for (const subjectKey of articlesBySubject.value.keys()) {
    if (!known.has(subjectKey)) extra.add(subjectKey)
  }
  for (const path of folders.value) {
    const subjectKey = String(path || '').split('/')[0]
    if (subjectKey && !known.has(subjectKey)) extra.add(subjectKey)
  }
  for (const subject of extra) base.push({ subject, copiedCount: 0, shareCount: 0 })
  return base.map(item => {
    const list = articlesOf(item.subject)
    return {
      ...item,
      count: list.length,
      tree: buildCoursewareTree(item.subject, list, foldersOf(item.subject))
    }
  })
})

const percentText = computed(() => `${Math.round(usage.usageRatio * 100)}%`)
const quotaText = computed(() => (usage.quotaBytes > 0 ? formatBytes(usage.quotaBytes) : '未设限'))
const usageWidth = computed(() => `${Math.min(100, Math.round(usage.usageRatio * 100))}%`)

const usageChipClass = computed(() => ({
  'chip--lime': usage.level === 'ok',
  'chip--amber': usage.level === 'warn',
  'chip--coral': usage.level === 'critical'
}))

const usageLabel = computed(() => {
  if (usage.quotaBytes <= 0) return '未设限'
  if (usage.level === 'critical') return `容量告急 · ${percentText.value}`
  if (usage.level === 'warn') return `接近上限 · ${percentText.value}`
  return `余量充足 · ${percentText.value}`
})

const usageProgressClass = computed(() => ({
  'progress--warm': usage.level === 'warn',
  'progress--pink': usage.level === 'critical'
}))

function formatBytes(value) {
  const bytes = Number(value) || 0
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(2)} MB`
}

async function loadUsage() {
  try {
    Object.assign(usage, await coursewareGateway.getUsage())
  } catch (error) {
    // 用量只是辅助信息：失败不打断概览主流程
    if (typeof console !== 'undefined') console.warn('加载存储用量失败', error?.message)
  }
}

async function loadOverview() {
  try {
    const overview = await coursewareGateway.getOverview()
    data.subjects = overview.subjects
    data.acquiredCount = overview.acquiredCount
    data.pendingUpdates = overview.pendingUpdates
    data.unreadNotifications = overview.unreadNotifications
  } catch (error) {
    showToast(error?.message || '加载概览失败', 'error')
  }
}

async function loadArticles() {
  try {
    const { articles: list } = await loadCoursewareLibrary()
    articles.value = list
    failed.value = false
  } catch (error) {
    failed.value = true
    showToast(error?.message || '加载课件目录失败', 'error')
  }
}

/** 空目录登记：失败不阻塞页面，目录树退回按课件路径推导。 */
async function loadFolders() {
  try {
    folders.value = await coursewareGateway.listFolders()
  } catch {
    folders.value = []
  }
}

async function reload() {
  loading.value = true
  const library = blogStore.loadArticleData().then(() => coursewareStore.loadWorkspace(blogStore.blogData))
  await Promise.allSettled([loadOverview(), loadUsage(), loadArticles(), loadFolders(), library])
  loading.value = false
}

onMounted(reload)
</script>

<style scoped>
.overview {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.overview__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.overview__tabs {
  align-self: flex-start;
  max-width: 100%;
}

.overview__guide {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 36px;
  padding: 0 14px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--butter);
  color: var(--ink);
  font-size: 0.82rem;
  font-weight: 800;
  white-space: nowrap;
  box-shadow: 2px 2px 0 var(--ink);
  transition: transform var(--dur-fast) var(--ease-out), box-shadow var(--dur-fast) var(--ease-out);
}

.overview__guide:hover {
  transform: translate(-1px, -1px);
  box-shadow: 3px 3px 0 var(--ink);
}

.overview__guide:active {
  transform: translate(1px, 1px);
  box-shadow: 1px 1px 0 var(--ink);
}

.overview__storage {
  padding: 17px;
  border-top: 1.5px dashed var(--line-strong);
}
.overview__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  justify-content: space-between;
}
.storage-title { font-size: 14px; }
.overview__head .chip { font-size: 11px; padding: 3px 7px; }
.overview__usage .progress { margin: 12px 0 7px; height: 9px; }
.overview__usage-line { font-size: 12px; overflow-wrap: anywhere; }
@media (max-width: 760px) {
  .overview { gap: 12px; }
  .overview__tabs { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); width: 100%; flex: 1 1 100%; }
  .overview__tabs .seg__btn { justify-content: center; padding-inline: 2px; white-space: nowrap; }
  .overview__guide { margin-left: auto; }
}
@media (max-width: 480px) {
  .overview__tabs .seg__btn i { display: none; }
}
</style>
