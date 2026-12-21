<template>
  <div class="goff gm-root gm-dots-bg">
    <div class="goff__stack">
      <div class="goff__card gm-panel">
        <header>
          <span class="goff__ic goff__ic--ink"><i class="fas fa-terminal" aria-hidden="true"></i></span>
          <b>终端：设置令牌</b>
          <slot name="pin-env" />
        </header>
        <div class="goff__term">
          <p><span class="goff__ps">PS&gt;</span> $env:TUTOR_API_TOKEN = <em>'tbt_pat_••••••••••••'</em></p>
          <p><span class="goff__ps">PS&gt;</span> node scripts/courseware-cli.mjs doctor</p>
        </div>
      </div>

      <div class="goff__card gm-panel">
        <header>
          <span class="goff__ic goff__ic--sky"><i class="fas fa-file-code" aria-hidden="true"></i></span>
          <b>接口清单</b>
          <slot name="pin-doc" />
        </header>
        <div class="goff__doc">
          <i class="fas fa-file-lines" aria-hidden="true"></i>
          <div>
            <code>docs/agent-courseware-api.md</code>
            <small>接口地址 · 字段 · 错误码 · CLI 用法</small>
          </div>
          <span class="gm-chip gm-chip--lime">Markdown</span>
        </div>
      </div>
    </div>

    <div class="goff__arrow" aria-hidden="true">
      <span class="goff__sticker">丢给 Agent</span>
      <i class="fas fa-arrow-right-long"></i>
    </div>

    <div class="goff__bot">
      <span class="goff__robot"><i class="fas fa-robot" aria-hidden="true"></i></span>
      <b>Agent</b>
      <small>读文档 · 调接口</small>
    </div>
  </div>
</template>

<style scoped>
.goff {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 18px 14px 20px;
}

.goff__stack {
  display: flex;
  flex-direction: column;
  gap: 10px;
  flex: 1 1 240px;
  max-width: 390px;
  min-width: 0;
}

.goff__card {
  padding: 9px 11px 10px;
  background: var(--paper-1);
}

.goff__card header {
  position: relative;
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 7px;
  min-height: 24px;
}

.goff__card header b {
  font-size: 11px;
  font-weight: 800;
}

.goff__ic {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  border: 1.5px solid var(--ink);
  border-radius: 7px;
  font-size: 9px;
  flex: none;
}

.goff__ic--ink { background: var(--ink); color: var(--lime); }
.goff__ic--sky { background: var(--sky); color: var(--ink); }

.goff__term {
  padding: 7px 9px;
  border: 1.5px solid var(--ink);
  border-radius: 9px;
  background: #1a1813;
  color: #f3ecdd;
  font-family: var(--font-mono);
  font-size: 9.5px;
  line-height: 1.75;
  overflow: hidden;
}

.goff__term p {
  margin: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.goff__ps { color: var(--lime); }
.goff__term em { font-style: normal; color: var(--butter); }

.goff__doc {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 9px;
  border: 1.5px dashed var(--ink);
  border-radius: 9px;
  background: var(--paper-0);
}

.goff__doc > i {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border: 1.5px solid var(--ink);
  border-radius: 8px;
  background: var(--sky);
  font-size: 11px;
  flex: none;
}

.goff__doc div { display: flex; flex-direction: column; gap: 1px; min-width: 0; flex: 1; }
.goff__doc code { font-family: var(--font-mono); font-size: 9.5px; font-weight: 700; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.goff__doc small { font-size: 9px; color: var(--text-3); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.goff__doc .gm-chip { height: 18px; padding: 0 6px; font-size: 8px; flex: none; }

.goff__arrow {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  flex: none;
  color: var(--ink);
}

.goff__arrow > i { font-size: 26px; }

.goff__sticker {
  padding: 4px 9px;
  border: 1.5px solid var(--ink);
  border-radius: 8px;
  background: var(--pink);
  font-family: var(--font-display);
  font-size: 11px;
  font-weight: 800;
  white-space: nowrap;
  box-shadow: 2px 2px 0 var(--ink);
  transform: rotate(-5deg);
}

.goff__bot {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  flex: none;
  width: 88px;
}

.goff__robot {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 66px;
  height: 66px;
  border: 2px solid var(--ink);
  border-radius: 22px;
  background: var(--lime);
  box-shadow: 4px 4px 0 var(--ink);
  font-size: 30px;
  animation: goff-float 3.4s ease-in-out infinite;
}

.goff__bot b { font-family: var(--font-display); font-size: 14px; font-weight: 800; margin-top: 3px; }
.goff__bot small { font-size: 9px; color: var(--text-3); text-align: center; line-height: 1.3; }

@keyframes goff-float {
  0%, 100% { transform: translateY(0) rotate(-2deg); }
  50% { transform: translateY(-5px) rotate(2deg); }
}

@container (max-width: 600px) {
  .goff {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
  }
  .goff__stack { max-width: none; flex: none; }
  .goff__arrow { flex-direction: row; justify-content: center; gap: 10px; }
  .goff__arrow > i { transform: rotate(90deg); font-size: 20px; }
  .goff__bot { width: auto; flex-direction: row; justify-content: center; gap: 8px; }
  .goff__robot { width: 40px; height: 40px; border-radius: 13px; font-size: 18px; box-shadow: 3px 3px 0 var(--ink); }
  .goff__bot b { margin-top: 0; }
}

@media (prefers-reduced-motion: reduce) {
  .goff__robot { animation: none; }
}
</style>