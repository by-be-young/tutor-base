<template>
  <div class="gma gm-root">
    <div class="gma__tabs">
      <span class="gma__tab"><i class="fas fa-folder-tree" aria-hidden="true"></i>课件目录</span>
      <span class="gma__tab is-active"><i class="fas fa-key" aria-hidden="true"></i>设置答案</span>
      <span class="gma__tab"><i class="fas fa-share-nodes" aria-hidden="true"></i>共享</span>
    </div>

    <div class="gma__filters">
      <div class="gma__subjects">
        <span class="gma__subject">全部</span>
        <span class="gma__subject is-active">
          高中化学
          <slot name="pin-subject" />
        </span>
        <span class="gma__subject">高中英语</span>
      </div>
      <div class="gma__status">
        <span class="gma__seg">
          <em class="is-active">待设置</em>
          <em>已设置</em>
          <em>全部</em>
        </span>
        <span class="gma__search"><i class="fas fa-magnifying-glass" aria-hidden="true"></i>搜索文章标题</span>
      </div>
    </div>

    <div class="gma__body">
      <aside class="gma__tree gm-panel">
        <span class="gma__article is-active">
          <b>化学平衡的判断</b>
          <small><span class="gm-chip gm-chip--amber gma__mini">2 题</span>待设置 1</small>
        </span>
        <span class="gma__article">
          <b>离子反应</b>
          <small><span class="gm-chip gm-chip--muted gma__mini">1 题</span>已设置</small>
        </span>
      </aside>

      <section class="gma__editor gm-panel">
        <header class="gma__edhead">
          <div>
            <h3>化学平衡的判断</h3>
            <div class="gma__chips">
              <span class="gm-chip">高中化学</span>
              <span class="gm-chip gm-chip--sky">2 道题</span>
            </div>
          </div>
          <span class="gm-chip gm-chip--amber"><i class="fas fa-circle" style="font-size: 6px" aria-hidden="true"></i>待保存</span>
        </header>

        <div class="gma__card">
          <div class="gma__card-head">
            <span class="gma__qno">第 1 题</span>
            <span class="gm-chip gm-code gma__qid">#1</span>
            <span class="gm-chip gm-chip--lime"><i class="fas fa-check" aria-hidden="true"></i>已设置</span>
            <slot name="pin-question" />
          </div>
          <div class="gma__switch-row">
            <span class="gma__switch-wrap">
              <small>自动批阅</small>
              <span class="gma__switch is-on" role="img" aria-label="自动批阅打开">
                <i></i>
              </span>
              <slot name="pin-switch" />
            </span>
          </div>
          <div class="gma__answer">
            <span class="gma__placeholder">填写第 1 题的标准答案</span>
            <span class="gma__typed">正向，且固体和纯液体的量不改变平衡。<span class="gma__caret" aria-hidden="true"></span></span>
          </div>
        </div>

        <footer class="gma__foot">
          <span class="gma__sync"><i class="fas fa-circle-check" aria-hidden="true"></i>已同步</span>
          <span class="gma__summary">共 2 题 · 自动批阅 1 题</span>
          <span class="gm-btn gm-btn--primary gma__save">
            批量保存
            <slot name="pin-save" />
          </span>
        </footer>
      </section>
    </div>
  </div>
</template>

<style scoped>
.gma {
  padding: 12px 14px 40px;
  background: var(--paper-0);
}

.gma__tabs {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-bottom: 9px;
}

