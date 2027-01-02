<template>
    <div class="reference-controls" role="group" aria-label="全篇参考答案">
        <span>参考答案</span>
        <button type="button" @click="$emit('change', true)">全部展开</button>
        <button type="button" @click="$emit('change', false)">全部收起</button>
    </div>
</template>

<script setup>
defineEmits(['change'])
</script>

<style scoped>
.reference-controls {
    display: flex;
    align-items: center;
    gap: 4px;
    font-size: 13px;
    font-weight: 650;
}
.reference-controls span { margin-right: 6px; }
.reference-controls button {
    min-height: 36px;
    border-radius: 9px;
    padding-inline: 10px;
    background: var(--ink-1);
}
.reference-controls button:hover { color: var(--cobalt); background: var(--paper-2); }
@media print {
    .reference-controls { display: none; }
}
</style>
