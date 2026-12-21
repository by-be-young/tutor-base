<template>
  <div class="gmi gm-root gm-dots-bg">
    <div class="gmi__card">
      <header class="gmi__head">
        <h3>插入图片</h3>
        <span class="gmi__x"><i class="fas fa-xmark" aria-hidden="true"></i></span>
      </header>

      <div class="gmi__upload">
        <i class="fas fa-cloud-arrow-up" aria-hidden="true"></i>
        <span>选择图片（PNG / JPG / WebP / GIF）</span>
      </div>

      <div class="gmi__preview">
        <div class="gmi__thumb" aria-hidden="true">
          <svg viewBox="0 0 72 52" role="img" aria-label="化学实验烧瓶示意图">
            <rect x="1" y="1" width="70" height="50" rx="8" fill="#fffdf6" stroke="#1c1a14" stroke-width="2" />
            <path d="M29 9h14M32 9v11L20 39c-1.4 2.6.4 5.4 3.3 5.4h25.4c2.9 0 4.7-2.8 3.3-5.4L40 20V9" fill="none" stroke="#1c1a14" stroke-width="2.4" stroke-linejoin="round" stroke-linecap="round" />
            <path d="M25.6 31h20.8l4 9.4c.9 2.2-.7 4-2.8 4H24.4c-2.1 0-3.7-1.8-2.8-4l4-9.4Z" fill="#c9ef4a" stroke="#1c1a14" stroke-width="2" stroke-linejoin="round" />
            <circle cx="33" cy="37" r="2.4" fill="#ffc53d" stroke="#1c1a14" stroke-width="1.6" />
            <circle cx="40" cy="40" r="1.6" fill="#fffdf6" stroke="#1c1a14" stroke-width="1.4" />
            <path d="M52 12l1.3 3.2L56.5 16.5l-3.2 1.3L52 21l-1.3-3.2L47.5 16.5l3.2-1.3L52 12Z" fill="#ff9ebb" stroke="#1c1a14" stroke-width="1.4" stroke-linejoin="round" />
          </svg>
        </div>
        <div class="gmi__meta">
          <b>chem-balance-1.png</b>
          <small>86 KB · 第 2 节 · 本节第 1 张</small>
        </div>
        <span class="gm-chip gm-chip--lime gmi__ok"><i class="fas fa-check" aria-hidden="true"></i>文件名可用</span>
      </div>

      <div class="gmi__field">
        <span class="gmi__label">文件名</span>
        <span class="gm-input gm-input--focus">
          chem-balance-1.png<span class="gmi__caret" aria-hidden="true"></span>
        </span>
        <slot name="pin-name" />
      </div>

      <footer class="gmi__foot">
        <span class="gm-btn gm-btn--ghost">取消</span>
        <span class="gm-btn gm-btn--primary gmi__submit">
          上传并插入
          <slot name="pin-insert" />
        </span>
      </footer>
    </div>
  </div>
</template>

<style scoped>
.gmi {
  display: flex;
  justify-content: center;
  padding: 22px 18px 26px;
}

.gmi__card {
  position: relative;
  width: min(100%, 316px);
  padding: 15px 18px 16px;
  border: 2px solid var(--ink);
  border-radius: 16px;
  background: var(--paper-1);
  box-shadow: 6px 6px 0 var(--ink);
}

.gmi__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 11px;
}

.gmi__head h3 {
  margin: 0;
  font-family: var(--font-display);
  font-size: 17px;
  font-weight: 800;
}

.gmi__x {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: 1.5px solid var(--ink);
  border-radius: 50%;
  font-size: 10px;
}

.gmi__upload {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 5px;
  height: 58px;
  border: 1.5px dashed var(--ink);
  border-radius: 12px;
  background: var(--paper-0);
  color: var(--text-2);
  font-size: 10px;
  font-weight: 700;
}

.gmi__upload i { font-size: 16px; color: var(--ink); }

.gmi__preview {
  display: flex;
  align-items: center;
  gap: 9px;
  margin-top: 10px;
  padding: 7px;
  border: 1.5px solid var(--ink);
  border-radius: 12px;
  background: var(--paper-1);
}

.gmi__thumb {
  width: 58px;
  height: 42px;
  flex: none;
}

.gmi__thumb svg { display: block; width: 100%; height: 100%; }

.gmi__meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
  flex: 1;
}

.gmi__meta b {
  font-family: var(--font-mono);
  font-size: 10px;
  font-weight: 700;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.gmi__meta small { font-size: 9px; color: var(--text-3); white-space: nowrap; }

.gmi__ok {
  flex: none;
  height: 19px;
  padding: 0 6px;
  font-size: 9px;
}

.gmi__field {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-top: 10px;
}

.gmi__label {
  font-size: 10px;
  font-weight: 800;
  color: var(--text-2);
}

.gmi__field .gm-input { height: 32px; font-family: var(--font-mono); font-size: 10.5px; }

.gmi__caret {
  display: inline-block;
  width: 1.5px;
  height: 13px;
  margin-left: -3px;
  background: var(--ink);
  animation: gmi-blink 1s steps(1) infinite;
}

@keyframes gmi-blink {
  50% { opacity: 0; }
}

.gmi__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 13px;
}

.gmi__submit {
  position: relative;
  height: 30px;
  padding: 0 13px;
  font-size: 11px;
}

@media (prefers-reduced-motion: reduce) {
  .gmi__caret { animation: none; }
}
</style>