<template>
  <div class="gme gm-root gm-dots-bg" :class="{ 'gme--saved': isSaved }">
    <!-- 顶栏：返回 / 面包屑 / 标题 / 状态 / 操作 -->
    <section class="gme__head gm-panel">
      <div class="gme__head-main">
        <span class="gme__back"><i class="fas fa-arrow-left" aria-hidden="true"></i></span>
        <div class="gme__id">
          <p class="gme__crumb">高中化学 / 第一轮复习 / 化学平衡的判断.md</p>
          <h3 class="gme__title">化学平衡的判断</h3>
          <div class="gme__chips">
            <span class="gm-chip">高中化学</span>
            <span class="gm-chip gm-code">#1024</span>
            <span v-if="isSaved" class="gm-chip gm-chip--lime"><i class="fas fa-check" aria-hidden="true"></i>已发布 v12</span>
            <span v-else class="gm-chip gm-chip--amber"><i class="fas fa-circle" style="font-size: 6px" aria-hidden="true"></i>有未保存改动</span>
          </div>
        </div>
      </div>
      <div class="gme__head-actions">
        <span class="gm-btn gm-btn--ghost"><i class="fas fa-book-open-reader" aria-hidden="true"></i>发布教程</span>
        <span class="gm-btn gm-btn--primary gme__save">
          保存并更新
          <slot name="pin-save" />
        </span>
      </div>
    </section>

    <!-- 工具栏 -->
    <section class="gme__bar gm-panel">
      <div class="gme__insert">
        <span class="gme__layout">
          <small>布局</small>
          <span class="gm-input gme__select">A · 双栏<i class="fas fa-caret-down" aria-hidden="true"></i></span>
        </span>
        <span class="gm-btn gm-btn--soft gm-btn--sm"><i class="fas fa-table-columns" aria-hidden="true"></i>插入布局</span>
        <span class="gm-btn gm-btn--soft gm-btn--sm"><i class="fas fa-question" aria-hidden="true"></i>插入题目</span>
        <span class="gm-btn gm-btn--soft gm-btn--sm gme__imgbtn">
          <i class="fas fa-image" aria-hidden="true"></i>插入图片
          <slot name="pin-image" />
        </span>
      </div>
      <div class="gme__view">
        <span class="gm-btn gm-btn--ghost gm-btn--sm"><i class="fas fa-eye" aria-hidden="true"></i>预览</span>
        <span class="gm-btn gm-btn--ghost gm-btn--sm"><i class="fas fa-file-pdf" aria-hidden="true"></i>PDF</span>
        <span class="gm-btn gm-btn--ghost gm-btn--sm gme__ansbtn">
          <i class="fas fa-key" aria-hidden="true"></i>设置答案
          <slot name="pin-answer" />
        </span>
      </div>
    </section>

    <!-- 大纲 + 编辑区 -->
    <div class="gme__work">
      <aside class="gme__outline gm-panel">
        <header>
          <b>大纲</b>
          <span class="gm-chip gm-chip--muted">3</span>
        </header>
        <ul>
          <li>
            <small>01</small>
            <div><b>化学平衡状态</b><em>布局 A</em></div>
          </li>
          <li class="is-active">
            <small>02</small>
            <div><b>平衡移动</b><em>布局 A</em></div>
          </li>
          <li>
            <small>03</small>
            <div><b>典型例题</b><em>布局 B</em></div>
          </li>
        </ul>
      </aside>

      <section class="gme__pane gm-panel">
        <header>
          <b><i class="fas fa-code" aria-hidden="true"></i> Markdown</b>
          <span class="gme__dirty" :class="{ 'is-saved': isSaved }">{{ isSaved ? '已保存' : '未保存' }}</span>
        </header>
        <pre class="gme__code"><span class="c">&lt;!-- @layout:A --&gt;</span>
<span class="h"># 平衡移动</span>

改变条件，平衡向减弱这种改变的方向移动。

<span class="q">【题干1】</span>增大压强，平衡如何移动？
<span class="a">【@1】</span>
<span class="cursor" aria-hidden="true"></span></pre>
        <slot name="pin-code" />
      </section>
    </div>

    <div v-if="isSaved" class="gme__toast">
      <i class="fas fa-circle-check" aria-hidden="true"></i>
      <span><b>已发布 v12</b> · 学员刷新页面即可看到</span>
      <slot name="pin-toast" />
    </div>
  </div>
</template>

<style scoped>
.gme {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 46px 14px 16px;
  background-color: var(--paper-0);
  background-image: radial-gradient(rgba(28, 26, 20, 0.1) 1px, transparent 1.3px);
  background-size: 16px 16px;
}

.gme--saved { padding-bottom: 58px; }

.gme__toast {
  position: absolute;
  left: 14px;
  right: 14px;
  bottom: 14px;
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 7px 11px;
  border: 1.5px solid var(--ink);
  border-radius: 12px;
  background: var(--lime);
  color: var(--ink);
  font-size: 10.5px;
  box-shadow: 3px 3px 0 var(--ink);
}

