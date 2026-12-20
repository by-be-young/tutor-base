<template>
  <div class="perm-panel">
    <div v-if="!student || locked || status !== 'ready' || !active" class="panel panel--pad">
      <EmptyState v-if="!student" icon="fas fa-user-graduate" title="请选择学员" text="在上方选择要管理的学员。" />
      <EmptyState v-else-if="locked" icon="fas fa-user-lock" title="该学员由其他管理员认领"
        :text="'当前由 ' + (student.claimedByUsername || '其他管理员') + ' 认领，不能修改其科目或内容授权。'" />
      <div v-else-if="status === 'loading'" class="skeleton perm-skeleton" role="status" aria-label="正在加载课件"></div>
      <EmptyState v-else-if="status === 'error'" icon="fas fa-triangle-exclamation" title="课件目录加载失败">
        <button type="button" class="btn btn--soft btn--sm" @click="articleStore.loadArticleData()">重新加载</button>
      </EmptyState>
      <EmptyState v-else-if="status === 'empty'" icon="fas fa-folder-open" title="暂无可授权的课件">
        <RouterLink class="btn btn--soft btn--sm" to="/admin/courseware">前往课件目录</RouterLink>
      </EmptyState>
      <EmptyState v-else icon="fas fa-book-open" title="暂无可授权的在学科目"
        text="先为学员开通有课件的科目，再逐篇授权。">
        <button type="button" class="btn btn--soft btn--sm" @click="emit('subjects')">前往学员科目</button>
      </EmptyState>
    </div>

    <div v-else class="perm-layout">
      <aside class="panel perm-subjects" aria-label="学科切换">
        <header>
          <h2>在学科目</h2>
          <button type="button" @click="emit('subjects')"><i class="fas fa-sliders" aria-hidden="true"></i>管理</button>
        </header>
        <button v-for="(item, index) in subjects" :key="item.subject" type="button" class="perm-subject"
          :aria-pressed="active.subject === item.subject" @click="selectSubject(item.subject)">
          <i class="fas fa-book" aria-hidden="true" :style="{ background: colors[index % colors.length] }"></i>
          <span>{{ item.subject }}</span>
          <small :aria-label="'已授权 ' + item.granted + ' 篇，共 ' + item.total + ' 篇'">{{ item.granted }}/{{ item.total }}</small>
        </button>
      </aside>
      <section class="panel grants" aria-label="课件授权">
        <header class="grants__header">
          <svg viewBox="0 0 76 68" stroke="currentColor" stroke-width="2.5" stroke-linejoin="round" stroke-linecap="round"
            fill="none" aria-hidden="true">
            <g transform="rotate(-9 34 34)">
              <path fill="currentColor" d="M35 6 62 16v15q0 23-27 34Q8 54 8 31V16Z"/>
              <path fill="var(--paper-1)" d="M32 3 59 13v15q0 23-27 34Q5 51 5 28V13Z"/>
              <path fill="var(--lime)" d="M32 10 52 18v10q0 18-20 27Q12 46 12 28V18Z"/>
              <path stroke-width="5" d="m22 30 7 7 13-14"/>
            </g>
            <g transform="rotate(39 58 43)">
              <path fill="var(--butter)" d="M53 42a12 12 0 1 1 9 0v20h-9v-6h-5v-6h5Z"/>
              <circle cx="57.5" cy="31" r="4" fill="var(--paper-1)"/>
            </g>
          </svg>
          <div class="grants__title">
            <h2>{{ active.subject }}</h2>
            <select class="input" :value="active.subject" aria-label="选择在学科目" @change="selectSubject($event.target.value)">
              <option v-for="item in subjects" :key="item.subject" :value="item.subject">
                {{ item.subject }}{{ item.subject === active.subject ? '' : ' · ' + item.granted + '/' + item.total }}
              </option>
            </select>
            <div class="grants__progress">
              <span aria-live="polite">已授权 {{ active.granted }} / {{ active.total }} 篇</span>
              <span class="meter" aria-hidden="true"><span :style="{ width: (100 * active.granted / active.total) + '%' }"></span></span>
            </div>
          </div>
          <span class="grants__sync">
            <i class="fas" :class="dirty ? 'fa-pen' : 'fa-circle-check'" aria-hidden="true"></i>
            {{ saving ? '保存中' : dirty ? '待保存' : '已同步' }}
          </span>
        </header>

        <p v-if="student.isSpecialTest" class="grants__notice">特殊测试学员可访问全部课件，以下为单独记录的授权。</p>
        <div class="perm-toolbar">
          <div class="seg" role="group" aria-label="授权状态筛选">
            <button v-for="filter in filters" :key="filter.id" type="button" class="seg__btn"
              :class="{ 'is-active': filter.id === filterId }" :aria-pressed="filter.id === filterId"
              @click="filterId = filter.id">
              {{ filter.label }}<span class="seg__count">{{ filter.count }}</span>
            </button>
          </div>
          <div class="input-wrap perm-search">
            <i class="fas fa-magnifying-glass" aria-hidden="true"></i>
            <input ref="search" v-model="keyword" class="input" type="search" aria-label="搜索标题或路径"
              placeholder="搜索标题或路径" @keydown.esc="clearSearch" />
            <button v-if="keyword" type="button" aria-label="清空搜索" @click="clearSearch">
              <i class="fas fa-circle-xmark" aria-hidden="true"></i>
            </button>
          </div>
        </div>

        <EmptyState v-if="!matched.length" icon="fas fa-filter" title="没有符合条件的课件">
          <button type="button" class="btn btn--soft btn--sm" @click="resetFilters">查看全部</button>
        </EmptyState>
        <template v-else>
          <div class="perm-bulk">
            <label>
              <input class="perm-check" type="checkbox" :checked="checked === matched.length"
                :indeterminate="checked > 0 && checked < matched.length" :disabled="saving"
                @change="apply(matched.map(item => item.id), $event.target.checked)" />
              {{ checked === matched.length ? '取消全选' : '全选' }}{{ narrowing ? '匹配项' : '本学科' }} · {{ matched.length }} 篇
            </label>
            <button v-if="folders.length" type="button" @click="toggleAll">
              <i class="fas" :class="allOpen ? 'fa-angles-up' : 'fa-angles-down'" aria-hidden="true"></i>
              {{ allOpen ? '全部收起' : '全部展开' }}
            </button>
          </div>
          <div class="perm-tree">
            <PermissionTreeNode v-for="node in tree" :key="node.isFile ? 'file:' + node.blogId : node.path"
              :node="node" :granted="granted" :collapsed="collapsed" :disabled="saving"
              :narrowing="narrowing" :duplicates="duplicates" @change="apply" @fold="toggle" />
          </div>
        </template>
      </section>
    </div>
    <footer v-if="dirty && student && !locked" class="panel perm-footer">
      <div class="perm-footer__info">
        <strong :title="student.username">{{ student.username }}</strong>
        <small>有未保存改动</small>
      </div>
      <button v-if="adminStore.canUndoGrant" type="button" class="undo" :disabled="saving" @click="undo">
        <i class="fas fa-rotate-left" aria-hidden="true"></i>撤销
      </button>
      <button type="button" class="btn btn--primary btn--sm" :disabled="saving" @click="emit('save-permissions')">
        <i class="fas" :class="saving ? 'fa-circle-notch fa-spin' : 'fa-cloud-arrow-up'" aria-hidden="true"></i>
        {{ saving ? '保存中…' : '保存授权' }}
      </button>
    </footer>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useAdminStore } from '@/stores/adminStore'
