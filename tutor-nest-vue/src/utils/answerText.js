// src/utils/answerText.js
// 作答/参考答案的展示渲染：先转义用户输入，再复用题干同一套图片、表格与公式渲染。
// 顺序很关键：必须先转义，避免错题笔记里的 HTML 被当成标记执行。
import { renderMarkdownTable } from './questionText.js'

export function escapeHtml(text) {
    return String(text ?? '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;')
}

/**
 * 富文本作答渲染。
 * @param {string} text 原始文本（用户作答 / 教师参考答案）
 * @param {(markdown: string) => string} processMarkdown 图片嵌入解析函数
 */
export function renderAnswerHtml(text, processMarkdown) {
    return processMarkdown(renderMarkdownTable(escapeHtml(text))).replace(/\n/g, '<br>')
}
