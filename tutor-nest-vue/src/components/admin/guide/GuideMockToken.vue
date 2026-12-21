<template>
  <div class="gmt gm-root" :class="`gmt--${variant}`">
    <section class="gmt__panel gm-panel">
      <header class="gmt__head">
        <span class="gmt__icon"><i class="fas fa-key" aria-hidden="true"></i></span>
        <div>
          <h3>Agent 接入令牌</h3>
          <p>独立令牌，只能管理你名下的课件；可随时吊销。</p>
        </div>
      </header>

      <div class="gmt__form">
        <span class="gm-input gmt__name">课件上传 Agent</span>
        <span class="gm-input gmt__select">30 天<i class="fas fa-caret-down" aria-hidden="true"></i></span>
        <span class="gm-btn gm-btn--primary gmt__create">
          <i class="fas fa-plus" aria-hidden="true"></i>创建令牌
          <slot v-if="variant === 'create'" name="pin-create" />
        </span>
      </div>

      <!-- 新建后：一次性明文 -->
      <div v-if="variant === 'create'" class="gmt__created">
        <p class="gmt__warn">
          <i class="fas fa-triangle-exclamation" aria-hidden="true"></i>
          令牌只显示这一次，请立即复制保存：
        </p>
        <div class="gmt__codewrap">
          <code class="gmt__code">tbt_pat_9fK2••••••••••••Qx7A</code>
          <slot name="pin-copy" />
        </div>
        <div class="gmt__created-actions">
          <span class="gm-btn gm-btn--warm"><i class="fas fa-copy" aria-hidden="true"></i>复制令牌</span>
          <span class="gm-btn">我已保存</span>
          <small>之后可在「我的」里管理</small>
        </div>
        <p class="gmt__tip">
          <i class="fas fa-circle-info" aria-hidden="true"></i>
          拿到令牌后，把它和接口清单一起交给 Agent 即可。
        </p>
      </div>

      <!-- 已创建：令牌列表 -->
      <div v-else class="gmt__list">
        <div class="gmt__row">
          <div class="gmt__row-main">
            <b>课件上传 Agent</b>
            <small><code>tbt_pat_9fK2…Qx7A</code> · 30 天</small>
          </div>
          <span class="gm-chip gm-chip--lime gmt__ok">
            <i class="fas fa-circle" style="font-size: 6px" aria-hidden="true"></i>有效
          </span>
          <div class="gmt__dates">
            <small>到期 2027-01-20</small>
            <small>最近使用 2026-12-21 10:24</small>
          </div>
          <span class="gm-btn gm-btn--sm gmt__revoke">
            吊销
            <slot name="pin-revoke" />
          </span>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
defineProps({
  variant: { type: String, default: 'create' }
})
</script>

<style scoped>
.gmt {
  padding: 16px 14px 14px;
  background: var(--paper-0);
}

.gmt--manage { padding-bottom: 42px; }

.gmt__panel {
  padding: 13px 14px 14px;
  background: var(--paper-1);
}

.gmt__head {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  margin-bottom: 12px;
}

.gmt__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  flex: none;
  border: 1.5px solid var(--ink);
  border-radius: 9px;
  background: var(--butter);
  box-shadow: 2px 2px 0 var(--ink);
  font-size: 12px;
}

.gmt__head h3 {
  margin: 0;
  font-family: var(--font-display);
  font-size: 15px;
  font-weight: 800;
  line-height: 1.2;
}

.gmt__head p {
  margin: 3px 0 0;
  font-size: 10px;
  line-height: 1.45;
  color: var(--text-2);
}

/* 新建表单 */
.gmt__form {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.gmt__name {
  flex: 1 1 130px;
  height: 30px;
  min-width: 0;
}

.gmt__select {
  flex: none;
  height: 30px;
  width: 76px;
  border-radius: 999px;
}

.gmt__create {
  position: relative;
  flex: none;
  height: 30px;
  padding: 0 11px;
}

.gmt__created {
  margin-top: 12px;
  padding: 10px 11px 10px;
  border: 1.5px solid var(--ink);
  border-radius: 12px;
  background: #fff4cc;
}

.gmt__warn {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0 0 7px;
  font-size: 10.5px;
  font-weight: 800;
  color: var(--text-1);
}

.gmt__warn i { color: var(--vermilion); font-size: 11px; }

.gmt__codewrap {
  position: relative;
  display: flex;
  align-items: center;
  min-height: 34px;
  padding: 6px 9px;
  border: 1.5px solid var(--ink);
  border-radius: 9px;
  background: var(--paper-1);
}

.gmt__code {
  font-family: var(--font-mono);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.02em;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  padding-right: 120px;
}

.gmt__created-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  margin-top: 9px;
}

.gmt__created-actions .gm-btn { height: 26px; font-size: 10px; }
.gmt__created-actions small { margin-left: auto; font-size: 9px; color: var(--text-3); white-space: nowrap; }

.gmt__tip {
  display: flex;
  align-items: center;
  gap: 5px;
  margin: 8px 0 0;
  font-size: 9.5px;
  color: var(--text-2);
}

/* 令牌列表 */
.gmt__list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.gmt__row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  padding: 9px 10px;
  border: 1.5px solid var(--ink);
  border-radius: 12px;
  background: var(--paper-1);
  box-shadow: 3px 3px 0 var(--ink);
}

.gmt__row-main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 110px;
  flex: 1 1 120px;
}

.gmt__row-main b { font-size: 11px; font-weight: 800; }
.gmt__row-main small { font-size: 9px; color: var(--text-3); white-space: nowrap; }
.gmt__row-main code { font-family: var(--font-mono); }

.gmt__ok { flex: none; height: 20px; padding: 0 7px; font-size: 9px; }

.gmt__dates {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.gmt__dates small { font-size: 9px; color: var(--text-3); white-space: nowrap; }

.gmt__revoke {
  position: relative;
  flex: none;
  margin-left: auto;
  height: 25px;
  background: #ffd9cf;
  color: var(--vermilion);
  font-size: 10px;
}

@container (max-width: 520px) {
  .gmt__dates { display: none; }
  .gmt__created-actions small { display: none; }
  .gmt__code { padding-right: 34px; }
}

@container (max-width: 400px) {
  .gmt { padding: 10px 10px 12px; }
  .gmt--manage { padding-bottom: 42px; }
  .gmt__name { flex-basis: 100%; }
}
</style>