import { useArticleStore } from '@/stores/blogStore'
import { useAuthStore } from '@/stores/authStore'
import { useCoursewareStore } from '@/stores/coursewareStore'
import { claimState } from '@/utils/adminStudents'
import { buildSubjectScope } from '@/utils/adminSubjects'
import { buildArticlePicker } from '@/utils/coursewareTree'
import EmptyState from '@/components/ui/EmptyState.vue'
import PermissionTreeNode from './PermissionTreeNode.vue'

const props = defineProps({
  selectedStudentId: [String, Number],
  blogData: { type: Array, required: true },
  allSubjects: { type: Array, required: true },
  dirty: Boolean,
  saving: Boolean
})
const emit = defineEmits(['permission-change', 'save-permissions', 'subjects'])
const adminStore = useAdminStore()
const articleStore = useArticleStore()
const authStore = useAuthStore()
const courseware = useCoursewareStore()
const student = computed(() => adminStore.currentStudent)
const locked = computed(() => claimState(student.value, authStore.currentUser?.accountId) === 'other')
const granted = computed(() => new Set(adminStore.currentPermissions.map(Number)))
const colors = ['var(--butter)', 'var(--pink)', 'var(--sky)', 'var(--coral)']
const subject = ref('')
const filterId = ref('all')
const keyword = ref('')
const search = ref(null)
const collapsed = ref(new Set())
const query = computed(() => keyword.value.trim().toLowerCase())
const narrowing = computed(() => Boolean(query.value) || filterId.value !== 'all')