.gme__toast i { font-size: 12px; }
.gme__toast b { font-weight: 800; }

/* 顶栏 */
.gme__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px 14px;
  background: var(--paper-1);
}

.gme__head-main {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  min-width: 0;
}

.gme__back {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border: 1.5px solid var(--ink);
  border-radius: 50%;
  background: var(--paper-1);
  font-size: 10px;
  flex: none;
}

.gme__id { min-width: 0; }

.gme__crumb {
  margin: 0;
  color: var(--text-3);
  font-size: 9px;
  font-family: var(--font-mono);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.gme__title {
  margin: 2px 0 5px;
  font-family: var(--font-display);
  font-size: 19px;
  font-weight: 800;
  line-height: 1.1;
}

.gme__chips {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}

.gme__head-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: none;
}

.gme__save {
  position: relative;
  height: 30px;
  padding: 0 13px;
  font-size: 11px;
}

/* 工具栏 */
.gme__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 9px 12px;
  background: var(--paper-1);
}

.gme__insert,
.gme__view {
  display: flex;
  align-items: center;
  gap: 6px;
}

.gme__layout {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-right: 2px;
}

.gme__layout small {
  font-size: 9px;
  font-weight: 800;
  color: var(--text-3);
}

.gme__select {
  height: 26px;
  padding: 0 8px;
  font-size: 10px;
  border-radius: 999px;
}

.gme__imgbtn,
.gme__ansbtn { position: relative; }

/* 大纲 + 编辑区 */
.gme__work {
  display: grid;
  grid-template-columns: 152px minmax(0, 1fr);
  gap: 10px;
  align-items: stretch;
}

.gme__outline {
  padding: 10px 9px;
  background: var(--paper-1);
}

.gme__outline header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 2px 7px;
}

.gme__outline header b {
  font-family: var(--font-display);
  font-size: 13px;
  font-weight: 800;
}

.gme__outline header .gm-chip { height: 18px; padding: 0 6px; font-size: 9px; }

.gme__outline ul {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.gme__outline li {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  padding: 6px 6px;
  border: 1.5px solid transparent;
  border-radius: 9px;
}

.gme__outline li.is-active {
  border-color: var(--ink);
  background: var(--butter);
  box-shadow: 2px 2px 0 var(--ink);
}

.gme__outline li small {
  font-family: var(--font-mono);
  font-size: 9px;
  font-weight: 700;
  color: var(--text-2);
  padding-top: 1px;
}

.gme__outline li div { display: flex; flex-direction: column; line-height: 1.25; min-width: 0; }
.gme__outline li b { font-size: 10px; font-weight: 800; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.gme__outline li em { font-style: normal; font-size: 9px; color: var(--text-3); }

.gme__pane {
  position: relative;
  display: flex;
  flex-direction: column;
  min-height: 176px;
  background: #fffdf7;
  overflow: hidden;
}

.gme__pane > header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 30px;
  padding: 0 12px;
  border-bottom: 1.5px dashed rgba(28, 26, 20, 0.3);
  background: var(--paper-2);
}

.gme__pane > header b {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-family: var(--font-mono);
  font-size: 10px;
  font-weight: 700;
}

.gme__dirty {
  padding: 2px 7px;
  border: 1px solid var(--ink);
  border-radius: 999px;
  background: var(--butter);
  font-size: 9px;
  font-weight: 800;
}

.gme__dirty.is-saved { background: var(--lime); }

.gme__code {
  margin: 0;
  padding: 10px 12px 14px;
  font-family: var(--font-mono);
  font-size: 10.5px;
  line-height: 1.75;
  color: var(--text-1);
  white-space: pre-wrap;
  word-break: break-word;
}

.gme__code .c { color: var(--text-3); }
.gme__code .h { font-weight: 700; font-size: 12px; }
.gme__code .q {
  display: inline-block;
  padding: 0 4px;
  border-radius: 4px;
  background: var(--lime);
  font-weight: 700;
}
.gme__code .a {
  display: inline-block;
  padding: 0 4px;
  border-radius: 4px;
  background: var(--sky);
  font-weight: 700;
}

.gme__code .cursor {
  display: inline-block;
  width: 1.5px;
  height: 11px;
  background: var(--ink);
  vertical-align: -1px;
  animation: gme-blink 1.05s steps(1) infinite;
}

@keyframes gme-blink {
  50% { opacity: 0; }
}

@container (max-width: 560px) {
  .gme { padding: 44px 10px 12px; }
  .gme__bar { flex-wrap: wrap; }
  .gme__work { grid-template-columns: minmax(0, 1fr); }
  .gme__outline { display: none; }
  .gme__head-actions .gm-btn--ghost { display: none; }
}

@media (prefers-reduced-motion: reduce) {
  .gme__code .cursor { animation: none; }
}
</style>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  state: { type: String, default: 'dirty' }
})

const isSaved = computed(() => props.state === 'saved')
</script>