// 分页只改变屏幕可见性。保留原始题卡、输入、批阅状态及导出时的完整题干。
function createPager(unit, count, step) {
    const nav = document.createElement('div')
    nav.className = unit === '章' ? 'chapter-pager' : 'question-pager'
    const counter = document.createElement('span')
    counter.setAttribute('aria-live', 'polite')
    function button(direction) {
        const el = document.createElement('button')
        el.type = 'button'
        const label = (direction < 0 ? '上一' : '下一') + unit
        const arrow = direction < 0 ? '←' : '→'
        el.setAttribute('aria-label', label)
        el.title = unit === '题' ? label + '（' + arrow + '）' : label
        el.textContent = unit === '章' ? arrow : direction < 0 ? '← 上一题' : '下一题 →'
        el.addEventListener('click', () => step(direction))
        return el
    }
    const prev = button(-1)
    const next = button(1)
    nav.append(prev, counter, next)
    return {
        nav,
        update(index) {
            prev.disabled = index === 0
            next.disabled = index === count - 1
            const total = String(count).padStart(2, '0')
            counter.textContent = unit === '题'
                ? '本章 ' + (index + 1) + ' / ' + count
                : String(index + 1).padStart(2, '0') + ' / ' + total
        }
    }
}

function onSwipe(pane, step) {
    let start
    pane.addEventListener('touchstart', event => {
        const target = event.target
        const scroller = target.closest('.reader-table, .katex-display, pre')
        const ignore = target.closest('textarea, input, select, button, a') ||
            (scroller && scroller.scrollWidth > scroller.clientWidth)
        start = !ignore && event.touches.length === 1 ? event.touches[0] : null
    }, { passive: true })
    pane.addEventListener('touchcancel', () => { start = null })
    pane.addEventListener('touchend', event => {
        if (!start) return
        const end = event.changedTouches[0]
        const dx = end.clientX - start.clientX
        const dy = end.clientY - start.clientY
        start = null
        if (Math.abs(dx) >= 48 && Math.abs(dx) > Math.abs(dy) * 1.6) step(dx < 0 ? 1 : -1)
    }, { passive: true })
}

// 对公共题干和各小问分别记录所属范围。段落之间的选项、图表继承前面的题号。
function indexParts(container, ids, parts) {
    let range
    for (const node of container.children) {
        if (node.matches('.question-group, blockquote') && node.querySelector('.stem-label, .question-card')) {
            indexParts(node, ids, parts)
            range = null
            continue
        }
        const label = node.querySelector('.stem-label')
        if (label) {
            const from = Number(label.dataset.stemId)
            const to = Number(label.dataset.stemEnd)
            range = new Set(ids.filter(id => Number(id) >= from && Number(id) <= to))
        }
        if (node.matches('.question-card')) range = new Set([node.dataset.questionId])
        if (range?.size) parts.push({ node, range })
    }
}

function indexBlocks(section, ids) {
    const parts = []
    for (const block of section.querySelectorAll('.reader-block')) {
        const start = parts.length
        indexParts(block, ids, parts)
        const children = parts.slice(start)
        if (children.length) {
            parts.push({ node: block, range: new Set(children.flatMap(part => [...part.range])) })
        }
    }
    if (section.classList.contains('answer-area')) {
        // 答题区式布局的题干块随正文连续展示，这里记录题号范围供仅答题区视图复用当前题干与选项。
        for (const block of section.querySelectorAll(':scope > .detail-main-column > .stem-block')) {
            const start = parts.length
            indexParts(block, ids, parts)
            const children = parts.slice(start)
            if (!children.length) continue
            for (const part of children) part.node.classList.add('stem-child')
            parts.push({ node: block, range: new Set(children.flatMap(part => [...part.range])) })
        }
    }
    return parts
}

// 同一篇的章节共用分栏比例。只在拖动手柄上接管指针，不阻止两栏原生滚动。
function createDivider(chapter, resize) {
    const handle = document.createElement('div')
    handle.className = 'pane-divider'
    handle.tabIndex = 0
    handle.setAttribute('role', 'separator')
    handle.setAttribute('aria-orientation', 'horizontal')
    handle.setAttribute('aria-label', '调整正文和题目高度')
    handle.setAttribute('aria-valuemin', '20')
    handle.setAttribute('aria-valuemax', '80')
    handle.title = '上下拖动调整高度，双击还原'
    let origin
    handle.addEventListener('pointerdown', event => {
        if (!event.isPrimary || event.button !== 0) return
        const height = chapter.main.clientHeight + chapter.side.clientHeight
        origin = { y: event.clientY, top: chapter.main.clientHeight, height }
        handle.setPointerCapture(event.pointerId)
    })
    handle.addEventListener('pointermove', event => {
        if (!origin || !handle.hasPointerCapture(event.pointerId)) return
        resize((origin.top + event.clientY - origin.y) * 100 / origin.height)
    })
    handle.addEventListener('lostpointercapture', () => { origin = null })
    handle.addEventListener('dblclick', () => resize(DEFAULT_SPLIT))
    handle.addEventListener('keydown', event => {
        const ratio = Number(handle.getAttribute('aria-valuenow'))
        const sizes = { ArrowUp: ratio - 5, ArrowDown: ratio + 5, Home: 20, End: 80, Enter: DEFAULT_SPLIT }
        if (!Object.hasOwn(sizes, event.key)) return
        event.preventDefault()
        resize(sizes[event.key])
    })
    chapter.side.before(handle)
    return handle
}

