// 在已经渲染好的 Markdown 上按内容划分卡片。移动原始节点，保留公式、输入和事件。
// 双栏讲义的题干与答题区各自成卡，不跨栏搬运题目；答题区式布局（题干在正文、答题卡在侧栏）的正文保持连续排版，不逐题拆卡。
export function arrangeReaderCards(root) {
    const columns = root.querySelectorAll('.detail-main-column, .detail-sidebar-column')
    for (const column of columns) {
        if (column.matches('.detail-main-column') && isAnswerArea(column.parentElement)) {
            column.parentElement.classList.add('answer-area')
            arrangeStemBlocks(column)
        } else {
            arrangeBlocks(column)
        }
    }
    arrangeBlocks(root)
}

// 答题区式布局：题干嵌在正文里，答题卡在侧栏。正文保持连续排版，不逐题拆成卡片。
function isAnswerArea(section) {
    if (!section?.matches('.detail-section-two-column')) return false
    const main = section.querySelector(':scope > .detail-main-column')
    const side = section.querySelector(':scope > .detail-sidebar-column')
    return Boolean(main?.querySelector('.stem-label') && side?.querySelector('.question-card') &&
        !side.querySelector('.stem-label'))
}

// 把同一题的题干、选项和材料包成不改变正文排版的题干块，供答题区视图定位和复用。
function arrangeStemBlocks(container) {
    let block = null
    for (const node of Array.from(container.childNodes)) {
        if (node.nodeType === Node.COMMENT_NODE || (node.nodeType === Node.TEXT_NODE && !node.textContent.trim())) continue
        if (node.matches?.('p:empty')) {
            node.remove()
            continue
        }
        if (node.matches?.('.question-group')) {
            block = null
            node.classList.add('stem-block')
            continue
        }
        if (node.matches?.('h1, h2, h3, h4, hr, .question-card, blockquote')) {
            block = null
            continue
        }

        const stem = node.matches?.('p') && node.querySelector(':scope > .stem-label:first-child')
        if (stem) {
            block = document.createElement('div')
            block.className = 'stem-block'
            node.before(block)
        }
        if (block) block.append(node)
    }
}

function arrangeBlocks(container) {
    let block = null
    let stemId = null
    for (const node of Array.from(container.childNodes)) {
        if (node.nodeType === Node.COMMENT_NODE || (node.nodeType === Node.TEXT_NODE && !node.textContent.trim())) continue
        if (node.matches?.('p:empty')) {
            node.remove()
            continue
        }
        if (node.matches?.('h1, .detail-section-two-column, hr')) {
            block = null
            continue
        }

        const isAnswer = node.matches?.('.question-card')
        const stem = node.matches?.('p') ? node.querySelector(':scope > .stem-label:first-child') : null
        const paired = isAnswer && block && stemId === node.dataset.questionId
        const quote = node.matches?.('blockquote') && node.querySelector('.question-card')
        const standalone = node.matches?.('.question-group') || quote
        // 如果小标题后直接跟题干，标题留在卡片外，不单独占一张卡。
        if (block?.childNodes.length === 1 && block.firstElementChild?.matches('h2') && (stem || standalone || isAnswer)) {
            block.replaceWith(block.firstElementChild)
            block = null
        }
        if (!block || node.matches?.('h2') || stem || standalone || (isAnswer && !paired)) {
            block = document.createElement('div')
            block.className = 'reader-block'
            stemId = stem?.dataset.stemId
            node.before(block)
        }
        block.append(node)
        if (paired) block.classList.add('paired-exercise')
        if (quote) {
            const labels = node.querySelectorAll('.stem-label')
            const answers = node.querySelectorAll('.question-card')
            if (labels.length === 1 && answers.length === 1 &&
                labels[0].dataset.stemId === answers[0].dataset.questionId) {
                labels[0].classList.add('repeated-label')
            }
        }
        if (isAnswer || standalone) block = null
    }
}
