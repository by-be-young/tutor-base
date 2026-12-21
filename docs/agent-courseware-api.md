# Agent 课件上传接口清单

给老师直接交给 AI Agent 的速查表。Agent 拿一个**教师接入令牌**，就能把整理好的 Markdown 课件和答案写进这位老师自己的课件库，不需要登录网页，也不会碰到其他老师的数据。

- API 基础地址：`https://staging-api.be-young.top/api/v1`（本地开发 `http://127.0.0.1:8080/api/v1`；以老师告诉你的环境为准）
- 鉴权：`Authorization: Bearer <令牌>`
- 不需要 Cookie，不需要 `X-CSRF-TOKEN`
- 请求 / 响应都是 JSON（`Content-Type: application/json`），字符集 UTF-8

设计说明见 [agent-courseware-access-design.md](agent-courseware-access-design.md)。

---

## 1. 令牌从哪来

老师在网站「我的 → Agent 接入令牌」创建，格式：

```
tbt_pat_xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx
```

- 只在创建时显示一次，请让老师把它放在环境变量 `TUTOR_API_TOKEN` 里，**不要写进代码、文档或日志**。
- 有效期默认 30 天、最长 90 天；到期、被吊销、老师改密码或账号停用后返回 `401 invalid_api_token`。
- 令牌就是老师本人：上传的课件自动归属这位老师，路径和请求体里都没有 `teacherId` 可传。

```powershell
$env:TUTOR_API_BASE = 'https://staging-api.be-young.top/api/v1'
$env:TUTOR_API_TOKEN = 'tbt_pat_...'
```

---

## 2. 最常见：三步把一批课件预检并上传发布

适用场景：Agent 已经整理好若干 `.md`（以及每篇的答案），要一次写入并立即对学员生效。不需要把仓库拉到本地，只要能让 AI 发 HTTP 请求或读网页文档即可。

### 第 1 步：查当前版本

```http
GET /api/v1/admin/courseware/workspace/manifest?subject=高中化学
Authorization: Bearer <令牌>
```

- `200`：返回当前版本与每篇的 `logicalPath`、`articleId`、`contentHash`、`questionCount`，记下 `version` 作为下一步的 `baseVersion`。
- `404`（`code: courseware_not_found`）：这个科目还没有发布版本，`baseVersion` 用 `0`。

响应节选：

```json
{
  "teacherId": 12,
  "subject": "高中化学",
  "version": 7,
  "contentHash": "sha256:…",
  "entries": [
    {
      "articleId": 1003,
      "legacyArticleId": null,
      "title": "3-1 原电池",
      "series": "高中化学",
      "logicalPath": "高中化学/一轮/原电池.md",
      "contentHash": "sha256:…",
      "questionCount": 4
    }
  ]
}
```

> `contentHash` 是正文 UTF-8 字节的 `sha256:<hex>`。和本地文件哈希一致的文件不用放进下一步的 `files`。

### 第 2 步：先预检，不写库

```http
POST /api/v1/admin/courseware/workspace/validate
Authorization: Bearer <令牌>
Content-Type: application/json
```

请求体与下一步 `push` 相同，`baseVersion` 可省略。始终返回 `200`：

```json
{
  "ok": true,
  "currentVersion": 7,
  "errors": [],
  "warnings": ["高中化学/一轮/原电池.md → 第 5 行的题干/作答标记被缩进，可能被渲染成代码块，请顶格书写"],
  "files": [
    { "logicalPath": "高中化学/一轮/原电池.md", "questionCount": 1, "answerCount": 1, "warnings": [] }
  ],
  "changedPaths": ["高中化学/一轮/原电池.md"],
  "deletedPaths": []
}
```

- `ok: false`：按 `errors[]` 修正到 `ok: true` 再推送；`warnings[]` 不阻塞发布，但建议一并改掉。
- 预检与 `push` 使用同一套路径、正文、答案、布局规则，并额外检查缩进、题号缺号、混用 `【@】`/`【@N】`、题干过短等常见格式问题。
- 预检不写入任何版本、正文或答案；版本冲突（`baseVersion` 与当前不一致）也会在这里提前指出。

### 第 3 步：推送变更（一次请求 = 一个新版本）

```http
POST /api/v1/admin/courseware/workspace/push
Authorization: Bearer <令牌>
Content-Type: application/json
```

```json
{
  "subject": "高中化学",
  "baseVersion": 7,
  "files": [
    {
      "logicalPath": "高中化学/一轮/原电池.md",
      "markdown": "# 原电池\n\n【题干1】下列关于原电池的说法正确的是（ ）\n\n【@1】\n\n---\n",
      "answers": [
        { "questionId": "1", "answer": "B", "autoGrade": true }
      ]
    }
  ],
  "deletedPaths": ["高中化学/旧课件.md"]
}
```

