<template>
  <div class="gmd gm-root">
    <div class="gmd__tabs">
      <span class="gmd__tab is-active"><i class="fas fa-folder-tree" aria-hidden="true"></i>课件目录</span>
      <span class="gmd__tab"><i class="fas fa-key" aria-hidden="true"></i>设置答案</span>
      <span class="gmd__tab"><i class="fas fa-share-nodes" aria-hidden="true"></i>共享</span>
      <span class="gmd__guide"><i class="fas fa-graduation-cap" aria-hidden="true"></i>上传指南</span>
    </div>

    <div class="gmd__grid">
      <aside class="gmd__subjects gm-panel">
        <h4>我的学科 <small>2</small></h4>
        <span class="gmd__subject is-active">
          <i class="fas fa-layer-group" aria-hidden="true"></i>
          <span>全部课件</span><small>5</small>
          <slot name="pin-subject" />
        </span>
        <span class="gmd__subject">
          <i class="fas fa-book" style="background: var(--butter)" aria-hidden="true"></i>
          <span>{{ mode === 'published' ? '高中化学' : '高中化学' }}</span><small>3</small>
        </span>
        <span class="gmd__subject">
          <i class="fas fa-book" style="background: var(--sky)" aria-hidden="true"></i>
          <span>高中英语</span><small>2</small>
        </span>
      </aside>

      <section class="gmd__main gm-panel">
        <header class="gmd__head">
          <div class="gmd__title">
            <h3>{{ mode === 'published' ? '高中化学' : '全部课件' }}</h3>
            <p v-if="mode === 'published'" class="gmd__ver">
              <span class="gm-chip gm-chip--lime"><i class="fas fa-code-branch" aria-hidden="true"></i>v7</span>
              最新发布 2026-12-21 10:24
              <slot name="pin-version" />
            </p>
            <p v-else>5 篇课件 · 2 个学科 · 自动按目录排列</p>
          </div>
          <span class="gmd__new gm-btn gm-btn--primary gm-hot">
            <i class="fas fa-plus" aria-hidden="true"></i>新建课件
            <slot name="pin-new" />
          </span>
        </header>

        <div class="gmd__tools">
          <span class="gmd__search"><i class="fas fa-magnifying-glass" aria-hidden="true"></i>搜索课件标题或路径</span>
          <span class="gmd__folder"><i class="fas fa-folder-plus" aria-hidden="true"></i>新建目录</span>
        </div>

        <div class="gmd__tree">
          <div class="gmd__row gmd__row--folder">
            <i class="fas fa-chevron-down" aria-hidden="true"></i>
            <i class="fas fa-folder-open" aria-hidden="true"></i>
            <b>第一轮复习</b>
            <small>2 篇</small>
          </div>

          <div class="gmd__row gmd__row--file" :class="{ 'is-new': mode === 'published' }">
            <i class="fas fa-file-lines" aria-hidden="true"></i>
            <span class="gmd__name">
              <b>化学平衡的判断</b>
              <small>高中化学 / 第一轮复习</small>
            </span>
            <span v-if="mode === 'published'" class="gm-chip gm-chip--lime gmd__fresh">新</span>
            <span class="gmd__edit gm-btn gm-btn--soft gm-btn--sm">
              <i class="fas fa-pen" aria-hidden="true"></i>编辑
              <slot name="pin-edit" />
            </span>
            <i class="fas fa-ellipsis gmd__more" aria-hidden="true"></i>
            <slot name="pin-file" />
          </div>

          <div class="gmd__row gmd__row--file">
            <i class="fas fa-file-lines" aria-hidden="true"></i>
            <span class="gmd__name">
              <b>离子反应与离子方程式</b>
              <small>高中化学 / 第一轮复习</small>
            </span>
            <span class="gmd__edit gm-btn gm-btn--soft gm-btn--sm"><i class="fas fa-pen" aria-hidden="true"></i>编辑</span>
            <i class="fas fa-ellipsis gmd__more" aria-hidden="true"></i>
          </div>

          <div class="gmd__row gmd__row--file">
            <i class="fas fa-file-lines" aria-hidden="true"></i>
            <span class="gmd__name">
              <b>氧化还原反应</b>
              <small>高中化学 / 第一轮复习</small>
            </span>
            <span class="gmd__edit gm-btn gm-btn--soft gm-btn--sm"><i class="fas fa-pen" aria-hidden="true"></i>编辑</span>
            <i class="fas fa-ellipsis gmd__more" aria-hidden="true"></i>
          </div>
        </div>
      </section>

      <aside class="gmd__side">
        <div class="gmd__side-card gm-panel">
          <i class="fas fa-cloud-arrow-down" aria-hidden="true"></i>
          <div><small>我的获取</small><b>0 篇</b></div>
        </div>
        <div class="gmd__side-card gm-panel">
          <i class="fas fa-share-nodes" aria-hidden="true"></i>
          <div><small>我的分享</small><b>0 个</b></div>
        </div>
        <div class="gmd__storage gm-panel">
          <header><b>存储空间</b><span class="gm-chip gm-chip--lime">余量充足</span></header>
          <div class="gmd__bar"><span></span></div>
          <small>2.4 MB / 1.0 GB</small>
        </div>
      </aside>
    </div>
  </div>
</template>

<script setup>
defineProps({
  mode: { type: String, default: 'fresh' }
})
</script>

<style scoped>
.gmd {
  padding: 12px 14px 14px;
  background: var(--paper-0);
}

.gmd__tabs {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-bottom: 10px;
}

.gmd__tab {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 28px;
  padding: 0 11px;
  border: 1.5px solid transparent;
  border-radius: 999px;
  color: var(--text-2);
  font-size: 11px;
  font-weight: 700;
}

