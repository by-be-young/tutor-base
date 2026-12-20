<template>
  <dialog ref="dialog" role="dialog" aria-labelledby="action-title" @cancel="cancel" @click.self="cancel">
    <form @submit.prevent="submit">
      <header>
        <h2 id="action-title">{{ titles[mode] }}</h2>
        <button class="close" type="button" :disabled="busy" aria-label="关闭" @click="cancel">
          <i class="fas fa-xmark" aria-hidden="true"></i>
        </button>
      </header>
      <div v-if="article" class="summary">
        <strong>{{ article.name }}</strong>
        <p>{{ article.path }}</p>
      </div>
      <template v-if="mode === 'more'">
        <button type="button" class="btn btn--soft" @click="changeMode('move')">
          <i class="fas fa-folder-open" aria-hidden="true"></i>移动或重命名
        </button>
        <button type="button" class="btn btn--ghost danger" @click="changeMode('delete')">
          <i class="fas fa-trash-can" aria-hidden="true"></i>删除课件
        </button>
      </template>
      <template v-else>
        <p v-if="mode === 'delete'" class="danger">
          删除后无法撤销。答案设置、单篇共享和学员授权将一并移除，其他老师获取的副本会失效。
        </p>
        <template v-else-if="mode === 'move'">
          <label>移动到
            <select class="input" :value="parent" @change="moveTo($event.target.value)">
              <option v-if="!destinations.includes(parent)" :value="parent">自定义路径</option>
              <option v-for="path in destinations" :key="path">{{ path }}</option>
            </select>
          </label>
          <label>新路径（含学科和文件名）
            <input ref="field" v-model="target" class="input" required />
          </label>
        </template>
        <template v-else>
          <label v-if="paths.length">所在目录
            <select v-model="directory" class="input">
              <option v-for="path in paths" :key="path">{{ path }}</option>
              <option value="">＋ 新学科</option>
            </select>
          </label>
          <label v-if="!directory">学科名称
            <input v-model="subject" class="input" placeholder="例如 高中英语" required />
          </label>
          <label>{{ mode === 'file' ? '课件名称' : '目录名称' }}
            <input ref="field" v-model="name" class="input" :placeholder="mode === 'file' ? '无需输入 .md 后缀' : '输入目录名称'" required />
          </label>
          <p v-if="mode === 'file'">创建后会立即发布，并打开编辑器。</p>
        </template>
        <p v-if="error" role="alert" class="danger">{{ error }}</p>
        <footer>
          <button ref="back" class="btn btn--ghost btn--sm" type="button" :disabled="busy" @click="cancel">取消</button>
          <button type="submit" class="btn btn--primary btn--sm" :disabled="busy">
            {{ busy ? '处理中…' : submitLabels[mode] }}
          </button>
        </footer>
      </template>
    </form>
  </dialog>
</template>

<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { coursewareGateway } from '@/gateways/coursewareGateway'
import { showToast } from '@/utils/toast'

const props = defineProps({ paths: Array, files: Array })
const emit = defineEmits(['changed'])
const router = useRouter()
const titles = { file: '新建课件', folder: '新建目录', more: '课件操作', delete: '删除课件', move: '移动或重命名' }
const submitLabels = { file: '创建并发布', folder: '创建目录', move: '确认移动', delete: '确认删除' }
const dialog = ref(null)
const field = ref(null)
const back = ref(null)
const mode = ref('more')
const directory = ref('')
const article = ref(null)
const target = ref('')
const name = ref('')
const subject = ref('')
const busy = ref(false)
const error = ref('')
const parent = computed(() => target.value.split('/').slice(0, -1).join('/'))
const destinations = computed(() => props.paths.filter(path => path.split('/')[0] === directory.value))

watch([name, subject, directory, target], () => { error.value = '' })

async function changeMode(action) {
  mode.value = action
  error.value = ''
  await nextTick()
  if (!dialog.value.open) dialog.value.showModal()
  if (action === 'delete') back.value.focus()
  else if (directory.value) field.value?.focus()
}