字段说明：

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `subject` | 是 | 学科名，≤ 60 字符，不能含 `/ \ : * ? " < > \|` |
| `baseVersion` | 是 | 上一步的 `version`；新科目传 `0` |
| `files[].logicalPath` | 是 | `学科/目录/文件名.md`，≤ 500 字符，不能含 `..`、反斜杠、开头斜杠 |
| `files[].markdown` | 是 | 正文，非空，UTF-8 ≤ 1 MB |
| `files[].answers` | 否 | **推荐传**。本次发布以它为准替换该篇答案；省略则沿用库里已有答案（新篇为空答案） |
| `files[].answers[].questionId` | 是 | 字符串，必须与正文里的 `【@N】` 对应 |
| `files[].answers[].answer` | 是 | 参考答案文本（可为空字符串，但自动批阅需要非空） |
| `files[].answers[].autoGrade` | 是 | 是否自动批阅 |
| `deletedPaths` | 否 | 要从当前版本移除的 `logicalPath`，必须已在当前版本里；不传则一篇都不删 |

语义：

- `files` 里同路径覆盖、新路径新增，其余已发布篇目原样结转（不用把整科都传上来）。
- 答案必须与正文题目**一一对应**：`answers.length === 正文中【@N】的个数`，且每个 `questionId` 都出现在正文里。
- 一次推送在单个事务里发布为一个不可变版本；任何一篇校验失败，整批回滚（返回 `400` + `errors[]`）。

成功响应：

```json
{
  "version": 8,
  "articleCount": 12,
  "changedCount": 1,
  "deletedCount": 1,
  "changedPaths": ["高中化学/一轮/原电池.md"],
  "deletedPaths": ["高中化学/旧课件.md"]
}
```

常见失败：

| HTTP / code | 含义 | Agent 该怎么做 |
| --- | --- | --- |
| `409 courseware_release_conflict` | 老师（或另一个 Agent）刚发布了新版本，`baseVersion` 过期 | 重新执行第 1 步拿新 `version`，比对后重试 |
| `400 courseware_validation_failed` | 正文或答案校验失败，`errors[]` 逐条说明 | 按 `errors` 修正后再推；可先用 `workspace/validate` 预检 |
| `413 courseware_quota_exceeded` | 老师的存储配额满了 | 告诉老师，不要重试 |
| `401 invalid_api_token` | 令牌无效 / 过期 / 吊销 / 老师改过密码 | 告诉老师重新创建令牌 |
| `403 api_token_scope_forbidden` | 调用了令牌不允许的接口 | 只使用本清单里的接口 |

首次上传新科目时，`baseVersion` 传 `0`：

```json
{ "subject": "高中化学", "baseVersion": 0, "files": [ { "logicalPath": "高中化学/第一讲.md", "markdown": "# 第一讲\n\n纯讲义正文", "answers": [] } ] }
```

---

## 3. 其他可用接口

所有接口都只作用于**令牌所属老师**的命名空间。`{articleId}` 是老师自己课件在当前版本里的 ID（从 manifest 或 `GET /admin/courseware/articles` 拿）。

### 3.1 单篇课件

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| `GET` | `/api/v1/admin/courseware/articles` | 我的全部课件（当前发布版本 + 草稿），含 `articleId`、`logicalPath`、`questionCount`、`contentMissing` |
| `GET` | `/api/v1/admin/courseware/articles/{articleId}` | 读一篇正文与元数据：`{ articleId, subject, title, series, logicalPath, markdown, published }` |
| `POST` | `/api/v1/admin/courseware/articles` | 新建一篇并立即发布：`{ subject, title, logicalPath, markdown }` → `{ articleId, subject, version }` |
| `PUT` | `/api/v1/admin/courseware/articles/{articleId}` | 改一篇正文并立即发布新版本：`{ markdown }` → `{ articleId, subject, version }` |
| `POST` | `/api/v1/admin/courseware/articles/{articleId}/move` | 移动 / 改名：`{ newLogicalPath }`，保持 `articleId` 与内容 |
| `DELETE` | `/api/v1/admin/courseware/articles/{articleId}` | 删除一篇（不可撤销；返回新 `version`） |

> 新建单篇时答案默认为空，需要再调 3.2 写入答案。**批量上传优先用第 2 节的 `workspace/push`，答案可以随正文一起传。**

