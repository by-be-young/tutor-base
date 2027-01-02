<template>
    <dialog ref="panel" class="reader-nav" :aria-label="showingAnswers ? '答题卡' : '课件目录'"
        @click.self="close">
        <nav v-if="!showingAnswers" class="index-card" aria-label="课件目录">
            <div class="index-title">
                <i class="fas fa-list-ul"></i>
                <h2>课件目录</h2>
                <span class="reading-percent">已读 {{ progress }}%</span>
                <button aria-label="关闭目录" @click="close"><i class="fas fa-xmark"></i></button>
            </div>
            <div class="index-track"><div :style="{ width: progress + '%' }"></div></div>
            <div class="index-list" ref="list">
                <div v-for="(chapter, i) in chapters" :key="chapter.id">
                    <button class="chapter" :aria-current="chapter.id === active ? 'location' : null"
                        @click="jump('heading', chapter.id)">
                        <span class="chapter-no">{{ String(i + 1).padStart(2, '0') }}</span>
                        <span>{{ chapter.text }}</span>
                    </button>
                    <button v-for="section in chapter.children" :key="section.id" class="subheading"
                        :aria-current="section.id === active ? 'location' : null"
                        @click="jump('heading', section.id)">{{ section.text }}</button>
                </div>
            </div>
        </nav>

        <section v-if="showingAnswers" class="index-card answers">
            <div class="index-title">
                <i class="fas fa-table-cells"></i>
                <h2>答题卡</h2>
                <span class="count">已提交 {{ submitted }}/{{ answers.length }}</span>
                <button aria-label="关闭答题卡" @click="close"><i class="fas fa-xmark"></i></button>
            </div>
            <div class="answer-grid">
                <button v-for="q in answers" :key="q.questionId" :class="'state-' + q.status"
                    :title="'第 ' + q.index + ' 题 · ' + q.statusLabel"
                    :aria-label="'第' + q.index + '题，' + q.statusLabel"
                    @click="jump('question', q.questionId)">{{ q.index }}</button>
            </div>
            <div class="legend">
                <span v-for="(label, state) in labels" :key="state">
                    <i :class="'state-' + state"></i>{{ label }}
                </span>
            </div>
            <button class="submit" :disabled="busy" @click="close(); $emit('submit')">
                <i class="fas" :class="busy ? 'fa-spinner fa-spin' : 'fa-paper-plane'"></i>
                {{ busy ? '提交中' : '提交答案' }}
            </button>
        </section>
    </dialog>
</template>

<script setup>
import { ref, nextTick } from 'vue'

defineProps({
    chapters: Array,
    active: String,
    progress: Number,
    answers: Array,
    submitted: Number,
    busy: Boolean
})
const emit = defineEmits(['heading', 'question', 'submit'])
const labels = { unsubmitted: '未交', pending: '待批', correct: '正确', partial: '半对', wrong: '错误' }
const panel = ref(null)
const list = ref(null)
const showingAnswers = ref(false)

function revealActive() {
    const item = list.value?.querySelector('[aria-current]')
    if (!item) return
    const bounds = list.value.getBoundingClientRect()
    const rect = item.getBoundingClientRect()
    if (rect.top < bounds.top || rect.bottom > bounds.bottom) {
        list.value.scrollTop += rect.top - bounds.top - 8
    }
}

async function open(answers = false) {
    showingAnswers.value = answers
    await nextTick()
    panel.value.showModal()
    revealActive()
}

function close() {
    panel.value.close()
}

function jump(type, id) {
    close()
    emit(type, id)
}

defineExpose({ open })
</script>

<style scoped>
dialog.reader-nav {
    border: 0;
    width: min(440px, calc(100% - 36px));
    max-width: none;
    max-height: 84dvh;
    margin: auto;
    overflow: visible;
    background: transparent;
    color: var(--ink);
}

dialog::backdrop { background: rgb(28 26 20 / 48%); }
:global(html:has(dialog.reader-nav[open])) { overflow: hidden; }

.index-card {
    display: flex;
    flex-direction: column;
    min-height: 0;
    padding: 20px;
    background: var(--paper-1);
    border: 1px solid var(--line-strong);
    border-radius: 20px;
    box-shadow: 0 16px 48px rgb(28 26 20 / 20%);
}

dialog .index-card { max-height: 84dvh; }

.index-title {
    display: flex;
    align-items: center;
    gap: 9px;
    font-weight: 700;
    font-size: 13px;
}

.index-title > i { color: var(--cobalt); font-size: 18px; }
.answers .index-title > i { color: var(--vermilion); }
.index-title h2 { font-size: 19px; margin-right: auto; }
.index-title button { width: 34px; height: 34px; font-size: 18px; }
.reading-percent { color: var(--cobalt); font-variant-numeric: tabular-nums; }
.count { color: var(--text-2); }

.index-track {
    margin: 15px 0;
    height: 7px;
    flex: none;
    background: var(--paper-2);
    border-radius: 8px;
    overflow: hidden;
}

.index-track div { height: 100%; background: var(--cobalt); }
.index-list, .answer-grid {
    overflow-y: auto;
    overflow-wrap: anywhere;
    padding: 3px;
    margin: -3px;
}

.index-list button {
    width: 100%;
    text-align: left;
    border-radius: 8px;
    font-size: 14px;
    line-height: 1.5;
}

.chapter {
    display: flex;
    gap: 12px;
    align-items: baseline;
    padding: 11px 12px;
    font-weight: 750;
}

.chapter-no { flex: none; font: 700 13px var(--font-mono); color: var(--text-3); }
.index-list .subheading {
    padding: 8px 8px 8px 40px;
    position: relative;
    font-size: 13px;
    color: var(--text-2);
}

.subheading::before {
    content: '';
    position: absolute;
    left: 19px;
    top: 14px;
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: currentColor;
    opacity: .5;
}

.index-list button:hover { background: var(--paper-0); }
.index-list [aria-current], .index-list [aria-current]:hover {
    background: var(--cobalt);
    color: var(--paper-1);
}
[aria-current] .chapter-no { color: inherit; }

.answer-grid {
    display: grid;
    grid-template-columns: repeat(5, minmax(0, 1fr));
    gap: 8px;
    margin-top: 12px;
    scroll-snap-type: y proximity;
}
.answer-grid button {
    scroll-snap-align: start;
    height: 42px;
    border: 1.5px solid var(--ink);
    border-radius: 7px;
    font: 700 14px var(--font-mono);
}
.answer-grid button:hover { box-shadow: 2px 2px var(--ink); transform: translate(-1px,-1px); }

.state-unsubmitted { background: var(--paper-1); }
.state-reviewed { background: var(--paper-2); }
.state-pending { background: var(--butter); }
.state-correct { background: var(--lime); }
.state-partial { background: var(--sky); }
.state-wrong { background: var(--coral); }
.legend, .legend span { display: flex; align-items: center; gap: 4px; }
.legend {
    flex-wrap: wrap;
    justify-content: space-between;
    margin: 16px 0;
    color: var(--text-2);
    font-size: 12px;
}
.legend i { width: 10px; height: 10px; border-radius: 3px; border: 1px solid var(--ink); }
.submit {
    background: var(--vermilion);
    color: var(--paper-1);
    min-height: 45px;
    border-radius: 10px;
    font-weight: 800;
    font-size: 16px;
}
.submit i { margin-right: 6px; }
.submit:hover { transform: translateY(-1px); }
.submit:active { transform: translate(1px,2px); box-shadow: 1px 1px var(--ink); }

@media (max-height: 700px) {
    .index-card { padding: 12px 16px; }
    .legend { margin: 8px 0; }
}
</style>