watch(() => [props.blogData, articleStore.loaded, articleStore.isLoading], ([articles, loaded, loading]) => {
  if (loaded && !loading) courseware.ensureWorkspace(articles).catch(() => {})
}, { immediate: true })

const visible = computed(() => props.blogData.filter(item => courseware.visibleArticleIds.has(Number(item.id))))
const status = computed(() => {
  if (articleStore.isLoading) return 'loading'
  if (courseware.error || articleStore.error === '加载失败') return 'error'
  if (!courseware.loaded) return 'loading'
  return visible.value.length ? 'ready' : 'empty'
})
const subjects = computed(() => buildSubjectScope({
  subjects: props.allSubjects,
  enrolledSubjects: student.value?.subjects,
  articles: visible.value,
  permissions: adminStore.currentPermissions
}).filter(item => item.enrolled && item.total))
const active = computed(() => subjects.value.find(item => item.subject === subject.value) || subjects.value[0])

// 筛选数量以当前关键词的结果为基数，单篇、目录和批量授权使用同一份列表。
const found = computed(() => visible.value.filter(item => item.series === active.value?.subject &&
  (!query.value || [item.title, item.path].some(value => String(value || '').toLowerCase().includes(query.value)))))
const filters = computed(() => {
  const total = found.value.length
  const count = found.value.filter(item => granted.value.has(Number(item.id))).length
  return [
    { id: 'all', label: '全部', count: total },
    { id: 'unauthorized', label: '未授权', count: total - count },
    { id: 'authorized', label: '已授权', count }
  ]
})
const matched = computed(() => found.value.filter(item =>
  filterId.value === 'all' || granted.value.has(Number(item.id)) === (filterId.value === 'authorized')))
const checked = computed(() => matched.value.filter(item => granted.value.has(Number(item.id))).length)
const tree = computed(() => buildArticlePicker(active.value?.subject, matched.value))
const duplicates = computed(() => {
  const seen = new Set()
  const repeated = new Set()
  for (const item of found.value) {
    if (seen.has(item.title)) repeated.add(item.title)
    seen.add(item.title)
  }
  return repeated
})
const folders = computed(() => {
  const paths = []
  function walk(node) {
    if (node.isFile) return
    paths.push(node.path)
    node.children.forEach(walk)
  }
  tree.value.forEach(walk)
  return paths
})
const allOpen = computed(() => folders.value.every(path => !collapsed.value.has(path)))

function toggle(path) {
  if (!collapsed.value.delete(path)) collapsed.value.add(path)
}
function toggleAll() {
  collapsed.value = new Set(allOpen.value ? folders.value : [])
}
function clearSearch() {
  keyword.value = ''
  search.value?.focus()
}
function resetFilters() {
  filterId.value = 'all'
  keyword.value = ''
}
function selectSubject(value) {
  if (active.value?.subject === value) return
  subject.value = value
  resetFilters()
}

watch(() => props.selectedStudentId, () => {
  subject.value = ''
  resetFilters()
  collapsed.value.clear()
})
watch([query, filterId], () => collapsed.value.clear())