### 3.2 答案键（按篇替换）

```http
PUT /api/v1/admin/articles/{articleId}/answer-keys
Content-Type: application/json

{ "items": [ { "questionId": "1", "answerText": "B", "autoGrade": true } ] }
```

- `items` 不能为空，最多 1000 条；`answerText` ≤ 50000 字符。
- 是**整篇替换**：没列出的题目答案会被删掉。返回替换后的答案数组。
- `GET /api/v1/admin/articles/{articleId}/answer-keys` 读取。
- 课件不属于当前老师时返回 `403 courseware_not_claimed`（与网页端答案键接口一致）。

### 3.3 整科全量发布（高级）

```http
POST /api/v1/admin/courseware/releases
{ "subject": "高中化学", "expectVersion": 7, "articles": [ { "articleId": 1003, "title": "…", "series": "高中化学", "logicalPath": "…", "markdown": "…", "answers": [ … ] } ] }
```

- `articles` 必须是该科目的**完整篇目列表**（没列出的篇目会从新版本消失）。已有篇目请带上原来的 `articleId`。
- 不确定时不要用这个接口，用 `workspace/push`。

### 3.4 目录、模板与布局

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| `GET` | `/api/v1/admin/courseware/folders` | 已登记的空目录列表 |
| `POST` | `/api/v1/admin/courseware/folders` | 登记空目录：`{ path: "高中化学/一轮/专题" }`（至少两级、不带 `.md`） |
| `GET` | `/api/v1/admin/courseware/layouts` | 可用布局 id 与允许的块 |
| `GET` | `/api/v1/admin/courseware/layouts/{layoutId}/skeleton?title=…` | 某布局的骨架 Markdown |
| `GET` | `/api/v1/admin/courseware/overview` | 「我的课件」概览（科目、版本、篇数） |

### 3.5 图片

```http
POST /api/v1/admin/courseware/media
Content-Type: multipart/form-data
file=<二进制>; fileName=cell-diagram.png
```

- `fileName` 只允许小写字母、数字、`-`、`_`、`.`，后缀 `png/jpg/jpeg/webp/gif`；单张 ≤ 10 MB。
- 返回 `{ fileName, url, bytes }`。正文里用 `![[fileName]]` 引用（**不允许外链图片** `![](https://…)`）。
- 重名会返回 `409 courseware_media_exists`；`GET /api/v1/admin/courseware/media/check?fileName=…` 可先查重并拿建议名 `suggested`。

### 3.6 zip 导入导出（可选）

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| `POST` | `/api/v1/admin/courseware/import?overwrite=false` | multipart `file`（zip，内含 `.md`，可带 `articles/` 前缀）；落到草稿，需再发布 |
| `GET` | `/api/v1/admin/courseware/export?subject=高中化学` | 导出 zip（`manifest.json` + `articles/<逻辑路径>.md` + `answers.json`） |

---

## 4. 课件正文与校验规则

发布（`workspace/push`、单篇、`releases`）共用同一套后端校验 `CoursewareValidator`，不通过的整批拒绝：

| 规则 | 说明 |
| --- | --- |
| 题干与作答一一对应 | 每道题有 `【题干N】`（或 `【题干N-M】`）与 `【@N】`，编号一致、不重复；纯讲义无题目允许 |
| 题号可缺号 | 不要求连续 |
| 答案数量 = 题目数量 | `answers` 必须覆盖正文里每一个 `【@N】`；`questionId` 是字符串 |
| 逻辑路径 | `学科/目录/文件名.md`，≤ 500 字符；不能有 `..`、反斜杠、绝对路径、连续斜杠 |
| 正文大小 | UTF-8 ≤ 1 MB（`tutor.courseware.max-article-bytes`） |
| 安全 | 禁止 `<script`、`javascript:`、`onerror=`/`onload=`/`onclick=`；禁止外链图片 |
| 布局 | 使用了 `<!-- @layout:X -->` 时，布局 id 必须是 `GET /admin/courseware/layouts` 里启用的；不得残留 `{{…}}` 模板变量 |

完整排版规则（题干写法、布局 A/B/C、化学式、选项格式等）见
[`tutor-nest-vue/docs/文章格式规范.md`](../tutor-nest-vue/docs/文章格式规范.md)；
面向没有仓库的老师 / AI 的在线单文件版：`https://staging-learn.be-young.top/agent/agent-guide.md`。

`workspace/validate` 额外给出的 `warnings[]`（不阻塞发布，建议修正）：

