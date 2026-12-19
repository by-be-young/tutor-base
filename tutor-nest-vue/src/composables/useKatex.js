// 公式资源与页面同源，普通讲义无需等待数学排版脚本。
// 预处理文本节点
function preprocessTextNodes(root) {
    const walker = document.createTreeWalker(
        root,
        NodeFilter.SHOW_TEXT,
        {
            acceptNode: function (node) {
                let parent = node.parentElement
                while (parent && parent !== root) {
                    const tag = parent.tagName.toLowerCase()
                    if (
                        ['code', 'pre', 'script', 'style', 'textarea'].includes(tag) ||
                        parent.classList.contains('katex')
                    ) {
                        return NodeFilter.FILTER_REJECT
                    }
                    parent = parent.parentElement
                }
                return NodeFilter.FILTER_ACCEPT
            }
        }
    )

    let node
    while ((node = walker.nextNode())) {
        node.textContent = node.textContent.replace(/\\cdotp/g, '\\cdot')
    }
}

export function useKatex() {
    async function renderMath(container) {
        if (!container || !['$', '\\(', '\\['].some(mark => container.textContent.includes(mark))) return
        try {
            const [{ default: renderMathInElement }] = await Promise.all([
                import('katex/contrib/auto-render'),
                import('katex/dist/katex.min.css')
            ])
            preprocessTextNodes(container)
            renderMathInElement(container, {
                delimiters: [
                    { left: '$$', right: '$$', display: true },
                    { left: '$', right: '$', display: false },
                    { left: '\\(', right: '\\)', display: false },
                    { left: '\\[', right: '\\]', display: true }
                ],
                throwOnError: false,
                ignoredClasses: ['question-slot', 'katex', 'katex-display'],
                strict: false
            })
        } catch (error) {
            // 保留原文和已挂载的作答控件，公式加载异常不阻止继续学习。
            console.error('KaTeX 渲染失败:', error)
        }
    }

    return { renderMath }
}
