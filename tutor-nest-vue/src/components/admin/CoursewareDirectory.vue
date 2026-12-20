<template>
  <div class="library">
    <aside class="panel library__nav" aria-label="学科">
      <h2>我的学科 <small class="subjects-count">{{ subjects.length }}</small></h2>
      <button v-for="(item, index) in choices" :key="item.subject" type="button"
        :aria-pressed="scope === item.subject" @click="scope = item.subject">
        <i class="fas" :class="index ? 'fa-book' : 'fa-layer-group'" aria-hidden="true"
          :style="{ background: colors[index % colors.length] }"></i>
        <span>{{ item.subject || '全部课件' }}</span><small>{{ item.count }}</small>
      </button>
    </aside>

    <section class="panel library__files" aria-label="我的课件">
      <header class="library__heading">
        <svg viewBox="0 0 78 68" fill="none" stroke="currentColor" stroke-width="2.5"
          stroke-linejoin="round" stroke-linecap="round" aria-hidden="true">
          <path fill="currentColor" d="M8 18h22l6 7h34v36H8z" />
          <path fill="var(--butter)" d="M5 15h22l7 7h32v36H5z" />
          <path fill="var(--sky)" d="m14 13 35-9 10 43-34 8z" />
          <g transform="rotate(9 42 30)">
            <path fill="var(--paper-1)" d="M24 6h31l8 8v36H24z" />
            <path d="M55 6v9h8M32 17h14m-14 7h22" />
          </g>
          <path fill="var(--butter)" d="M5 58 11 30h62l-7 28z" />
          <path d="M17 38h15" />
          <path fill="var(--lime)" d="m55 32 4 9 10 2-8 7 1 10-9-5-10 4 2-10-7-8 11-1z" />
        </svg>
        <div class="library__title">
          <h2>{{ current?.subject || '全部课件' }}</h2>
          <p>{{ current ? current.count : total }} 篇课件 <span v-if="!current">· {{ subjects.length }} 个学科</span></p>
        </div>
        <button class="btn btn--primary" type="button" :disabled="loading || failed" @click="actions.open('file', defaultPath)">
          <i class="fas fa-plus" aria-hidden="true"></i>新建课件
        </button>
      </header>

      <div class="library__tools">
        <select v-model="scope" class="input library__select" aria-label="选择学科">
          <option v-for="item in choices" :key="item.subject" :value="item.subject">
            {{ item.subject || '全部课件' }}（{{ item.count }}）
          </option>
        </select>
        <div class="input-wrap library__search">
          <i class="fas fa-magnifying-glass" aria-hidden="true"></i>
          <input ref="search" v-model="keyword" class="input" type="search" aria-label="搜索课件标题或路径"
            placeholder="搜索课件标题或路径" @keydown.esc="clearSearch" />
          <button v-if="keyword" type="button" aria-label="清空搜索" @click="clearSearch">
            <i class="fas fa-circle-xmark" aria-hidden="true"></i>
          </button>
        </div>
        <button class="btn btn--soft btn--sm" type="button" :disabled="loading || failed" @click="actions.open('folder', defaultPath)">
          <i class="fas fa-folder-plus" aria-hidden="true"></i>新建目录
        </button>
      </div>

      <div v-if="loading" class="library__empty" role="status"><span class="spinner"></span>加载课件中…</div>
      <div v-else-if="failed" class="library__empty" role="alert">
        课件目录加载失败
        <button type="button" class="btn btn--soft btn--sm" @click="$emit('reload')">重试</button>
      </div>
      <template v-else>
        <div class="library__bar">
          <span v-if="query" role="status">找到 {{ rows.length }} 篇课件</span>
          <span v-else-if="current">{{ metadata(current) }}</span>
          <span v-else>名称</span>
          <button v-if="!query && folders.length" type="button" @click="toggleAll">
            <i class="fas" :class="allOpen ? 'fa-angles-up' : 'fa-angles-down'" aria-hidden="true"></i>
            {{ allOpen ? '全部收起' : '全部展开' }}
          </button>
        </div>
        <div v-if="!rows.length" class="library__empty">
          <i class="fas fa-folder-open" aria-hidden="true"></i>
          {{ query ? '没有找到匹配的课件' : '这里还没有课件' }}
          <button v-if="query" class="btn btn--soft btn--sm" type="button" @click="clearSearch">清空搜索条件</button>
        </div>
        <div v-for="{ node, depth, subject, count } in rows" :key="node.isFile ? 'file:' + node.blogId : 'directory:' + node.path"
          class="entry" :class="{ 'entry--folder': !node.isFile }" :style="{ '--depth': Math.min(depth, 4) }">
          <template v-if="node.isFile">
            <button type="button" class="entry__name" :title="'预览 ' + node.name" @click="preview(node, subject.subject)">
              <i class="fas fa-file-lines file-icon" aria-hidden="true"></i>
              <span>{{ node.name }}<small v-if="query || depth > 4">{{ node.path }}</small>
                <small v-if="node.tone !== 'live'" class="warning">{{ node.meta }}</small>
              </span>
            </button>
            <button type="button" class="entry__edit" title="编辑课件" :aria-label="'编辑 ' + node.name"
              @click="router.push({ path: '/admin/editor', query: { articleId: node.blogId } })">
              <i class="fas fa-pen" aria-hidden="true"></i><span>编辑</span>
            </button>
            <button type="button" class="entry__icon" :aria-label="'更多操作 ' + node.name" title="更多操作"
              @click="actions.open('more', subject.subject, node)">
              <i class="fas fa-ellipsis" aria-hidden="true"></i>
            </button>
          </template>
          <template v-else>
            <button type="button" class="entry__name" :aria-expanded="expanded.has(node.path)" @click="toggle(node.path)">
              <i class="fas fa-chevron-right" aria-hidden="true"></i>
              <i class="fas folder-icon" :class="expanded.has(node.path) ? 'fa-folder-open' : 'fa-folder'" aria-hidden="true"></i>
              <span>{{ node.name }} <b>{{ count }} 篇</b>
                <small v-if="!depth && !current">{{ metadata(subject) }}</small>
                <small v-else-if="depth > 4">{{ node.path }}</small>
              </span>
            </button>
            <button type="button" class="entry__icon" :aria-label="'在 ' + node.path + ' 新建课件'" title="新建课件"
              @click="actions.open('file', node.path)"><i class="fas fa-plus" aria-hidden="true"></i></button>
            <button type="button" class="entry__icon" :aria-label="'在 ' + node.path + ' 新建目录'" title="新建子目录"
              @click="actions.open('folder', node.path)"><i class="fas fa-folder-plus" aria-hidden="true"></i></button>
          </template>
        </div>
      </template>
    </section>

    <aside class="panel library__info">
      <div class="copies">
        <button type="button" @click="$emit('sharing', 'copies')">
          <i class="fas fa-cloud-arrow-down" aria-hidden="true"></i>
          我的获取 · {{ acquired }}
          <i class="fas fa-chevron-right" aria-hidden="true"></i>
        </button>
        <button v-if="updates" type="button" class="updates" @click="$emit('sharing', 'updates')">
          {{ updates }} 篇有更新
        </button>
      </div>
      <slot />
    </aside>
    <CoursewareActions ref="actions" :paths="paths" :files="files" @changed="reveal" />
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import CoursewareActions from './CoursewareActions.vue'

