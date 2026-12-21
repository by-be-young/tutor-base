<template>
  <div class="gmtl gm-root">
    <div class="gmtl__win">
      <header class="gmtl__bar">
        <span class="gmtl__dots" aria-hidden="true"><i></i><i></i><i></i></span>
        <span class="gmtl__title">Terminal — courseware-cli</span>
        <span class="gmtl__env"><i class="fas fa-key" aria-hidden="true"></i>TUTOR_API_TOKEN 已设置</span>
      </header>
      <div class="gmtl__body">
        <p class="gmtl__line">
          <span class="gmtl__ps">PS&gt;</span>
          <span class="gmtl__cmd">node scripts/courseware-cli.mjs doctor</span>
          <slot name="pin-cmd" />
        </p>
        <p class="gmtl__out gmtl__out--ok">
          <i class="fas fa-check" aria-hidden="true"></i>
          令牌有效，可管理 3 个课件科目
        </p>

        <p class="gmtl__line">
          <span class="gmtl__ps">PS&gt;</span>
          <span class="gmtl__cmd">node scripts/courseware-cli.mjs push --subject 高中化学 --dir ./courseware</span>
        </p>
        <p class="gmtl__out gmtl__out--ok gmtl__last">
          <i class="fas fa-check" aria-hidden="true"></i>
          已发布 v7：共 12 篇，变更 12，删除 0
          <slot name="pin-ok" />
        </p>
        <p class="gmtl__line">
          <span class="gmtl__ps">PS&gt;</span>
          <span class="gmtl__cursor" aria-hidden="true"></span>
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.gmtl {
  padding: 16px 14px 18px;
  background: var(--paper-0);
}

.gmtl__win {
  overflow: hidden;
  border: 2px solid var(--ink);
  border-radius: 16px;
  background: #1a1813;
  box-shadow: 6px 6px 0 var(--ink);
}

.gmtl__bar {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 32px;
  padding: 0 12px;
  border-bottom: 1.5px solid rgba(243, 236, 221, 0.22);
  background: #2a261d;
  color: #d9d0bc;
  font-family: var(--font-mono);
  font-size: 10px;
}

.gmtl__dots {
  display: inline-flex;
  gap: 4px;
  flex: none;
}

.gmtl__dots i {
  display: block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--vermilion);
}

.gmtl__dots i:nth-child(2) { background: var(--butter); }
.gmtl__dots i:nth-child(3) { background: var(--lime); }

.gmtl__title {
  flex: 1;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.gmtl__env {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex: none;
  padding: 2px 7px;
  border: 1px solid var(--lime);
  border-radius: 999px;
  color: var(--lime);
  font-size: 9px;
  white-space: nowrap;
}

.gmtl__body {
  padding: 13px 14px 15px;
  font-family: var(--font-mono);
  font-size: 10.5px;
  line-height: 1.6;
}

.gmtl__line,
.gmtl__out {
  position: relative;
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
}

.gmtl__line { color: #f3ecdd; }
.gmtl__ps { color: var(--lime); margin-right: 6px; font-weight: 700; }
.gmtl__cmd { color: #f3ecdd; }

.gmtl__out {
  padding-left: 16px;
  color: #c8dba0;
}

.gmtl__out i {
  position: absolute;
  left: 0;
  top: 0.32em;
  color: var(--lime);
  font-size: 9px;
}

.gmtl__out--ok { margin-bottom: 8px; }
.gmtl__last { margin-bottom: 8px; color: #e8f7b4; font-weight: 700; }
.gmtl__out--ok:last-of-type { margin-bottom: 8px; }

.gmtl__cursor {
  display: inline-block;
  width: 7px;
  height: 12px;
  background: var(--lime);
  vertical-align: -2px;
  animation: gmtl-blink 1.05s steps(1) infinite;
}

@keyframes gmtl-blink {
  50% { opacity: 0; }
}

@container (max-width: 560px) {
  .gmtl { padding: 12px 10px 14px; }
  .gmtl__body { font-size: 9.5px; padding: 11px 11px 12px; }
  .gmtl__env { display: none; }
}

@media (prefers-reduced-motion: reduce) {
  .gmtl__cursor { animation: none; }
}
</style>