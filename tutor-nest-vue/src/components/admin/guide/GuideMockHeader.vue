<template>
  <header class="gmh">
    <div class="gmh__brand">
      <span class="gmh__logo">N</span>
      <b>NEST</b>
      <span class="gmh__sub">管理台</span>
    </div>
    <nav class="gmh__nav">
      <span
        v-for="item in items"
        :key="item.label"
        class="gmh__link"
        :class="{ 'is-active': item.label === active }"
      >
        <i :class="item.icon" aria-hidden="true"></i>{{ item.label }}
        <slot v-if="item.label === active" name="pin" />
      </span>
    </nav>
    <div class="gmh__actions">
      <span class="gmh__search"><i class="fas fa-magnifying-glass" aria-hidden="true"></i><em>搜索</em><kbd>Ctrl K</kbd></span>
      <span class="gmh__user">
        <span class="gmh__avatar">林</span>
        <span class="gmh__meta"><b>林老师</b><small>管理员</small></span>
      </span>
    </div>
  </header>
</template>

<script setup>
defineProps({
  active: { type: String, default: '课件' }
})

const items = [
  { label: '学员', icon: 'fas fa-users' },
  { label: '批阅', icon: 'fas fa-pen-nib' },
  { label: '工作台', icon: 'fas fa-chart-line' },
  { label: '课件', icon: 'fas fa-book-open' },
  { label: '我的', icon: 'fas fa-user-gear' }
]
</script>

<style scoped>
.gmh {
  position: relative;
  z-index: 3;
  display: flex;
  align-items: center;
  gap: 14px;
  height: 50px;
  padding: 0 14px;
  background: var(--paper-1);
  border-bottom: 1.5px solid var(--ink);
}

.gmh__brand {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: none;
}

.gmh__logo {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: 1.5px solid var(--ink);
  border-radius: 8px;
  background: var(--vermilion);
  color: #fff;
  font-family: var(--font-display);
  font-size: 14px;
  font-weight: 800;
  transform: rotate(-4deg);
}

.gmh__brand b {
  font-family: var(--font-display);
  font-size: 15px;
  letter-spacing: -0.02em;
}

.gmh__sub {
  padding: 2px 6px;
  border: 1px solid var(--ink);
  border-radius: 6px;
  font-size: 9px;
  font-weight: 700;
  color: var(--text-2);
}

.gmh__nav {
  display: flex;
  align-items: center;
  gap: 3px;
  margin-left: 4px;
}

.gmh__link {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 28px;
  padding: 0 10px;
  border: 1.5px solid transparent;
  border-radius: 999px;
  color: var(--text-2);
  font-size: 11px;
  font-weight: 700;
  white-space: nowrap;
}

.gmh__link i { font-size: 10px; }

.gmh__link.is-active {
  border-color: var(--ink);
  background: var(--lime);
  color: var(--ink);
  box-shadow: 2px 2px 0 var(--ink);
}

.gmh__actions {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-left: auto;
}

.gmh__search {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  padding: 0 10px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-0);
  color: var(--text-2);
  font-size: 10px;
  font-weight: 600;
}

.gmh__search i { font-size: 10px; }
.gmh__search em { font-style: normal; }

.gmh__search kbd {
  padding: 1px 5px;
  border: 1px solid var(--ink);
  border-radius: 5px;
  background: var(--paper-1);
  font-family: var(--font-mono);
  font-size: 9px;
}

.gmh__user {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.gmh__avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border: 1.5px solid var(--ink);
  border-radius: 50%;
  background: var(--butter);
  font-size: 11px;
  font-weight: 800;
}

.gmh__meta {
  display: flex;
  flex-direction: column;
  line-height: 1.15;
}

.gmh__meta b { font-size: 10px; }
.gmh__meta small { font-size: 9px; color: var(--text-3); }

@container (max-width: 640px) {
  .gmh__search kbd,
  .gmh__meta { display: none; }
  .gmh__sub { display: none; }
  .gmh__link { padding: 0 8px; }
  .gmh__search em { display: none; }
  .gmh__search { padding: 0 8px; }
}

@container (max-width: 460px) {
  .gmh { gap: 8px; padding: 0 10px; }
  .gmh__link { padding: 0 7px; font-size: 10px; }
  .gmh__link i { display: none; }
  .gmh__search { display: none; }
}
</style>