const props = defineProps({
  subjects: { type: Array, required: true },
  loading: Boolean,
  failed: Boolean,
  acquired: Number,
  updates: Number
})
const emit = defineEmits(['sharing', 'reload'])
const router = useRouter()
const actions = ref(null)
const search = ref(null)
const keyword = ref('')
const query = computed(() => keyword.value.trim().toLowerCase())
const scope = ref('')
const expanded = ref(new Set())
const colors = ['var(--butter)', 'var(--sky)', 'var(--pink)', 'var(--lime)', 'var(--coral)']
const total = computed(() => props.subjects.reduce((sum, item) => sum + item.count, 0))
const choices = computed(() => [{ subject: '', count: total.value }, ...props.subjects])
const current = computed(() => props.subjects.find(item => item.subject === scope.value))
const defaultPath = computed(() => scope.value || props.subjects[0]?.subject || '')

let initialized = false
watch(() => props.loading, loading => {
  if (loading) return
  if (!current.value) scope.value = ''
  if (!initialized && props.subjects.length) {
    expanded.value.add(props.subjects[0].subject)
    initialized = true
  }
}, { immediate: true })

// 一次遍历建立路径和篇数索引。查找时只筛选文件，不改动用户的折叠状态。
const index = computed(() => {
  const entries = []
  function visit(node, subject, depth) {
    const entry = { node, subject, depth, count: 0 }
    entries.push(entry)
    if (node.isFile) return 1
    for (const child of node.children) entry.count += visit(child, subject, depth + 1)
    return entry.count
  }
  for (const subject of props.subjects) visit(subject.tree, subject, 0)
  return entries
})
const paths = computed(() => index.value.filter(item => !item.node.isFile).map(item => item.node.path))
const files = computed(() => index.value.filter(item => item.node.isFile).map(item => item.node.path))
const scoped = computed(() => current.value
  ? index.value.filter(item => item.subject === current.value && item.depth > 0)
  : index.value)
