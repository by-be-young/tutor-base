<template>
  <label v-if="node.isFile" class="perm-file" :class="{ 'is-granted': selected }" :style="indent">
    <input class="perm-check" type="checkbox" :checked="selected" :disabled="disabled"
      :aria-label="'授权 ' + node.name + (duplicate ? ' #' + node.blogId : '')"
      @change="emit('change', [node.blogId], $event.target.checked)" />
    <span class="perm-file__name">
      {{ node.name }}
      <small v-if="duplicate || narrowing || depth > 4">{{ node.path }} <b v-if="duplicate">#{{ node.blogId }}</b></small>
      <small v-else-if="node.date">{{ node.date }}</small>
    </span>
    <span class="perm-file__state">{{ selected ? '已授权' : '未授权' }}</span>
  </label>

  <div v-else class="perm-folder">
    <div class="perm-folder__head" :style="indent">
      <button type="button" class="perm-folder__toggle" :aria-expanded="expanded" @click="emit('fold', node.path)">
        <i class="fas fa-chevron-right" aria-hidden="true"></i>
        <i class="fas folder" :class="expanded ? 'fa-folder-open' : 'fa-folder'" aria-hidden="true"></i>
        <span>{{ node.name }}</span>
        <small>{{ count }}/{{ ids.length }}</small>
      </button>
      <label class="perm-all">
        <input class="perm-check" type="checkbox" :checked="count === ids.length" :disabled="disabled"
          :indeterminate="count > 0 && count < ids.length" :aria-label="'全选 ' + node.path + (narrowing ? ' 中匹配的课件' : '')"
          @change="emit('change', ids, $event.target.checked)" />
        <span>{{ count === ids.length ? '取消全选' : '全选' }}{{ narrowing ? '匹配项' : '' }}</span>
      </label>
    </div>
    <template v-if="expanded">
      <PermissionTreeNode v-for="child in node.children" :key="child.isFile ? 'file:' + child.blogId : child.path"
        :node="child" :granted="granted" :collapsed="collapsed" :depth="depth + 1" :disabled="disabled"
        :duplicates="duplicates" :narrowing="narrowing" @fold="emit('fold', $event)"
        @change="(items, checked) => emit('change', items, checked)" />
    </template>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { flattenTree } from '@/utils/coursewareTree'

const props = defineProps({
  node: { type: Object, required: true },
  granted: { type: Set, required: true },
  collapsed: { type: Set, required: true },
  duplicates: { type: Set, required: true },
  disabled: Boolean,
  narrowing: Boolean,
  depth: { type: Number, default: 0 }
})
const emit = defineEmits(['change', 'fold'])
const expanded = computed(() => !props.collapsed.has(props.node.path))
const duplicate = computed(() => props.duplicates.has(props.node.name))
const indent = computed(() => ({ '--depth': Math.min(4, props.depth) }))
const ids = computed(() => flattenTree(props.node).map(file => Number(file.blogId)))
const selected = computed(() => props.granted.has(Number(props.node.blogId)))
const count = computed(() => ids.value.filter(id => props.granted.has(id)).length)
</script>

<style scoped>
.perm-file, .perm-folder__head {
  display: flex;
  gap: 12px;
  align-items: center;
  min-height: 57px;
  padding: 7px 22px 7px calc(22px + var(--depth) * 24px);
  border-bottom: 1px dashed var(--line-strong);
}
.perm-folder__head { background: var(--paper-0); padding-block: 3px; }
.perm-folder__toggle {
  display: flex;
  align-items: center;
  gap: 10px;
  text-align: left;
  min-width: 0;
  flex: 1;
  min-height: 46px;
  font-size: 15px;
  font-weight: 850;
}
.fa-chevron-right { font-size: 11px; transition: transform .18s; }
[aria-expanded=true] .fa-chevron-right { transform: rotate(90deg); }
.folder { width: 22px; flex: none; font-size: 19px; color: var(--butter); -webkit-text-stroke: 1px var(--ink); }
.perm-folder__toggle small {
  background: var(--paper-1);
  border: 1px solid var(--line-strong);
  padding: 1px 7px;
  border-radius: 7px;
  font-size: 12px;
  white-space: nowrap;
}
.perm-all { cursor: pointer; display: flex; gap: 7px; align-items: center; min-height: 44px; font-size: 13px; font-weight: 700; }
.perm-file { cursor: pointer; transition: background .16s; scroll-margin: 98px 0 174px; }
.perm-file__name { flex: 1; min-width: 0; font-weight: 700; font-size: 14px; line-height: 1.55; }
.perm-file__name small { display: block; color: var(--text-2); font-size: 12px; font-weight: 500; }
.perm-file__state {
  color: var(--text-2);
  font-size: 12px;
  font-weight: 700;
  padding: 3px 10px;
  border: 1px solid var(--line-strong);
  border-radius: var(--r-full);
}
.is-granted .perm-file__state { color: var(--ink); background: var(--lime); border-color: var(--ink); }
@media (hover: hover) {
  .perm-folder__toggle:hover, .perm-all:hover { color: var(--cobalt); }
  .perm-file:hover { background: var(--paper-0); }
}
@media (max-width: 600px) {
  .perm-file, .perm-folder__head {
    padding-inline: calc(13px + var(--depth) * 8px) 13px;
    min-height: 52px;
    gap: 8px;
  }
  .perm-folder__toggle { gap: 6px; font-size: 14px; }
  .perm-folder__toggle small { padding-inline: 5px; font-size: 11px; }
  .perm-all { min-width: 44px; justify-content: flex-end; }
  .perm-all span { display: none; }
  .perm-file__state { font-size: 11px; padding: 2px 7px; }
}
</style>
