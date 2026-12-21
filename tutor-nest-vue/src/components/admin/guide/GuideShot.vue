<template>
  <Teleport to="body" :disabled="!zoomed">
  <figure class="shot" :class="[`shot--${tone}`, { 'is-zoomed': zoomed }]">
    <figcaption class="shot__chrome">
      <span class="shot__dots" aria-hidden="true"><i></i><i></i><i></i></span>
      <span class="shot__url"><i class="fas fa-lock" aria-hidden="true"></i>{{ url }}</span>
      <span v-if="badge && !zoomed" class="shot__tag">{{ badge }}</span>
      <button
        v-if="zoomable && !zoomed"
        type="button"
        class="shot__zoom"
        aria-label="放大查看示意图"
        @click.stop="$emit('zoom')"
      >
        <i class="fas fa-magnifying-glass-plus" aria-hidden="true"></i>放大
      </button>
      <button v-if="zoomed" type="button" class="shot__close" @click.stop="$emit('close')">
        <i class="fas fa-xmark" aria-hidden="true"></i>关闭
      </button>
    </figcaption>
    <div
      class="shot__screen"
      :class="{ 'is-clickable': zoomable && !zoomed }"
      @click="handleScreenClick"
    >
      <slot />
    </div>
  </figure>
  </Teleport>
</template>

<script setup>
const props = defineProps({
  url: { type: String, default: 'learn.be-young.top/#/admin/courseware' },
  badge: { type: String, default: '界面示意' },
  tone: { type: String, default: 'paper' },
  zoomable: { type: Boolean, default: true },
  zoomed: { type: Boolean, default: false }
})

const emit = defineEmits(['zoom', 'close'])

function handleScreenClick() {
  if (props.zoomable && !props.zoomed) emit('zoom')
}
</script>

<style scoped>
.shot {
  position: relative;
  margin: 0;
  border: 2px solid var(--ink);
  border-radius: 18px;
  background: var(--paper-1);
  box-shadow: 6px 6px 0 var(--ink);
  overflow: hidden;
  transition: transform 0.2s var(--ease-out), box-shadow 0.2s var(--ease-out);
}

.shot:not(.is-zoomed):hover {
  transform: translate(-2px, -2px);
  box-shadow: 8px 8px 0 var(--ink);
}

.shot__chrome {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 34px;
  padding: 0 12px;
  background: var(--paper-2);
  border-bottom: 1.5px solid var(--ink);
}

.shot--butter .shot__chrome { background: var(--butter); }
.shot--sky .shot__chrome { background: var(--sky); }

.shot__dots {
  display: inline-flex;
  gap: 4px;
  flex: none;
}

.shot__dots i {
  display: block;
  width: 9px;
  height: 9px;
  border: 1px solid var(--ink);
  border-radius: 50%;
  background: var(--vermilion);
}

.shot__dots i:nth-child(2) { background: var(--butter); }
.shot__dots i:nth-child(3) { background: var(--lime); }

.shot__url {
  flex: 1 1 auto;
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  height: 20px;
  padding: 0 10px;
  border: 1px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  color: var(--text-2);
  font-family: var(--font-mono);
  font-size: 10px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.shot__url i { font-size: 8px; flex: none; }

.shot__tag {
  flex: none;
  padding: 2px 6px;
  border: 1px solid var(--ink);
  border-radius: 6px;
  background: var(--paper-1);
  color: var(--text-3);
  font-family: var(--font-mono);
  font-size: 9px;
  font-weight: 700;
  letter-spacing: 0.08em;
  white-space: nowrap;
}

.shot__screen {
  position: relative;
  container-type: inline-size;
  background: var(--paper-0);
  overflow: hidden;
}

.shot__screen.is-clickable { cursor: zoom-in; }

.shot__zoom {
  flex: none;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 22px;
  padding: 0 9px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--paper-1);
  color: var(--ink);
  font-family: var(--font-body);
  font-size: 10.5px;
  font-weight: 800;
  line-height: 1;
  box-shadow: 1.5px 1.5px 0 var(--ink);
  cursor: zoom-in;
  transition: transform 0.14s var(--ease-out), box-shadow 0.14s var(--ease-out);
}

.shot__zoom:hover {
  transform: translate(-1px, -1px);
  box-shadow: 2.5px 2.5px 0 var(--ink);
}

.shot__zoom:active {
  transform: translate(1px, 1px);
  box-shadow: 0.5px 0.5px 0 var(--ink);
}

.shot__zoom i { font-size: 9px; }

.shot__close {
  flex: none;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 24px;
  padding: 0 10px;
  border: 1.5px solid var(--ink);
  border-radius: 999px;
  background: var(--ink);
  color: var(--paper-1);
  font-family: var(--font-body);
  font-size: 11px;
  font-weight: 800;
  cursor: pointer;
}

.shot.is-zoomed {
  position: fixed;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  width: min(1400px, calc(100vw - 32px));
  max-height: calc(100vh - 32px);
  z-index: 430;
  margin: 0;
  overflow: auto;
  background: var(--paper-1);
  box-shadow: 10px 10px 0 var(--ink);
  animation: shot-pop 0.24s var(--ease-out);
}

.shot.is-zoomed .shot__chrome {
  position: sticky;
  top: 0;
  left: 0;
  z-index: 12;
}

.shot.is-zoomed .shot__screen {
  min-width: 740px;
  overflow: visible;
  cursor: default;
}

@keyframes shot-pop {
  from { opacity: 0; transform: translate(-50%, -47%) scale(0.985); }
  to { opacity: 1; transform: translate(-50%, -50%) scale(1); }
}

@media (max-width: 640px) {
  .shot { border-radius: 14px; box-shadow: 4px 4px 0 var(--ink); }
  .shot__chrome { gap: 7px; padding: 0 9px; }
  .shot__tag { display: none; }
  .shot__zoom { padding: 0 8px; }
  .shot.is-zoomed { width: calc(100vw - 16px); max-height: calc(100vh - 16px); box-shadow: 6px 6px 0 var(--ink); }
}

@media (prefers-reduced-motion: reduce) {
  .shot, .shot.is-zoomed { transition: none; animation: none; }
}
</style>