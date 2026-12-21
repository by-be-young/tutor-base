<template>
  <div class="gmdlg gm-root gm-dots-bg">
    <div class="gmdlg__card">
      <header class="gmdlg__head">
        <h3>新建课件</h3>
        <span class="gmdlg__x"><i class="fas fa-xmark" aria-hidden="true"></i></span>
      </header>

      <div class="gmdlg__field">
        <span class="gmdlg__label">所在目录</span>
        <span class="gm-input gmdlg__inp">
          <i class="fas fa-folder-open" aria-hidden="true"></i>
          高中化学 / 第一轮复习
          <i class="fas fa-caret-down" aria-hidden="true"></i>
        </span>
        <slot name="pin-dir" />
      </div>

      <div class="gmdlg__field">
        <span class="gmdlg__label">课件名称</span>
        <span class="gm-input gm-input--focus gmdlg__inp">
          化学平衡的判断<span class="gmdlg__caret" aria-hidden="true"></span>
        </span>
        <slot name="pin-name" />
      </div>

      <p class="gmdlg__hint">
        <i class="fas fa-circle-info" aria-hidden="true"></i>
        不用写 .md 后缀 · 创建后立即发布并打开编辑器
      </p>

      <footer class="gmdlg__foot">
        <span class="gm-btn gm-btn--ghost">取消</span>
        <span class="gm-btn gm-btn--primary gmdlg__submit">
          创建并发布
          <slot name="pin-submit" />
        </span>
      </footer>
    </div>
  </div>
</template>

<style scoped>
.gmdlg {
  display: flex;
  justify-content: center;
  padding: 26px 18px 30px;
}

.gmdlg__card {
  position: relative;
  width: min(100%, 340px);
  padding: 16px 18px 16px;
  border: 2px solid var(--ink);
  border-radius: 16px;
  background: var(--paper-1);
  box-shadow: 6px 6px 0 var(--ink);
}

.gmdlg__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.gmdlg__head h3 {
  margin: 0;
  font-family: var(--font-display);
  font-size: 17px;
  font-weight: 800;
}

.gmdlg__x {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: 1.5px solid var(--ink);
  border-radius: 50%;
  font-size: 10px;
}

.gmdlg__field {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-bottom: 10px;
}

.gmdlg__label {
  font-size: 10px;
  font-weight: 800;
  color: var(--text-2);
  letter-spacing: 0.04em;
}

.gmdlg__inp { height: 34px; font-size: 11px; }
.gmdlg__inp > .fa-folder-open { margin-left: 0; color: var(--ink); font-size: 11px; }

.gmdlg__caret {
  display: inline-block;
  width: 1.5px;
  height: 14px;
  margin-left: 1px;
  background: var(--ink);
  animation: gmdlg-blink 1s steps(1) infinite;
}

@keyframes gmdlg-blink {
  50% { opacity: 0; }
}

.gmdlg__hint {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 4px 0 12px;
  padding: 6px 8px;
  border-radius: 8px;
  background: var(--paper-2);
  color: var(--text-2);
  font-size: 10px;
  line-height: 1.4;
}

.gmdlg__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.gmdlg__submit {
  position: relative;
  height: 30px;
  padding: 0 14px;
  font-size: 11px;
}

@media (prefers-reduced-motion: reduce) {
  .gmdlg__caret { animation: none; }
}
</style>