# NEST 课件 Agent 操作手册（无需仓库版）

给老师的 AI 助手使用：不需要克隆仓库，只要能发 HTTP 请求，就能生成符合格式的 Markdown 课件、预检并上传到老师自己的 NEST 课件库。

- 接口地址：`https://staging-api.be-young.top/api/v1`（本地开发 `http://127.0.0.1:8080/api/v1`）
- 鉴权：`Authorization: Bearer <教师接入令牌>`（令牌由老师在网站「我的 → Agent 接入令牌」创建）
- 不需要 Cookie，不需要 `X-CSRF-TOKEN`
- 请求 / 响应都是 JSON，UTF-8

令牌请老师放在环境变量 `TUTOR_API_TOKEN`，不要写进代码、文档或聊天记录。

---

## 一、三步上传流程

### 1. 查当前版本

```http
GET {API_BASE}/admin/courseware/workspace/manifest?subject=高中化学
Authorization: Bearer <令牌>
```

- `200`：记下 `version` 作为 `baseVersion`。
- `404` + `code=courseware_not_found`：新科目，`baseVersion` 用 `0`。

### 2. 预检（不写库，必做）

```http
POST {API_BASE}/admin/courseware/workspace/validate
Authorization: Bearer <令牌>
Content-Type: application/json

{
  "subject": "高中化学",
  "baseVersion": 7,
  "files": [
    {
      "logicalPath": "高中化学/一轮/原电池.md",
      "markdown": "# 原电池的工作原理\n\n原电池是将化学能转化为电能的装置。\n\n---\n\n【题干1】下列说法正确的是（ ）\n\nA. 选项\n\nB. 选项\n\n【@1】\n\n---\n",
      "answers": [
        { "questionId": "1", "answer": "B", "autoGrade": true }
      ]
    }
  ]
}
```

返回 `200`（永远不靠 HTTP 状态码表达校验失败）：

```json
{
  "ok": true,
  "currentVersion": 7,
  "errors": [],
  "warnings": [],
  "files": [
    { "logicalPath": "高中化学/一轮/原电池.md", "questionCount": 1, "answerCount": 1, "warnings": [] }
  ],
  "changedPaths": ["高中化学/一轮/原电池.md"],
  "deletedPaths": []
}
```

- `ok=false`：按 `errors[]` 修改后重新预检，直到 `ok=true`。
- `warnings[]` 不阻塞发布，但请尽量一起改掉（缩进、缺号、混用旧占位符、题干过短）。
- 可选字段：`baseVersion`（省略则不检查版本冲突）、`deletedPaths`（要删除的路径，必须已在当前版本）。

### 3. 推送发布（一次请求 = 一个新版本）

```http
POST {API_BASE}/admin/courseware/workspace/push
Authorization: Bearer <令牌>
Content-Type: application/json
```

请求体与预检相同，但 `baseVersion` 必填。成功返回：

```json
{
  "version": 8,
  "articleCount": 12,
  "changedCount": 1,
  "deletedCount": 0,
  "changedPaths": ["高中化学/一轮/原电池.md"],
  "deletedPaths": []
}
```

- `files` 同路径覆盖、新路径新增，其余已发布篇目原样保留，不用把整科都传。
- `files[].answers` 推荐每次传，整体替换该篇答案；`questionId` 是字符串，必须覆盖正文里的每一个 `【@N】`。
- 一篇校验失败整批回滚，返回 `400 courseware_validation_failed` + `errors[]`。

---

## 二、硬性格式规范

### 2.1 每道题的两个标记

| 标记 | 写法 | 作用 |
| --- | --- | --- |
| 题干标记 | `【题干N】` | 标记之后到下一个占位符之前是第 N 题题干 |
| 公共题干 | `【题干N-M】` | N..M 题共用同一段材料（阅读材料、实验描述、大题引导语） |
| 作答占位符 | `【@N】` | 生成答题卡，N 与题干编号一一对应 |
| 旧写法 | `【@】` | 自动编号；新课件不要使用，也不要与 `【@N】` 混用 |

- 每道题必须有且仅有一组 `【题干N】` 与 `【@N】`，编号唯一。
- 纯讲义可以完全没有题目。
- 编号从 1 开始连续（发布允许缺号，但预检会警告）。
- 作答区只放 `【@N】`，不要写 `1.`、`(1)` 之类的标签。

### 2.2 排版与技术限制