| 警告 | 说明 |
| --- | --- |
| 题干/作答标记被缩进 | 行首 4 空格或 Tab 会被渲染成代码块，`【题干N】`、`【@N】` 必须顶格 |
| 题号不连续 | 发布允许缺号，但新课件建议从 1 连续编号 |
| 混用 `【@】` 与 `【@N】` | 统一改成带编号的 `【@N】` |
| 题干少于 5 个字符 | 错题本里可能看不清，补充完整题干 |

---

## 5. 错误响应格式

所有错误都是 Problem Details（`application/problem+json`）：

```json
{
  "type": "https://api.be-young.top/problems/courseware_validation_failed",
  "title": "课件发布校验失败",
  "status": 400,
  "code": "courseware_validation_failed",
  "detail": "有 2 处内容不符合发布要求。",
  "errors": ["第 1 题缺少题干标记【题干1】", "答案键数量（0）与题目数量（1）不一致"],
  "traceId": "01J…"
}
```

| HTTP | code | 含义 |
| --- | --- | --- |
| 400 | `courseware_validation_failed` | 内容校验失败，看 `errors[]` |
| 401 | `invalid_api_token` | 令牌无效、过期、已吊销或账号不可用 |
| 403 | `api_token_scope_forbidden` | 接口不在令牌允许范围内（只用本清单里的接口） |
| 403 | `courseware_not_claimed` | 课件不属于当前老师（答案键接口） |
| 404 | `courseware_not_found` | 科目 / 课件 / 路径不存在（或不属于当前老师） |
| 409 | `courseware_release_conflict` | `baseVersion` 过期，请重新拉清单再试 |
| 409 | `courseware_media_exists` | 图片文件名已存在，换建议名 |
| 413 | `courseware_quota_exceeded` | 超出老师存储配额 |
| 429 | `rate_limited` | 请求太频繁（每令牌 120 次/分钟），按 `Retry-After` 重试 |
| 503 | `courseware_storage_unavailable` | 课件存储暂不可用，稍后重试并告知老师 |

---

## 6. Agent 操作约定

1. **先读后写**：任何覆盖前先 `GET workspace/manifest` 或 `GET articles/{articleId}`，不要凭记忆改。
2. **先预检再推送**：`POST workspace/validate` 返回 `ok: true` 后再 `push`；`warnings[]` 也尽量清零。
3. **只动老师要求的内容**：`deletedPaths` 必须由老师明确同意再传；不删本地没有的线上文件（`push` 本身也不会自动删）。
4. **版本冲突不硬闯**：拿到 `409` 先重新拉清单；如果老师同时在网页上编辑，告诉老师当前差异，由老师决定。
5. **令牌不进日志**：命令输出、提交记录、聊天回复里都不要回显令牌；只从环境变量读取。
6. **失败要说清楚**：把 `code`、`errors[]` 和出错的 `logicalPath` 原样反馈给老师。
7. **不碰这些接口**：学员管理、批阅、分享、获取、通知、维护、令牌管理——令牌调用它们只会得到 `403 api_token_scope_forbidden`。

---

## 7. 命令行版本（可选）

仓库自带 `tutor-nest-vue/scripts/courseware-cli.mjs`，适合已有本地目录的老师 / Agent：

```powershell
$env:TUTOR_API_BASE = 'https://staging-api.be-young.top/api/v1'
$env:TUTOR_API_TOKEN = 'tbt_pat_...'

node tutor-nest-vue/scripts/courseware-cli.mjs doctor
node tutor-nest-vue/scripts/courseware-cli.mjs pull   --subject 高中化学 --dir ./courseware
node tutor-nest-vue/scripts/courseware-cli.mjs status  --subject 高中化学 --dir ./courseware
node tutor-nest-vue/scripts/courseware-cli.mjs validate --subject 高中化学 --dir ./courseware
node tutor-nest-vue/scripts/courseware-cli.mjs push    --subject 高中化学 --dir ./courseware --dry-run
node tutor-nest-vue/scripts/courseware-cli.mjs push    --subject 高中化学 --dir ./courseware
```

- `validate` 只调用服务端预检，不发布；`push --dry-run` 也会先跑同样的预检，有错误会退出并列出 `errors[]`。
- 没有拉仓库的老师：直接复制网页指南里的「给 AI 的交接卡」，AI 会用 HTTP 调同一个预检接口。

- 新科目也可以直接 `pull`（得到空工作区 v0）再 `push`。
- 工作区根目录放 `answers.json` 可以随文件一起提交答案，格式与导出包一致：

```json
{
  "高中化学/一轮/原电池.md": {
    "1": { "answer": "B", "autoGrade": true }
  }
}
```