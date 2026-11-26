import assert from 'node:assert/strict'
import test from 'node:test'

import { escapeHtml, renderAnswerHtml } from '../src/utils/answerText.js'

test('作答先转义 HTML，再渲染图片嵌入、表格与换行', () => {
    // 模拟 useImageEmbed.processMarkdown 的最小行为
    const processMarkdown = text => text.replace(/!\[\[([^\]]+)\]\]/g, '<img src="$1">')
    const raw = '比较 <b>x</b> 与 $x$\n![[含氯物质转化图]]\n| 元素 | 值 |\n| --- | --- |\n| Cu | $745.5$ |'

    const html = renderAnswerHtml(raw, processMarkdown)

    assert.match(html, /&lt;b&gt;x&lt;\/b&gt;/)
    assert.doesNotMatch(html, /<b>x<\/b>/)
    assert.match(html, /<img src="含氯物质转化图">/)
    assert.match(html, /<table><tr><th>元素<\/th><th>值<\/th><\/tr>/)
    assert.match(html, /<br>/)
    assert.match(html, /\$745\.5\$/)
})

test('空作答渲染为空串，避免模板输出 undefined', () => {
    const processMarkdown = text => text
    assert.equal(renderAnswerHtml(null, processMarkdown), '')
    assert.equal(renderAnswerHtml(undefined, processMarkdown), '')
})

test('escapeHtml 覆盖引号与单引号', () => {
    assert.equal(escapeHtml(`"' & <>`), '&quot;&#39; &amp; &lt;&gt;')
})
