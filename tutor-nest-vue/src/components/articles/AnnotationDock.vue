<!-- src/components/articles/AnnotationDock.vue -->
<template>
    <div class="annotation-dock" role="toolbar" aria-label="触控笔批注" data-annotation-ui>
        <span class="annotation-dock__title" aria-hidden="true">
            <i class="fas fa-signature"></i>
            <span>批注</span>
        </span>
        <span class="annotation-dock__divider annotation-dock__divider--title" aria-hidden="true"></span>

        <div class="annotation-dock__pens" role="group" aria-label="选择画笔">
            <button type="button" class="annotation-dock__pen" :class="{ 'is-active': mode === PEN_MODE_EPHEMERAL }"
                :aria-pressed="mode === PEN_MODE_EPHEMERAL" title="临时笔：写完约 3 秒后自动淡出"
                @click="$emit('select-mode', PEN_MODE_EPHEMERAL)">
                <i class="fas fa-pen" aria-hidden="true"></i>
                <span>临时笔</span>
            </button>
            <button type="button" class="annotation-dock__pen" :class="{ 'is-active': mode === PEN_MODE_PERSISTENT }"
                :aria-pressed="mode === PEN_MODE_PERSISTENT"
                title="常驻笔：写完保留，可撤销或一键清空；关闭页面后消失"
                @click="$emit('select-mode', PEN_MODE_PERSISTENT)">
                <i class="fas fa-pen-nib" aria-hidden="true"></i>
                <span>常驻笔</span>
            </button>
        </div>

        <span class="annotation-dock__divider annotation-dock__divider--actions" aria-hidden="true"></span>

        <button type="button" class="annotation-dock__action" :disabled="!canUndo" title="撤销上一笔常驻批注"
            aria-label="撤销上一笔常驻批注" @click="$emit('undo')">
            <i class="fas fa-rotate-left" aria-hidden="true"></i>
            <span>撤销</span>
        </button>
        <button type="button" class="annotation-dock__action annotation-dock__action--clear" :disabled="!canClear"
            title="清空全部批注" aria-label="清空全部批注" @click="$emit('clear')">
            <i class="fas fa-trash-can" aria-hidden="true"></i>
            <span>清空</span>
        </button>
    </div>
</template>

<script setup>
import { PEN_MODE_EPHEMERAL, PEN_MODE_PERSISTENT } from '@/composables/useDrawing'

defineProps({
    mode: {
        type: String,
        default: PEN_MODE_EPHEMERAL
    },
    canUndo: {
        type: Boolean,
        default: false
    },
    canClear: {
        type: Boolean,
        default: false
    }
})

defineEmits(['select-mode', 'undo', 'clear'])
</script>

<style scoped>
.annotation-dock {
    position: fixed;
    left: 24px;
    bottom: calc(24px + env(safe-area-inset-bottom));
    z-index: 996;
    display: flex;
    align-items: center;
    gap: 4px;
    max-width: calc(100vw - 48px);
    padding: 6px 8px;
    border: 1.5px solid var(--ink);
    border-radius: var(--r-full);
    background: var(--paper-1);
    color: var(--ink);
    box-shadow: 4px 4px 0 var(--ink);
    user-select: none;
    touch-action: manipulation;
}

.annotation-dock__title {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    padding: 0 6px 0 4px;
    color: var(--text-2);
    font-size: 0.78rem;
    font-weight: 800;
    letter-spacing: 0.04em;
    white-space: nowrap;
}

.annotation-dock__title i {
    color: var(--vermilion);
    font-size: 0.82rem;
}

.annotation-dock__divider {
    flex-shrink: 0;
    width: 2px;
    height: 22px;
    margin: 0 4px;
    background: var(--ink);
    opacity: 0.25;
}

.annotation-dock__pens {
    display: inline-flex;
    align-items: center;
    gap: 2px;
    padding: 3px;
    border: 1.5px solid var(--ink);
    border-radius: var(--r-full);
    background: var(--paper-2);
}

.annotation-dock__pen {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 5px;
    height: 30px;
    padding: 0 11px;
    border-radius: var(--r-full);
    color: var(--text-2);
    font-size: 0.78rem;
    font-weight: 700;
    white-space: nowrap;
    transition: color var(--dur-fast), background var(--dur-fast);
}

.annotation-dock__pen i {
    font-size: 0.78rem;
}

.annotation-dock__pen:hover {
    color: var(--ink);
}

.annotation-dock__pen.is-active {
    color: var(--paper-1);
    background: var(--ink);
}

.annotation-dock__action {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 5px;
    height: 36px;
    padding: 0 11px;
    border: 1.5px solid transparent;
    border-radius: var(--r-full);
    color: var(--text-2);
    font-size: 0.78rem;
    font-weight: 700;
    white-space: nowrap;
    transition: color var(--dur-fast), background var(--dur-fast), border-color var(--dur-fast),
        transform var(--dur-fast) var(--ease-out);
}

.annotation-dock__action i {
    font-size: 0.82rem;
}

.annotation-dock__action--clear i {
    color: var(--vermilion);
}

.annotation-dock__action:hover:not(:disabled) {
    color: var(--ink);
    background: var(--paper-2);
    border-color: var(--ink);
}

.annotation-dock__action:active:not(:disabled) {
    transform: translate(1px, 1px);
}

.annotation-dock__action:disabled {
    opacity: 0.36;
    cursor: not-allowed;
}

@media (max-width: 760px) {
    .annotation-dock {
        left: 10px;
        right: 10px;
        bottom: calc(12px + env(safe-area-inset-bottom));
        justify-content: space-between;
        gap: 2px;
        max-width: none;
        padding: 5px 6px;
        box-shadow: 3px 3px 0 var(--ink);
    }

    .annotation-dock__title,
    .annotation-dock__divider {
        display: none;
    }

    .annotation-dock__pens {
        flex: 1 1 auto;
        justify-content: space-between;
        min-width: 0;
    }

    .annotation-dock__pen {
        flex: 1 1 0;
        padding: 0 8px;
        font-size: 0.74rem;
    }

    .annotation-dock__action {
        flex-shrink: 0;
        padding: 0 8px;
        font-size: 0.74rem;
    }
}

@media print {
    .annotation-dock {
        display: none !important;
    }
}
</style>