function apply(ids, checked) {
  if (locked.value || props.saving || !active.value) return
  adminStore.updateManyPermissions(ids, checked, active.value.subject)
  emit('permission-change')
}
function undo() {
  if (locked.value || props.saving) return
  const previous = adminStore.undoGrant()
  if (previous) selectSubject(previous)
  emit('permission-change')
}
</script>

<style scoped>
.perm-panel { min-width: 0; overflow-wrap: anywhere; }
.perm-skeleton { height: 16rem; }
.perm-layout {
  display: grid;
  grid-template-columns: clamp(248px, 24%, 305px) minmax(0, 1fr);
  align-items: start;
  gap: 20px;
}
.perm-subjects { position: sticky; top: 88px; display: grid; grid-template-columns: minmax(0, 1fr); gap: 5px; padding: 12px; }
.perm-subjects header, .perm-bulk, .perm-toolbar, .perm-footer,
.grants__header, .grants__progress, .perm-subject {
  display: flex;
  align-items: center;
  gap: 12px;
}
.perm-subjects header { margin: 0 9px 4px; justify-content: space-between; }
.perm-subjects h2 { font-size: 17px; font-weight: 850; }
.perm-subjects header button, .perm-bulk button, .perm-bulk label, .undo {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  min-height: 42px;
  font-size: 13px;
  font-weight: 700;
}
.perm-subjects header button { color: var(--text-2); }
.perm-subject {
  padding: 9px;
  border: 1.5px solid transparent;
  border-radius: 12px;
  font-size: 14px;
  font-weight: 800;
  text-align: left;
  transition: background .18s, box-shadow .18s;
}
.perm-subject i {
  display: grid;
  place-items: center;
  flex: 0 0 30px;
  height: 30px;
  border-radius: 8px;
  border: 1.5px solid;
}
.perm-subject small { margin-left: auto; font-size: 12px; white-space: nowrap; }
.perm-subject[aria-pressed=true] { background: var(--lime); border-color: var(--ink); box-shadow: 2px 2px var(--ink); }
.grants { min-width: 0; }
.grants__header {
  background: var(--sky);
  padding: 16px 22px;
  border-bottom: 1.5px solid;
  border-radius: var(--r-lg) var(--r-lg) 0 0;
}
.grants__header svg { width: 60px; flex: none; transition: transform .22s; }
.grants__title { flex: 1; min-width: 0; }
.grants__title h2 { font-size: 23px; line-height: 1.3; font-weight: 900; }
.grants__title select { display: none; }
.grants__progress { margin-top: 5px; font-weight: 700; font-size: 13px; }
.meter { display: flex; height: 10px; width: min(155px, 44%); border: 1.5px solid; background: var(--paper-1); border-radius: var(--r-full); overflow: hidden; }
.meter span { background: var(--lime); border-radius: inherit; transition: width .3s ease-out; }
.grants__sync { font-size: 13px; font-weight: 750; }
.grants__sync i { margin-right: 4px; }
.grants__notice { font-size: 14px; background: var(--butter); padding: 10px 18px; }
.perm-toolbar { padding: 15px 20px; flex-wrap: wrap; justify-content: space-between; }
.perm-search { flex: 1 1 220px; min-width: 0; max-width: 360px; }
.perm-search .input { height: 44px; padding-right: 38px; min-width: 0; }
.perm-search input::-webkit-search-cancel-button { display: none; }
.perm-search button { position: absolute; right: 2px; width: 40px; height: 40px; }
.perm-bulk { padding-inline: 22px; justify-content: space-between; border-block: 1px solid var(--line); }
.perm-bulk label { cursor: pointer; }
.perm-bulk button { flex: none; }
.perm-tree { padding-bottom: 10px; }
.perm-tree :deep(.perm-file:last-child) { border-bottom-color: var(--line); }
.perm-panel :deep(.perm-check) {
  appearance: none;
  flex: 0 0 22px;
  width: 22px;
  height: 22px;
  display: grid;
  place-content: center;
  border-radius: 7px;
  border: 1.5px solid var(--ink);
  background: var(--paper-1);
  cursor: pointer;
  transition: background .15s, box-shadow .15s;
}
.perm-panel :deep(.perm-check:checked), .perm-panel :deep(.perm-check:indeterminate) {
  background: var(--lime);
  box-shadow: 2px 2px var(--ink);
}
.perm-panel :deep(.perm-check:indeterminate) { background: var(--butter); }
.perm-panel :deep(.perm-check:checked::after) {
  content: '';
  width: 12px;
  height: 7px;
  border-left: 2.5px solid var(--ink);
  border-bottom: 2.5px solid var(--ink);
  transform: translateY(-1px) rotate(-45deg);
}
.perm-panel :deep(.perm-check:indeterminate::after) {
  content: '';
  width: 10px;
  height: 2px;
  background: var(--ink);
  border: 0;
  transform: none;
}
.perm-panel :deep(.perm-check:disabled) { cursor: wait; opacity: .65; }
.perm-footer {
  position: sticky;
  bottom: 16px;
  z-index: 3;
  margin: 15px 0 0 auto;
  width: min(100%, 540px);
  background: var(--paper-1);
  padding: 10px 14px;
  border-radius: 18px;
}
.perm-footer__info { flex: 1; min-width: 0; }
.perm-footer__info strong { display: block; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; font-size: 15px; }
.perm-footer__info small { font-size: 12px; color: var(--text-2); }
.undo { padding-inline: 7px; }
@media (hover: hover) {
  .perm-subject:not([aria-pressed=true]):hover { background: var(--paper-0); }
  .perm-subjects header button:hover, .perm-bulk button:hover, .undo:hover { color: var(--cobalt); }
}
@media (prefers-reduced-motion: no-preference) {
  .grants__header:hover svg { transform: rotate(6deg); }
  .perm-footer { animation: fade-up .2s ease-out; }
}
@media (max-width: 1100px) {
  .perm-search { max-width: none; }
  .perm-toolbar .seg__btn { padding-inline: 9px; }
}
@media (max-width: 900px) {
  .perm-layout { display: block; }
  .perm-subjects, .grants__title h2, .grants__sync { display: none; }
  .grants__title select { display: block; width: 100%; min-width: 0; font-weight: 750; font-size: 16px; height: 42px; padding: 0 10px; }
  .grants__header { padding: 12px 16px; }
  .grants__progress { font-size: 12px; }
  .meter { flex: 1; }
  .perm-footer { bottom: calc(var(--dock-h) + 16px + env(safe-area-inset-bottom)); }
}
@media (max-width: 660px) {
  .grants__header svg { width: 46px; }
  .grants__header { padding-inline: 12px; gap: 9px; }
  .perm-toolbar { gap: 9px; padding: 12px; }
  .perm-toolbar .seg { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); width: 100%; gap: 2px; }
  .perm-toolbar .seg__btn { padding-inline: 0; gap: 4px; justify-content: center; font-size: 12px; }
  .perm-toolbar .seg__count { margin: 0; padding-inline: 4px; min-width: 20px; font-size: 11px; }
  .perm-search { flex-basis: 100%; }
  .perm-search .input { font-size: 16px; height: 42px; }
  .perm-bulk { padding-inline: 13px; gap: 6px; }
  .perm-bulk label, .perm-bulk button { font-size: 12px; gap: 6px; }
  .perm-footer { padding: 8px 10px; gap: 8px; }
  .perm-footer__info small { font-size: 11px; }
  .perm-footer .btn { padding-inline: 12px; font-size: 13px; }
}
@media (max-width: 360px) {
  .grants__header svg { display: none; }
  .perm-toolbar .seg__btn { gap: 2px; font-size: 11px; }
  .perm-toolbar .seg__count { padding-inline: 3px; font-size: 10px; }
  .perm-footer .btn i { display: none; }
}
@media (max-height: 480px) {
  .perm-footer { padding-block: 4px; }
  .perm-footer__info small { display: none; }
  .perm-footer .btn { min-height: 38px; }
  .perm-subjects { position: static; }
}
</style>