.gma__tab {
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

.gma__tab.is-active {
  border-color: var(--ink);
  background: var(--lime);
  color: var(--ink);
  box-shadow: 2px 2px 0 var(--ink);
}

.gma__filters {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 9px;
}

.gma__subjects,
.gma__status {
  display: flex;
  align-items: center;
  gap: 5px;
}

.gma__subject {
  position: relative;
  display: inline-flex;
  align-items: center;
  height: 26px;
  padding: 0 10px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  font-size: 10px;
  font-weight: 800;
  white-space: nowrap;
}

.gma__subject.is-active { background: var(--butter); box-shadow: 2px 2px 0 var(--ink); }

.gma__seg {
  display: inline-flex;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  overflow: visible;
}

.gma__seg em {
  display: inline-flex;
  align-items: center;
  height: 24px;
  padding: 0 9px;
  font-style: normal;
  font-size: 10px;
  font-weight: 700;
  color: var(--text-2);
  border-radius: 999px;
}

.gma__seg em.is-active {
  margin: -1.5px;
  border: 1.5px solid var(--ink);
  background: var(--lime);
  color: var(--ink);
  font-weight: 800;
}

.gma__search {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 26px;
  padding: 0 9px;
  border: 1.5px solid var(--ink);
  border-radius: 10px;
  background: var(--paper-1);
  color: var(--text-3);
  font-size: 10px;
  white-space: nowrap;
}

.gma__body {
  display: grid;
  grid-template-columns: 128px minmax(0, 1fr);
  gap: 10px;
  align-items: stretch;
}

.gma__tree {
  display: flex;
  flex-direction: column;
  gap: 5px;
  padding: 8px;
}

.gma__article {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 7px 8px;
  border: 1.5px solid transparent;
  border-radius: 10px;
}

.gma__article.is-active {
  border-color: var(--ink);
  background: var(--paper-2);
}

.gma__article b { font-size: 10.5px; font-weight: 800; line-height: 1.3; }
.gma__article small { display: flex; align-items: center; gap: 4px; font-size: 9px; color: var(--text-3); }
.gma__mini { height: 16px; padding: 0 5px; font-size: 8px; border-width: 1px; }

.gma__editor {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 11px 12px;
}

.gma__edhead {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
}

.gma__edhead h3 {
  margin: 0 0 5px;
  font-family: var(--font-display);
  font-size: 17px;
  font-weight: 800;
  line-height: 1.1;
}

.gma__chips { display: flex; gap: 5px; flex-wrap: wrap; }

/* 答案卡片 */
.gma__card {
  position: relative;
  padding: 10px;
  border: 1.5px solid var(--ink);
  border-radius: 12px;
  background: var(--paper-1);
  box-shadow: 3px 3px 0 var(--ink);
}

.gma__card-head {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.gma__qno {
  font-family: var(--font-display);
  font-size: 13px;
  font-weight: 800;
}

.gma__qid { height: 19px; padding: 0 6px; font-size: 9px; }

.gma__card-head > .gm-chip--lime { height: 19px; padding: 0 6px; font-size: 9px; }

.gma__switch-row {
  display: flex;
  align-items: center;
  margin-top: 8px;
}

.gma__switch-wrap {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.gma__switch-wrap small {
  font-size: 10px;
  font-weight: 800;
  color: var(--text-2);
  white-space: nowrap;
}

.gma__switch {
  display: inline-flex;
  align-items: center;
  width: 34px;
  height: 20px;
  padding: 2px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-2);
}

.gma__switch i {
  display: block;
  width: 13px;
  height: 13px;
  border: 1.5px solid var(--ink);
  border-radius: 50%;
  background: var(--paper-1);
  transition: transform 0.2s var(--ease-spring);
}

.gma__switch.is-on { background: var(--lime); }
.gma__switch.is-on i { transform: translateX(14px); }

.gma__answer {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-height: 62px;
  margin-top: 8px;
  padding: 8px 9px;
  border: 1.5px solid var(--ink);
  border-radius: 10px;
  background: var(--paper-0);
}

.gma__placeholder { font-size: 10px; color: var(--text-3); }
.gma__typed { font-size: 10.5px; font-weight: 600; line-height: 1.5; color: var(--ink); }

.gma__caret {
  display: inline-block;
  width: 1.5px;
  height: 11px;
  margin-left: 2px;
  vertical-align: -1px;
  background: var(--ink);
  animation: gma-blink 1s steps(1) infinite;
}

@keyframes gma-blink {
  50% { opacity: 0; }
}

.gma__foot {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.gma__sync {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 10px;
  font-weight: 800;
  color: var(--text-2);
}

.gma__sync i { color: var(--teal); }

.gma__summary {
  margin-left: auto;
  font-size: 10px;
  color: var(--text-3);
  white-space: nowrap;
}

.gma__save {
  position: relative;
  height: 28px;
  padding: 0 12px;
  font-size: 11px;
}

@container (max-width: 620px) {
  .gma__body { grid-template-columns: minmax(0, 1fr); }
  .gma__tree { flex-direction: row; flex-wrap: wrap; }
  .gma__article { flex: 1 1 120px; }
  .gma__search { display: none; }
}

@container (max-width: 460px) {
  .gma { padding: 10px 10px 38px; }
  .gma__tab:not(.is-active) { display: none; }
  .gma__summary { display: none; }
  .gma__save { margin-left: auto; }
}

@media (prefers-reduced-motion: reduce) {
  .gma__caret { animation: none; }
}
</style>