function open(action, path, node = null) {
  directory.value = path
  article.value = node
  target.value = node?.path || ''
  subject.value = ''
  name.value = ''
  changeMode(action)
}
defineExpose({ open })

function cancel(event) {
  event.preventDefault()
  if (!busy.value) dialog.value.close()
}

function moveTo(path) {
  target.value = path + '/' + target.value.split('/').pop()
}

function validateName(value) {
  return value && !/[\\/:*?"<>|]/.test(value) && !value.includes('..') && value !== '.'
}

async function submit() {
  if (busy.value || mode.value === 'more') return
  const folder = directory.value || subject.value.trim()
  const file = mode.value === 'file'
  const title = file ? name.value.trim().replace(/\.md$/i, '').trim() : name.value.trim()
  const path = mode.value === 'move' ? target.value.trim() : folder + '/' + title + (file ? '.md' : '')
  if (mode.value === 'move') {
    if (!path.startsWith(folder + '/') || !path.endsWith('.md') || path.endsWith('/.md') || !path.split('/').every(validateName)) {
      error.value = '请保留原学科，填写完整目录和 .md 文件名'
      return
    }
    if (path === article.value.path) {
      error.value = '请选择其他目录或修改文件名'
      return
    }
  } else if (mode.value !== 'delete') {
    if ((!directory.value && !validateName(folder)) || !validateName(title) || (!file && /\.md$/i.test(title))) {
      error.value = '请检查名称，不能留空、包含路径符号或用 .md 作为目录后缀'
      return
    }
  }
  if (mode.value !== 'delete' && (props.paths.includes(path) || props.files.includes(path))) {
    error.value = '该位置已有同名课件或目录'
    return
  }

  busy.value = true
  try {
    if (file) {
      const markdown = '---\ntitle: ' + title + '\ndefaultLayout: A\n---\n\n<!-- @layout:A -->\n# ' + title + '\n\n在这里写正文\n'
      const created = await coursewareGateway.createArticle({
        subject: folder.split('/')[0], title, logicalPath: path, markdown
      })
      dialog.value.close()
      showToast('课件已创建并发布', 'success')
      if (await router.push({ path: '/admin/editor', query: { articleId: created.articleId } })) emit('changed', folder)
      return
    }
    if (mode.value === 'delete') await coursewareGateway.deleteArticle(article.value.blogId)
    else if (mode.value === 'move') await coursewareGateway.moveArticle(article.value.blogId, path)
    else await coursewareGateway.createFolder(path)
    dialog.value.close()
    showToast({ delete: '已删除课件', move: '已更新课件路径', folder: '已新建目录' }[mode.value], 'success')
    emit('changed', mode.value === 'delete' ? '' : mode.value === 'move' ? parent.value : path)
  } catch (reason) {
    error.value = reason?.message || '操作失败，请重试'
  } finally {
    busy.value = false
  }
}
</script>

<style scoped>
dialog {
  position: fixed;
  margin: auto;
  width: min(440px, calc(100% - 32px));
  max-height: calc(100dvh - 36px);
  overflow: auto;
  overscroll-behavior: contain;
  background: var(--paper-1);
  color: var(--ink);
  border: 2px solid;
  box-shadow: var(--shadow-card);
  border-radius: 20px;
  padding: 0;
}
dialog::backdrop { background: rgba(28,26,20,.46); }
form { display: grid; grid-template-columns: minmax(0, 1fr); gap: 15px; padding: clamp(15px, 4vw, 24px); overflow-wrap: anywhere; }
header, footer { display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; }
h2 { font-size: 20px; }
.close { width: 38px; height: 38px; font-size: 20px; }
label { display: grid; grid-template-columns: minmax(0, 1fr); gap: 6px; font-weight: 750; }
.input { min-width: 0; font-size: 16px; }
.summary { padding: 12px; background: var(--paper-0); border-radius: 12px; }
p { font-size: 14px; color: var(--text-2); }
.danger { color: #aa321a; }
footer { justify-content: flex-end; }
@media (prefers-reduced-motion: no-preference) {
  dialog[open] { animation: arrive .18s ease-out; }
  @keyframes arrive { from { opacity: 0; transform: translateY(10px); } }
}
</style>
