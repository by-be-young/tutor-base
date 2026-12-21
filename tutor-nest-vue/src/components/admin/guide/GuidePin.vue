<template>
  <span class="gpin" :class="[`gpin--${tone}`, `gpin--${side}`, { 'is-pulse': pulse }]" aria-hidden="true">
    <span class="gpin__dot">{{ n }}</span>
    <span v-if="label" class="gpin__label">{{ label }}</span>
  </span>
</template>

<script setup>
defineProps({
  n: { type: [String, Number], required: true },
  label: { type: String, default: '' },
  tone: { type: String, default: 'red' },
  side: { type: String, default: 'right' },
  pulse: { type: Boolean, default: true }
})
</script>

<style scoped>
.gpin {
  --pin-bg: var(--vermilion);
  --pin-fg: #fff;
  position: absolute;
  z-index: 8;
  display: inline-flex;
  align-items: center;
  pointer-events: none;
}

.gpin--red { --pin-bg: var(--vermilion); --pin-fg: #fff; }
.gpin--blue { --pin-bg: var(--cobalt); --pin-fg: #fff; }
.gpin--lime { --pin-bg: var(--lime); --pin-fg: var(--ink); }
.gpin--amber { --pin-bg: var(--butter); --pin-fg: var(--ink); }
.gpin--ink { --pin-bg: var(--ink); --pin-fg: var(--paper-1); }

.gpin__dot {
  position: relative;
  z-index: 2;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 24px;
  height: 24px;
  padding: 0 6px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--pin-bg);
  color: var(--pin-fg);
  font-family: var(--font-display);
  font-size: 12px;
  font-weight: 800;
  line-height: 1;
  box-shadow: 2px 2px 0 var(--ink);
}

.gpin__label {
  position: relative;
  display: inline-block;
  margin-left: 9px;
  padding: 3px 9px;
  border: 1.5px solid var(--ink);
  border-radius: 8px;
  background: var(--paper-1);
  color: var(--ink);
  font-family: var(--font-body);
  font-size: 11px;
  font-weight: 800;
  line-height: 1.35;
  white-space: nowrap;
  box-shadow: 2px 2px 0 var(--ink);
}

.gpin__label::before {
  content: '';
  position: absolute;
  left: -5.5px;
  top: 50%;
  width: 8px;
  height: 8px;
  background: var(--paper-1);
  border-left: 1.5px solid var(--ink);
  border-bottom: 1.5px solid var(--ink);
  transform: translateY(-50%) rotate(45deg);
}

.gpin--left { flex-direction: row-reverse; }
.gpin--left .gpin__label { margin-left: 0; margin-right: 9px; }
.gpin--left .gpin__label::before {
  left: auto;
  right: -5.5px;
  transform: translateY(-50%) rotate(225deg);
}

.gpin--bottom { flex-direction: column; align-items: flex-start; }
.gpin--bottom .gpin__label { margin: 9px 0 0; }
.gpin--bottom .gpin__label::before {
  left: 12px;
  top: -5.5px;
  transform: rotate(135deg);
}

.gpin--top { flex-direction: column-reverse; align-items: flex-start; }
.gpin--top .gpin__label { margin: 0 0 9px; }
.gpin--top .gpin__label::before {
  left: 12px;
  bottom: -5.5px;
  top: auto;
  transform: rotate(-45deg);
}

@keyframes pin-ring {
  0% { transform: scale(0.85); opacity: 0.85; }
  100% { transform: scale(1.95); opacity: 0; }
}

.gpin.is-pulse .gpin__dot::after {
  content: '';
  position: absolute;
  inset: -2px;
  z-index: -1;
  border: 2px solid var(--pin-bg);
  border-radius: 999px;
  animation: pin-ring 1.9s ease-out infinite;
}

/* 窄屏示意图里只保留编号圆点，点击放大后（容器 ≥ 740px）标签重新出现 */
@container (max-width: 640px) {
  .gpin__label { display: none; }
}

@media (prefers-reduced-motion: reduce) {
  .gpin.is-pulse .gpin__dot::after { animation: none; display: none; }
}
</style>