const folders = computed(() => scoped.value.filter(item => !item.node.isFile && item.node.children.length))
const allOpen = computed(() => folders.value.every(item => expanded.value.has(item.node.path)))
const rows = computed(() => {
  if (query.value) return scoped.value.filter(({ node }) => node.isFile &&
    [node.name, node.path].some(text => text.toLowerCase().includes(query.value)))
    .map(item => ({ ...item, depth: 0 }))

  const visible = []
  let hiddenBelow = Infinity
  for (const entry of scoped.value) {
    if (entry.depth > hiddenBelow) continue
    visible.push({ ...entry, depth: entry.depth - (current.value ? 1 : 0) })
    hiddenBelow = !entry.node.isFile && !expanded.value.has(entry.node.path) ? entry.depth : Infinity
  }
  return visible
})

function toggle(path) {
  if (!expanded.value.delete(path)) expanded.value.add(path)
}

function toggleAll() {
  const collapse = allOpen.value
  for (const { node } of folders.value) {
    if (collapse) expanded.value.delete(node.path)
    else expanded.value.add(node.path)
  }
}

function clearSearch() {
  keyword.value = ''
  search.value.focus()
}

function metadata(item) {
  const version = item.version ? 'v' + item.version : '未发布'
  const date = item.publishedAt ? ' · ' + String(item.publishedAt).slice(0, 10) : ''
  return version + ' · 被获取 ' + item.copiedCount + ' · 分享 ' + item.shareCount + date
}

function preview(node, subject) {
  router.push({ name: 'CoursewarePreview', params: { id: node.blogId },
    query: { mode: 'preview', subject, title: node.name, path: node.path } })
}

function reveal(path) {
  if (path) {
    keyword.value = ''
    const parts = path.split('/')
    if (scope.value) scope.value = parts[0]
    for (let i = 1; i <= parts.length; i++) expanded.value.add(parts.slice(0, i).join('/'))
  }
  emit('reload')
}
</script>