const DEFAULT_SPLIT = 47

export function setupReaderPaging(root, onChange) {
    const mobile = window.matchMedia('(max-width: 768px)')
    const chapters = Array.from(root.querySelectorAll('.detail-section-two-column'), section => ({
        section,
        heading: section.previousElementSibling,
        main: section.querySelector('.detail-main-column'),
        side: section.querySelector('.detail-sidebar-column'),
        cards: [...section.querySelectorAll('.detail-sidebar-column .question-card')],
        answerArea: section.classList.contains('answer-area'),
        index: 0
    })).filter(chapter => chapter.cards.length)
    if (!chapters.length) return null

    function resize(percent) {
        const ratio = Math.max(20, Math.min(80, Math.round(percent)))
        root.style.setProperty('--pane-rows', ratio + 'fr 16px ' + (100 - ratio) + 'fr')
        for (const chapter of chapters) chapter.divider.setAttribute('aria-valuenow', String(ratio))
    }

    let current
    const splitOnly = chapters.length === root.querySelectorAll('h1').length &&
        !root.querySelector(':scope > .reader-block')
    function activate(chapter) {
        if (!chapter || current === chapter) return
        current = chapter
        for (const item of chapters) {
            const inactive = item !== current
            item.section.classList.toggle('other-chapter', inactive)
            item.header.classList.toggle('other-chapter', inactive)
        }
        onChange()
    }

    function select(chapter, index) {
        const { cards, parts, side, main, pager } = chapter
        if (!cards[index]) return
        if (current) activate(chapter)
        chapter.index = index
        const id = cards[index].dataset.questionId
        for (const { node, range } of parts) {
            node.classList.toggle('other-question', !range.has(id))
        }
        pager?.update(index)
        side.scrollTop = 0
        if (!chapter.answerArea && main.querySelector('.stem-label')) main.scrollTop = 0
        onChange()
    }

    chapters.forEach((chapter, i) => {
        const { section, heading, main, side, cards } = chapter
        section.classList.add('paged-section')
        if (splitOnly) section.classList.add('split-only')
        main.addEventListener('scroll', onChange, { passive: true })
        chapter.divider = createDivider(chapter, resize)
        // 章标题与翻章器包成同一行，移动端作为一张章头卡片展示。
        const header = document.createElement('div')
        header.className = 'paged-heading-row'
        heading.before(header)
        header.append(heading)
        heading.classList.add('paged-heading')
        heading.dataset.chapter = String(i + 1).padStart(2, '0')
        chapter.header = header
        chapter.parts = indexBlocks(section, cards.map(card => card.dataset.questionId))
        if (chapters.length > 1) {
            const step = direction => activate(chapters[i + direction])
            const { nav, update } = createPager('章', chapters.length, step)
            chapter.nav = nav
            update(i)
            header.append(nav)
            onSwipe(main, direction => { if (mobile.matches) step(direction) })
        }
        if (cards.length > 1) {
            const step = direction => select(chapter, chapter.index + direction)
            chapter.pager = createPager('题', cards.length, step)
            side.prepend(chapter.pager.nav)
            onSwipe(side, direction => { if (mobile.matches) step(direction) })
        }
        select(chapter, 0)
    })
    resize(DEFAULT_SPLIT)
    activate(chapters[0])

    return {
        mobileProgress() {
            if (!splitOnly || !mobile.matches) return null
            const { heading, main } = current
            const range = main.scrollHeight - main.clientHeight
            const read = range > 0 ? Math.min(1, Math.max(0, main.scrollTop / range)) : 1
            const top = main.getBoundingClientRect().top
            const active = [...main.querySelectorAll('h2')].filter(h =>
                h.getClientRects().length && h.getBoundingClientRect().top <= top + 36).at(-1)
            return {
                heading: active?.id || heading.id,
                progress: (chapters.indexOf(current) + read) / chapters.length * 100
            }
        },
        reveal(node) {
            const chapter = chapters.find(item => item.heading === node || item.section.contains(node))
            if (!chapter) return
            activate(chapter)
            const index = chapter.cards.indexOf(node)
            if (index >= 0) select(chapter, index)
        },
        keydown(event, top) {
            if (mobile.matches || !['ArrowLeft', 'ArrowRight'].includes(event.key) ||
                event.altKey || event.metaKey || event.ctrlKey || event.shiftKey || event.isComposing ||
                event.defaultPrevented || event.target.isContentEditable ||
                event.target.closest('textarea, input, select, .reader-table, pre, [role="slider"]')) return
            const middle = (top + window.innerHeight) / 2
            const visible = chapters.filter(({ side }) => {
                const rect = side.getBoundingClientRect()
                return rect.bottom > top && rect.top < window.innerHeight
            })
            const chapter = visible.find(item => item.section.contains(event.target)) ||
                visible.find(item => item.section.getBoundingClientRect().bottom >= middle) || visible.at(-1)
            if (!chapter?.pager) return
            event.preventDefault()
            select(chapter, chapter.index + (event.key === 'ArrowRight' ? 1 : -1))
        }
    }
}
