<template>
  <article class="gstep" :class="[`gstep--${tone}`, { 'is-done': done }]">
    <div class="gstep__rail">
      <span class="gstep__no" aria-hidden="true">{{ n }}</span>
      <div class="gstep__copy">
        <h3 class="gstep__title">
          {{ title }}
          <span v-if="optional" class="gstep__opt">可选</span>
        </h3>
        <p class="gstep__line">{{ line }}</p>
      </div>
      <button
        type="button"
        class="gstep__check"
        :class="{ 'is-done': done }"
        :aria-pressed="done"
        @click="$emit('toggle')"
      >
        <span class="gstep__box"><i class="fas fa-check" aria-hidden="true"></i></span>
        {{ done ? '已完成' : '标记完成' }}
      </button>
    </div>
    <div class="gstep__body">
      <slot />
    </div>
  </article>
</template>

<script setup>
defineProps({
  n: { type: String, required: true },
  title: { type: String, required: true },
  line: { type: String, default: '' },
  tone: { type: String, default: 'manual' },
  optional: { type: Boolean, default: false },
  done: { type: Boolean, default: false }
})

defineEmits(['toggle'])
</script>

<style scoped>
.gstep {
  --step-accent: var(--butter);
  position: relative;
  display: grid;
  grid-template-columns: 228px minmax(0, 1fr);
  gap: 28px;
  align-items: start;
}

.gstep--agent { --step-accent: var(--sky); }

/* 左侧时间线 */
.gstep::before {
  content: '';
  position: absolute;
  left: 29px;
  top: 74px;
  bottom: -46px;
  border-left: 2.5px dashed var(--line-strong, rgba(28, 26, 20, 0.35));
}

.gstep:last-child::before { display: none; }

.gstep__rail {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 12px;
  padding-top: 4px;
}

.gstep__no {
  position: relative;
  z-index: 2;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 58px;
  height: 58px;
  border: 2px solid var(--ink);
  border-radius: 16px;
  background: var(--step-accent);
  color: var(--ink);
  font-family: var(--font-display);
  font-size: 28px;
  font-weight: 800;
  line-height: 1;
  box-shadow: 4px 4px 0 var(--ink);
  transform: rotate(-3deg);
  transition: transform 0.2s var(--ease-out);
}

.gstep:hover .gstep__no { transform: rotate(2deg) scale(1.04); }

.gstep__copy { display: flex; flex-direction: column; gap: 6px; }

.gstep__title {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin: 0;
  font-family: var(--font-display);
  font-size: 22px;
  font-weight: 800;
  line-height: 1.15;
  color: var(--ink);
  letter-spacing: -0.01em;
}

.gstep__opt {
  display: inline-flex;
  align-items: center;
  height: 20px;
  padding: 0 8px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  font-family: var(--font-body);
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 0;
}

.gstep__line {
  margin: 0;
  font-size: 13px;
  line-height: 1.65;
  color: var(--text-2);
}

.gstep__check {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 32px;
  padding: 0 12px 0 8px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  color: var(--ink);
  font-family: var(--font-body);
  font-size: 12px;
  font-weight: 800;
  cursor: pointer;
  box-shadow: 2px 2px 0 var(--ink);
  transition: transform 0.15s var(--ease-out), background 0.15s ease;
}

.gstep__check:hover { transform: translate(-1px, -1px); }
.gstep__check:active { transform: translate(1px, 1px); box-shadow: 0 0 0 var(--ink); }

.gstep__box {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  border: 1.5px solid var(--ink);
  border-radius: 6px;
  background: var(--paper-1);
  color: transparent;
  font-size: 10px;
  transition: background 0.15s ease, color 0.15s ease;
}

.gstep__check.is-done { background: var(--lime); }

.gstep__check.is-done .gstep__box {
  background: var(--ink);
  color: var(--lime);
}

.gstep.is-done .gstep__no { background: var(--lime); }

.gstep.is-done .gstep__title { text-decoration: line-through; text-decoration-thickness: 2px; text-decoration-color: var(--vermilion); }

.gstep__body {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

@media (max-width: 920px) {
  .gstep {
    grid-template-columns: minmax(0, 1fr);
    gap: 14px;
  }
  .gstep::before { display: none; }
  .gstep__rail {
    flex-direction: row;
    flex-wrap: wrap;
    align-items: center;
    gap: 10px 14px;
    padding-top: 0;
  }
  .gstep__no { width: 44px; height: 44px; font-size: 22px; border-radius: 13px; box-shadow: 3px 3px 0 var(--ink); }
  .gstep__copy { flex: 1 1 150px; gap: 2px; }
  .gstep__title { font-size: 19px; }
  .gstep__line { font-size: 12px; }
  .gstep__check { order: 4; }
}
</style>