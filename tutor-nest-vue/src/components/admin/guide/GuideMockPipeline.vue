<template>
  <div class="gmp gm-root gm-dots-bg">
    <div class="gmp__src">
      <span class="gmp__file">
        <i class="fas fa-file-lines" style="background: var(--sky)" aria-hidden="true"></i>
        <span><b>Markdown</b><small>× 12 篇</small></span>
      </span>
      <span class="gmp__file">
        <i class="fas fa-key" style="background: var(--butter)" aria-hidden="true"></i>
        <span><b>answers.json</b><small>标准答案</small></span>
      </span>
      <span class="gmp__file">
        <i class="fas fa-image" style="background: var(--pink)" aria-hidden="true"></i>
        <span><b>图片</b><small>× 4 张</small></span>
      </span>
    </div>

    <div class="gmp__flow" aria-hidden="true">
      <span class="gmp__badge">一次同步</span>
      <i class="fas fa-arrow-right-long"></i>
    </div>

    <div class="gmp__dest">
      <span class="gmp__dest-icon">学</span>
      <span class="gmp__dest-copy">
        <b>学巢课件库</b>
        <small>高中化学 · 第一轮复习</small>
      </span>
      <span class="gm-chip gm-chip--lime gmp__ver"><i class="fas fa-code-branch" aria-hidden="true"></i>v7</span>
    </div>
  </div>
</template>

<style scoped>
.gmp {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 20px 14px 22px;
  flex-wrap: nowrap;
}

.gmp__src {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
  justify-content: center;
}

.gmp__file {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 9px 6px 6px;
  border: 1.5px solid var(--ink);
  border-radius: 12px;
  background: var(--paper-1);
  box-shadow: 3px 3px 0 var(--ink);
}

.gmp__file i {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: 1.5px solid var(--ink);
  border-radius: 8px;
  font-size: 10px;
  flex: none;
}

.gmp__file span { display: flex; flex-direction: column; line-height: 1.2; }
.gmp__file b { font-family: var(--font-mono); font-size: 9.5px; font-weight: 700; white-space: nowrap; }
.gmp__file small { font-size: 9px; color: var(--text-3); white-space: nowrap; }

.gmp__flow {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  flex: none;
}

.gmp__badge {
  padding: 2px 7px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--lime);
  font-size: 9px;
  font-weight: 800;
  white-space: nowrap;
  transform: rotate(-4deg);
}

.gmp__flow > i { font-size: 24px; }

.gmp__dest {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px 8px 8px;
  border: 2px solid var(--ink);
  border-radius: 15px;
  background: var(--paper-1);
  box-shadow: 5px 5px 0 var(--ink);
  flex: none;
}

.gmp__dest-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border: 1.5px solid var(--ink);
  border-radius: 10px;
  background: var(--vermilion);
  color: #fff;
  font-family: var(--font-display);
  font-size: 18px;
  font-weight: 800;
  flex: none;
}

.gmp__dest-copy { display: flex; flex-direction: column; line-height: 1.25; }
.gmp__dest-copy b { font-family: var(--font-display); font-size: 13px; font-weight: 800; white-space: nowrap; }
.gmp__dest-copy small { font-size: 9px; color: var(--text-3); white-space: nowrap; }
.gmp__ver { height: 22px; padding: 0 8px; font-family: var(--font-mono); font-size: 10px; }

@container (max-width: 620px) {
  .gmp { flex-direction: column; gap: 8px; padding: 14px 12px 16px; }
  .gmp__flow { flex-direction: row; gap: 6px; }
  .gmp__flow > i { transform: rotate(90deg); font-size: 18px; }
  .gmp__file { padding: 5px 7px 5px 5px; }
  .gmp__dest { box-shadow: 3px 3px 0 var(--ink); }
}
</style>