.gmd__tab.is-active {
  border-color: var(--ink);
  background: var(--lime);
  color: var(--ink);
  box-shadow: 2px 2px 0 var(--ink);
}

.gmd__guide {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-left: auto;
  height: 26px;
  padding: 0 10px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--butter);
  font-size: 10px;
  font-weight: 800;
  box-shadow: 2px 2px 0 var(--ink);
}

.gmd__grid {
  display: grid;
  grid-template-columns: 122px minmax(0, 1fr) 132px;
  gap: 10px;
  align-items: start;
}

.gmd__subjects {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 8px;
}

.gmd__subjects h4 {
  display: flex;
  justify-content: space-between;
  margin: 0 2px 2px;
  font-size: 11px;
  font-weight: 800;
}

.gmd__subjects h4 small { color: var(--text-3); font-family: var(--font-mono); font-size: 9px; }

.gmd__subject {
  position: relative;
  display: flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  padding: 0 6px;
  border: 1.5px solid transparent;
  border-radius: 9px;
  font-size: 10px;
  font-weight: 700;
  color: var(--text-2);
}

.gmd__subject i {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  border: 1px solid var(--ink);
  border-radius: 6px;
  background: var(--paper-2);
  color: var(--ink);
  font-size: 9px;
}

.gmd__subject span { flex: 1; white-space: nowrap; }
.gmd__subject small { font-family: var(--font-mono); font-size: 9px; color: var(--text-3); }

.gmd__subject.is-active {
  border-color: var(--ink);
  background: var(--paper-2);
  color: var(--ink);
}

.gmd__main { padding: 12px; }

.gmd__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.gmd__title h3 {
  margin: 0;
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 800;
  line-height: 1.1;
}

.gmd__title p {
  margin: 4px 0 0;
  color: var(--text-3);
  font-size: 10px;
}

.gmd__ver {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--text-2) !important;
  font-weight: 700;
}

.gmd__new { position: relative; height: 30px; padding: 0 12px; font-size: 11px; flex: none; }

.gmd__tools {
  display: flex;
  gap: 8px;
  margin-top: 10px;
}

.gmd__search {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  padding: 0 10px;
  border: 1.5px solid var(--ink);
  border-radius: 10px;
  background: var(--paper-0);
  color: var(--text-3);
  font-size: 10px;
}

.gmd__folder {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 28px;
  padding: 0 9px;
  border: 1.5px dashed var(--ink);
  border-radius: 10px;
  font-size: 10px;
  font-weight: 800;
  white-space: nowrap;
}

.gmd__tree {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-top: 10px;
}

.gmd__row {
  position: relative;
  display: flex;
  align-items: center;
  gap: 7px;
  min-height: 34px;
  padding: 5px 8px;
  border: 1.5px solid var(--ink);
  border-radius: 10px;
  background: var(--paper-1);
  font-size: 11px;
}

.gmd__row--folder {
  min-height: 30px;
  border-style: dashed;
  background: var(--paper-2);
  font-size: 10px;
}

.gmd__row--folder b { font-weight: 800; }
.gmd__row--folder small { color: var(--text-3); font-size: 9px; }

.gmd__row--file > .fa-file-lines {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: 1px solid var(--ink);
  border-radius: 7px;
  background: var(--sky);
  font-size: 10px;
  flex: none;
}

.gmd__row.is-new {
  background: #fffbe9;
  box-shadow: 3px 3px 0 var(--ink);
}

.gmd__name {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}

.gmd__name b {
  font-size: 11px;
  font-weight: 800;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.gmd__name small {
  font-size: 9px;
  color: var(--text-3);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.gmd__fresh { height: 18px; font-size: 9px; }

.gmd__edit {
  position: relative;
  height: 24px;
  font-size: 10px;
  flex: none;
}

.gmd__more { color: var(--text-3); font-size: 11px; padding: 0 2px; }

.gmd__side {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.gmd__side-card {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 10px;
}

.gmd__side-card i {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: 1px solid var(--ink);
  border-radius: 8px;
  background: var(--butter);
  font-size: 10px;
  flex: none;
}

.gmd__side-card div { display: flex; flex-direction: column; line-height: 1.2; }
.gmd__side-card small { font-size: 9px; color: var(--text-3); }
.gmd__side-card b { font-size: 11px; font-weight: 800; }

.gmd__storage { padding: 9px 10px; }
.gmd__storage header { display: flex; align-items: center; justify-content: space-between; gap: 4px; margin-bottom: 7px; }
.gmd__storage b { font-size: 10px; }
.gmd__storage .gm-chip { height: 17px; padding: 0 5px; font-size: 8px; }

.gmd__bar {
  height: 8px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-0);
  overflow: hidden;
}

.gmd__bar span {
  display: block;
  width: 22%;
  height: 100%;
  background: var(--cobalt);
  border-right: 1.5px solid var(--ink);
}

.gmd__storage small { display: block; margin-top: 5px; font-size: 9px; color: var(--text-3); font-family: var(--font-mono); }

@container (max-width: 640px) {
  .gmd__grid { grid-template-columns: 104px minmax(0, 1fr); }
  .gmd__side { display: none; }
}

@container (max-width: 460px) {
  .gmd { padding: 10px; }
  .gmd__grid { grid-template-columns: minmax(0, 1fr); }
  .gmd__subjects { flex-direction: row; flex-wrap: wrap; padding: 8px; }
  .gmd__subjects h4 { width: 100%; }
  .gmd__tab:not(.is-active) { display: none; }
  .gmd__edit { display: none; }
}
</style>