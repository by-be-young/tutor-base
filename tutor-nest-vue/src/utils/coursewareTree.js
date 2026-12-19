// src/utils/coursewareTree.js
// 「我的课件」目录：把课件清单按 logicalPath（`高中英语/口语/口语训练-1.md`）
// 还原成多级文件夹树，交给站内同一套 FolderNode/FileNode 渲染。
// 纯函数，方便单测；不读接口、不碰路由。

const FILE_SUFFIX = /\.(md|markdown)$/i

/** 一篇课件在目录里显示的状态文案与配色。 */
export function articleStatus(article) {
  const item = article || {}
  if (item.contentMissing) return { label: '正文缺失 · 需重新发布', tone: 'missing' }
  if (!item.published) return { label: '草稿 · 未发布', tone: 'draft' }
  return item.hasDraft
    ? { label: '已发布 · 有草稿', tone: 'draft' }
    : { label: '已发布', tone: 'live' }
}

/** logicalPath → 目录段（去掉 `.md`，统一分隔符）。 */
export function pathSegments(article) {
  const raw = String(article?.logicalPath || '').replace(/\\/g, '/').trim()
  if (!raw) return []
  const segments = raw.split('/').filter(Boolean)
  const last = segments.length - 1
  segments[last] = segments[last].replace(FILE_SUFFIX, '')
  return segments.filter(Boolean)
}

function folder(key, name, path) {
  return { key, name, isFile: false, path: path || name, children: [] }
}

function sortChildren(node) {
  if (!node.children?.length) return node
  node.children.sort((left, right) => {
    if (left.isFile !== right.isFile) return left.isFile ? 1 : -1
    return String(left.name).localeCompare(String(right.name), 'zh-Hans-CN')
  })
  node.children.filter(child => !child.isFile).forEach(sortChildren)
  return node
}

/**
 * 科目目录树。
 *
 * @param {string} subjectName 科目名（树的根）
 * @param {Array<object>} articles 该科目的课件清单条目
 * @param {Array<string>} registeredFolders 已登记的空目录路径（`学科/子目录`），
 *   让「新建了目录但还没放课件」的层级也出现在树里
 * @returns {{ name: string, isFile: false, children: Array<object> }}
 */
export function buildCoursewareTree(subjectName, articles = [], registeredFolders = []) {
  const rootName = subjectName || '未归类'
  const root = folder('', rootName)
  const folders = new Map([['', root]])

  const ensureFolder = (parentKey, name) => {
    const key = parentKey ? `${parentKey}/${name}` : name
    let node = folders.get(key)
    if (!node) {
      // path 是「学科/子目录…」的落点，新建课件时据此拼出 logicalPath
      const parentPath = folders.get(parentKey).path
      node = folder(key, name, `${parentPath}/${name}`)
      folders.set(key, node)
      folders.get(parentKey).children.push(node)
    }
    return node
  }

  const ensureFolderPath = rawPath => {
    let segments = String(rawPath || '').replace(/\\/g, '/').split('/').filter(Boolean)
    // 第一段是科目名时去掉，避免多出一层「高中英语/高中英语」
    if (segments[0] === rootName) segments = segments.slice(1)
    let parent = root
    for (const name of segments) parent = ensureFolder(parent.key, name)
  }

  for (const path of registeredFolders) ensureFolderPath(path)

  for (const article of articles) {
    let segments = pathSegments(article)
    // 路径第一段常常就是科目名：去掉它，免得出现「高中英语 / 高中英语 / …」
    if (segments.length > 1 && segments[0] === rootName) segments = segments.slice(1)

    const fileName = segments.length ? segments[segments.length - 1] : ''
    let parent = root
    for (const name of segments.slice(0, -1)) {
      parent = ensureFolder(parent.key, name)
    }

    const status = articleStatus(article)
    parent.children.push({
      isFile: true,
      blogId: article.articleId,
      name: article.title || fileName || `课件 ${article.articleId}`,
      meta: status.label,
      tone: status.tone,
      path: article.logicalPath || '',
      article
    })
  }

  return sortChildren(root)
}

/** 树里的叶子篇目（按显示顺序展开）。 */
export function flattenTree(node, result = []) {
  if (!node) return result
  if (node.isFile) {
    result.push(node)
    return result
  }
  for (const child of node.children || []) flattenTree(child, result)
  return result
}

/** 批阅与设置答案共用同一目录，保留根目录文件和同名不同 ID 的课件。 */
export function buildArticlePicker(subject, articles) {
  const tree = buildCoursewareTree(subject, articles.map(article => ({
    ...article, articleId: article.id, logicalPath: article.path
  })))
  for (const node of flattenTree(tree)) {
    node.date = node.article.date
    node.series = node.article.series
  }
  return tree.children
}