<style scoped>
.library {
  display: grid;
  grid-template-columns: clamp(244px, 23%, 296px) minmax(0, 1fr);
  grid-template-areas: 'nav files' 'info files' '. files';
  grid-template-rows: auto auto 1fr;
  gap: 18px 22px;
  align-items: start;
  overflow-wrap: anywhere;
}
.library > *, .library__title { min-width: 0; }
.library__nav { grid-area: nav; display: grid; gap: 4px; padding: 12px; }
.library__nav h2 { margin: 5px 9px 10px; font-size: 17px; }
.subjects-count { margin-left: 6px; }
.library__nav small { font-size: 12px; color: var(--text-2); }
.library__nav button, .copies button, .entry button, .library__bar button {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 42px;
  font-weight: 750;
  text-align: left;
  font-size: 14px;
  border-radius: 12px;
  transition: background-color .16s, transform .16s;
}
.library__nav button {
  width: 100%;
  min-width: 0;
  border: 1.5px solid transparent;
  padding: 8px 10px;
}
.library__nav button[aria-pressed=true] { background: var(--lime); border-color: var(--ink); box-shadow: 2px 2px var(--ink); }
.library__nav button i {
  display: grid;
  place-items: center;
  flex: 0 0 28px;
  height: 28px;
  border: 1.5px solid;
  border-radius: 8px;
  font-size: 13px;
}
.library__nav button small { margin-left: auto; }
.library__files { grid-area: files; padding-bottom: 10px; }
.library__heading, .library__tools, .library__bar, .entry {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-inline: 22px;
}
.library__heading { padding-block: 18px; background: var(--sky); border-radius: inherit; border-bottom: 1.5px solid; border-bottom-left-radius: 0; border-bottom-right-radius: 0; }
.library__heading svg { width: 64px; flex: none; transform: rotate(-6deg); transition: transform .25s; }
.library__title { flex: 1; }
.library__title h2 { font-size: clamp(20px, 2vw, 25px); line-height: 1.3; font-weight: 900; }
.library__title p { font-size: 13px; font-weight: 650; margin-top: 3px; }
.library__heading .btn { flex: none; }
.library__tools { padding-block: 16px; }
.library__select { display: none; }
.library__search { flex: 1; min-width: 0; }
.library__search .input { min-width: 0; height: 42px; padding-right: 38px; }
.library__search input::-webkit-search-cancel-button { display: none; }
.library__search button { position: absolute; right: 2px; width: 40px; height: 40px; }
.library__bar {
  justify-content: space-between;
  background: var(--paper-0);
  border-block: 1px solid var(--line);
  color: var(--text-2);
  font-size: 12px;
  min-height: 40px;
  font-weight: 650;
}
.library__bar button { flex: none; gap: 6px; font-size: 13px; min-height: 40px; }
.library__empty { padding: 44px 12px; display: grid; justify-items: center; gap: 14px; font-weight: 700; }
.library__empty i { font-size: 34px; color: var(--text-3); }
.entry {
  gap: 5px;
  min-height: 58px;
  padding: 6px 14px 6px calc(22px + var(--depth) * 22px);
  border-bottom: 1px dashed var(--line);
  animation: reveal-entry .18s ease-out;
}
.entry:last-child { border: none; }
.entry--folder { background: rgba(235,225,205,.24); }
.entry .entry__name { min-width: 0; flex: 1; line-height: 1.5; }
.entry--folder .entry__name { font-weight: 850; font-size: 15px; }
.entry__name small { display: block; font-size: 12px; font-weight: 550; color: var(--text-2); margin-top: 3px; }
.entry__name .warning { color: #a83720; }
.entry__name b { display: inline-block; font-size: 11px; padding: 1px 6px; background: var(--paper-2); border-radius: 6px; white-space: nowrap; }
.entry__name .fa-chevron-right { font-size: 11px; transition: transform .18s; }
.entry__name[aria-expanded=true] .fa-chevron-right { transform: rotate(90deg); }
.folder-icon, .file-icon { flex: none; width: 22px; font-size: 19px; color: var(--butter); -webkit-text-stroke: 1.1px var(--ink); }
.file-icon { margin-left: 14px; color: var(--cobalt); -webkit-text-stroke: 0; }
.entry .entry__icon { justify-content: center; flex: 0 0 42px; }
.entry .entry__edit { font-size: 13px; gap: 6px; padding: 0 10px; }
.library__info { grid-area: info; }
.copies { display: flex; align-items: center; flex-wrap: wrap; padding: 6px 14px; gap: 5px; }
.copies button { gap: 6px; }
.copies i:last-child { font-size: 10px; }
.copies .updates { margin-left: auto; font-size: 12px; color: #a83720; }
@media (hover: hover) {
  .copies button:hover { text-decoration: underline; }
}
@keyframes reveal-entry {
  from { opacity: 0; transform: translateY(-4px); }
}
@media (hover: hover) {
  .library__nav button:hover, .entry:hover { background: var(--paper-0); }
  .entry .entry__icon:hover, .entry .entry__edit:hover { background: var(--lime); }
  .entry__name:hover, .library__bar button:hover { color: var(--cobalt); }
  .library__heading:hover svg { transform: rotate(2deg) translateY(-2px); }
}
@media (max-width: 900px) {
  .library { grid-template-columns: minmax(0, 1fr); grid-template-areas: 'files' 'info'; grid-template-rows: auto auto; gap: 14px; }
  .library__nav { display: none; }
  .library__select { display: block; width: 36%; min-width: 0; height: 42px; text-overflow: ellipsis; }
}
@media (max-width: 660px) {
  .library__heading, .library__tools, .library__bar { padding-inline: 13px; gap: 8px; }
  .library__heading { padding-block: 13px; }
  .library__heading svg { width: 43px; }
  .library__heading .btn, .library__tools .btn { padding: 8px 12px; min-height: 42px; font-size: 13px; }
  .library__title h2 { font-size: 18px; }
  .library__title p { font-size: 11px; }
  .library__tools { display: grid; grid-template-columns: minmax(0, 1fr) auto; padding-block: 12px; }
  .library__select { width: 100%; padding-inline: 10px; }
  .library__search { grid-column: 1/-1; grid-row: 2; }
  .library__search .input, .library__select { font-size: 16px; }
  .entry { padding-inline: calc(12px + var(--depth) * 8px) 5px; gap: 0; }
  .entry .entry__name { font-size: 14px; gap: 6px; }
  .entry__name small, .library__bar { font-size: 11px; }
  .entry .entry__edit { justify-content: center; min-width: 42px; padding-inline: 4px; }
  .file-icon { margin-left: 6px; }
}
@media (max-width: 420px) {
  .entry__edit span { display: none; }
}
@media (max-width: 360px) {
  .library__heading svg { display: none; }
}
@media (prefers-reduced-motion: reduce) {
  .entry { animation: none; }
  .library__heading:hover svg { transform: rotate(-6deg); }
}
</style>