1. 题干、选项、`【@N】` 必须顶格（行首不要 4 个空格或 Tab，否则会被渲染成代码块）；引用块题干除外，写成 `> 【题干N】…` 和 `> 【@N】`。
2. 所有块级元素（标题、段落、题干、选项、分隔线、占位符）之间空一行；四个选项之间各空一行。
3. 顶部不要写章节总标题，直接写模块标题 `# 模块名`；一个 `#` 对应一个模块 / 一个答题区。
4. 删除页码、来源、年份、省份、难度星级等元信息。
5. 化学式、离子式、电极反应、数学公式用 `$...$` 包裹，例如 `$O_2 - 4e^- + 2H_2O = 4OH^-$`。
6. 选择题括号留空 `（ ）`；填空题用 `______`。
7. 题干必须自解释：错题本会单独展示题干，不能只剩 `(1)` / `①` / `1.` 这类编号。
8. 禁止 `<script`、`javascript:`、`onerror=`/`onload=`/`onclick=`；禁止外链图片 `![](https://…)`。
9. 图片先用 `POST {API_BASE}/admin/courseware/media` 上传（multipart `file`），再用 `![[文件名]]` 引用。
10. 正文 UTF-8 ≤ 1 MB；`logicalPath` 形如 `学科/目录/文件名.md`，不能含 `..`、反斜杠、绝对路径、连续斜杠。

### 2.3 布局 A：讲义（知识点 + 例题）

适用知识点与例题穿插的讲义。一个 `#` 最多一对 `---`：左栏知识点，`---` 后右栏例题。

```markdown
# 原电池的工作原理

原电池是将化学能转化为电能的装置。

---

【题干1】下列说法正确的是（ ）

A. 选项一

B. 选项二

【@1】

---
```

### 2.4 布局 B：练习（题干与作答分离）

化学课后练习、纯题目集推荐此布局：一个 `#` 下先列全部题干，再用 `---` 切到只含 `【@N】` 的答题区，末尾再加 `---`。

```markdown
# 模块1 化学计量中的重要物理量

【题干1】下列叙述正确的是（ ）

A. 选项一

B. 选项二

【题干2】下列叙述正确的个数是（ ）

A. 2 个

B. 3 个

---

【@1】

【@2】

---
```

一题多空或材料题：

```markdown
【题干3-4】将一定质量的混合物加热至质量不再变化。计算：

【题干3】（1）原混合物中两物质的物质的量之比为 ______。

【题干4】（2）所用盐酸的物质的量浓度为 ______。

---

【@3】

【@4】
```

### 2.5 英语材料题

- 题干写成引用块：`> 【题干1】问题？`，作答放同一引用块 `> 【@1】`，去掉卷面 `1.` 编号。
- 语法填空 / 完形 / 七选五：每个含空段落用 `【题干N-M】`，段落里保留空位，后面逐个写 `【@N】`。
- 单选标准答案填单个字母（如 `B`）并开启自动批阅。

---

## 三、常见错误与处理

| HTTP / code | 含义 | 做法 |
| --- | --- | --- |
| `200` + `ok=false` | 预检未通过 | 按 `errors[]` 逐条修正，重新预检 |
| `400 courseware_validation_failed` | 推送校验失败 | 看 `errors[]`；先调 `workspace/validate` 预检 |
| `409 courseware_release_conflict` | `baseVersion` 过期 | 重新 GET manifest，比对差异后再推 |
| `409 courseware_media_exists` | 图片重名 | 换文件名，或先 `GET /admin/courseware/media/check?fileName=…` 拿建议名 |
| `413 courseware_quota_exceeded` | 超出老师存储配额 | 告诉老师，不要重试 |
| `401 invalid_api_token` | 令牌无效/过期/吊销/改过密码 | 告诉老师重新创建令牌 |
| `403 api_token_scope_forbidden` | 调了令牌不允许的接口 | 只用本手册里的接口 |
| `429 rate_limited` | 请求过快（每令牌 120 次/分钟） | 按 `Retry-After` 等待后重试 |

## 四、给 Agent 的收尾要求

1. 只改老师要求的篇目；删除 `deletedPaths` 必须先征得老师同意。
2. 预检不通过不要硬推，不要绕过错误。
3. 推送成功后原样汇报：`version`、`changedPaths`、`deletedPaths`。
4. 终端输出和回复里不要回显令牌。
5. 若当前环境完全无法联网调用接口：只输出 Markdown 与 `answers` JSON，并提醒老师把结果交给能调用接口的 Agent 上传。