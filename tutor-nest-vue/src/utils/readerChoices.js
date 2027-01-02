// 只检查公开题干里的选项标记。不要从参考答案推断题型。
const marker = /(?:^|[\s|])(?:[（(]([A-HＡ-Ｈ])[）)]|([A-HＡ-Ｈ])[.．、:：)）])/g
const alphabet = 'ABCDEFGH'

function collectOptions(paragraphs) {
    const options = []
    for (const p of paragraphs) {
        if (p.querySelector('a, button, input, .reader-option')) continue
        const walker = document.createTreeWalker(p, NodeFilter.SHOW_TEXT)
        for (let text = walker.nextNode(); text; text = walker.nextNode()) {
            if (text.parentElement.closest('.katex, .stem-label, code')) continue
            for (const match of text.data.matchAll(marker)) {
                const letter = (match[1] || match[2]).normalize('NFKC')
                if (letter !== alphabet[options.length]) continue
                const offset = match.index + match[0].length - match[0].trimStart().length
                options.push({ p, text, offset, letter })
            }
        }
    }
    return options
}

// 倒序拆开同行选项，原样移动选项内的公式、图片、强调等节点。
function wrapOptions(options) {
    let next
    for (const option of [...options].reverse()) {
        const { p, text, offset } = option
        const range = document.createRange()
        let start = text
        while (offset === 0 && start.parentNode !== p && !start.previousSibling) start = start.parentNode
        if (start === text) range.setStart(text, offset)
        else range.setStartBefore(start)
        if (next?.p === p) range.setEndBefore(next.el)
        else range.setEnd(p, p.childNodes.length)
        const el = document.createElement('span')
        el.className = 'reader-option'
        el.setAttribute('role', 'button')
        el.append(range.extractContents())
        range.insertNode(el)
        option.el = el
        next = option
    }
}

function enableSelection(options, heading, field, stem, locked) {
    // 选择题只保留只读的作答摘要，提交和收录错题都读取同一份值。
    const output = document.createElement('output')
    output.className = 'choice-value'
    output.value = field.value
    output.setAttribute('aria-label', field.getAttribute('aria-label') || '学生作答')
    field.replaceWith(output)
    const letters = options.map(option => option.letter)
    let multiple = /多选|多项选择|不定项|可选多项|select all|choose (?:two|three|all)/i.test(stem)
    const toggle = document.createElement('button')
    toggle.type = 'button'
    toggle.textContent = '多选'
    toggle.className = 'choice-multiple'
    toggle.title = '切换单选或多选'
    if (heading) heading.firstElementChild.after(toggle)
    else options[0].p.prepend(toggle)

    function selection() {
        const value = output.value.normalize('NFKC').toUpperCase().replace(/[\s,、]+/g, '')
        return [...value].every(c => letters.includes(c)) ? new Set(value) : new Set()
    }
    function sync(readOnly = locked) {
        locked = readOnly
        const selected = selection()
        if (selected.size > 1) multiple = true
        toggle.hidden = locked
        toggle.setAttribute('aria-pressed', String(multiple))
        for (const { el, letter } of options) {
            el.setAttribute('aria-pressed', String(selected.has(letter)))
            el.setAttribute('aria-disabled', String(locked))
            el.tabIndex = locked ? -1 : 0
        }
    }
    function choose(letter) {
        if (locked) return
        const selected = selection()
        if (selected.has(letter)) selected.delete(letter)
        else {
            if (!multiple) selected.clear()
            selected.add(letter)
        }
        output.value = letters.filter(c => selected.has(c)).join('')
        sync()
    }
    toggle.addEventListener('click', () => {
        multiple = !multiple
        toggle.setAttribute('aria-pressed', String(multiple))
    })
    for (const { letter, el } of options) {
        el.addEventListener('click', () => choose(letter))
        el.addEventListener('keydown', event => {
            if (event.key !== 'Enter' && event.key !== ' ') return
            event.preventDefault()
            choose(letter)
        })
    }
    sync()
    return { sync, output }
}

function placeHeading(node, label) {
    if (!label) return node.head
    const split = label.closest('.detail-main-column') && node.wrapper.closest('.detail-sidebar-column')
    const heading = split ? document.createElement('span') : node.head
    heading.className = 'study-heading'
    label.classList.remove('repeated-label')
    label.replaceWith(heading)
    if (split) {
        node.stemHead = heading
        heading.append(label)
        if (node.wrongBtn) heading.append(node.wrongBtn)
    } else {
        heading.firstElementChild.replaceWith(label)
    }
    return heading
}

export function prepareReaderQuestions(root, slots, stems) {
    const labels = new Map()
    for (const label of root.querySelectorAll('.stem-label')) {
        if (label.dataset.stemId === label.dataset.stemEnd) labels.set(label.dataset.stemId, label)
    }
    for (const [id, node] of slots) {
        if (node.mode === 'answer') continue
        const label = labels.get(id)
        const paragraphs = []
        if (label) {
            for (let p = label.closest('p, li'); p; p = p.nextElementSibling) {
                if (p.matches('.question-card') || (!p.contains(label) && p.querySelector('.stem-label'))) break
                if (p.matches('p, li')) paragraphs.push(p)
            }
        } else {
            // 旧课件没有题干标记时，仅在与输入框紧邻的题目里查找。
            const previous = node.wrapper.closest('.reader-block')?.previousElementSibling
            if (!previous?.matches('.reader-block') || previous.querySelector('.question-card, .stem-label')) continue
            paragraphs.push(...previous.querySelectorAll('p, li'))
        }
        const options = collectOptions(paragraphs)
        const heading = node.mode === 'study' ? placeHeading(node, label) : null
        if (options.length < 2) continue
        wrapOptions(options)
        if (label?.closest('.detail-main-column') && node.wrapper.closest('.detail-sidebar-column')) {
            const block = label.closest('.stem-block') || label.closest('.reader-block')
            block?.classList.add('split-choice')
        }
        const field = node.field || node.answerBox
        node.choices = enableSelection(options, heading, field, stems.get(id), field.readOnly)
        if (node.mode === 'study') node.field = node.choices.output
        else node.answerBox = node.choices.output
    }
}
