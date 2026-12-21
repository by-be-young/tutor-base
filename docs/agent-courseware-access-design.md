# Agent 课件上传接口设计（教师接入令牌）

状态：已确认，实施中（2026-12-21，迁移 V27）
相关文档：[Agent 课件上传接口清单](agent-courseware-api.md)（给老师与 Agent 使用的精简版）、
[课件托管化改造方案](courseware-hosting-design.md)、[HTTP 接口规范](api-standards.md)。

## 1. 先回答：现在有了吗？

**一半有，一半没有。**

已经有的：

- 发布、工作区、导入、媒体上传、答案键等 HTTP 接口（`/api/v1/admin/courseware/**`、`/api/v1/admin/articles/{id}/answer-keys`）。
- 一套按老师命名空间隔离的发布链路：所有写操作都从 `principal.accountId()` 取 `teacherId`，请求里不接受老师 ID，`articleId` 只在本人命名空间内解析。
- `tutor-nest-vue/scripts/courseware-cli.mjs`：`doctor / pull / status / push`。
- 网页端在线编辑器、zip 导入导出、图片上传（保留，不动）。

没有的（正是本次要补的）：

| 缺口 | 现状 | 影响 |
| --- | --- | --- |
| 机器凭据 | 只有浏览器会话 Cookie（12 小时）+ 与该会话绑定的 CSRF token | Agent 要复制浏览器 Cookie，过期就得重来；Cookie 能调用整个管理端（学员、改密码、免密进入学员账号），泄露面太大 |
| Agent 接口清单 | 只有 17 万字节、89 个路径的 OpenAPI 和面向开发者的设计稿 | 老师没法直接丢给 Agent；Agent 容易找错接口或漏传答案 |
| 首次上传 | `workspace/push` 要求科目已有发布版本，`manifest` 对新科目返回 404 | 新科目无法用工作区接口一步创建 |
| 答案随文上传 | `workspace/push` 只收正文，新篇答案为空；要再查 `articleId` 后调另一个接口 | 多一次查询、多一次请求，Agent 容易只传了正文 |
| 审计与吊销 | 无法区分网页操作和 Agent 操作，也无法单独吊销某台机器的访问 | 出问题只能改密码，误伤自己在用的浏览器 |

结论：底层发布与隔离已经可用，缺的是**教师级凭据 + 精简接口清单 + 两个小扩展**，不需要推倒重来。

## 2. 目标与非目标

目标：

1. 老师在网站上自助创建/吊销「教师接入令牌」，把令牌交给自己的 Agent（Codex、Claude Code、脚本等）。
2. Agent 只带 `Authorization: Bearer <token>`，就能完成「查清单 → 上传 Markdown 与答案 → 发布」。
3. 老师之间强隔离：令牌只代表签发它的那一位老师，只能碰自己命名空间里的课件。
4. 安全：最小权限、哈希存储、可过期、可吊销、可审计、有限流。
5. 网页上传（编辑器、导入 zip、图片上传）完全保留，与 Agent 共用同一条发布与校验路径。

非目标（本版不做）：

- 组织 / 团队 / 多租户；一个令牌代表多位老师。
- OAuth 授权码、第三方登录、让 Agent 替老师登录网页。
- 用令牌访问分享、获取、资源目录、通知、学员管理、批阅、维护接口。
- 服务端调用大模型；Agent 在老师本地或老师自己的环境里运行。
- 令牌按学科细分权限（留作 P1，见 §8）。

## 3. 核心设计

### 3.1 教师接入令牌（Teacher API Token）

- 明文格式：`tbt_pat_` + 43 位 Base64URL（32 字节随机数，256 bit 熵），共 51 字符。
  固定前缀便于密钥扫描工具识别；前缀之后无任何可推断信息。
- 存储：只存 `SHA-256(token)`（与 `account_session.token_hash` 同口径），库中不存明文；
  另存 `token_hint`（形如 `tbt_pat_AbCd…9xQz`）供老师在列表里辨认。
- 明文只在创建响应的 `token` 字段出现一次，之后任何接口都不再返回。
- 生命周期：
  - 创建时指定有效期 `expiresInDays`，默认 30 天，范围 1–90 天；到期后 401。
  - 老师可随时吊销（`DELETE`），立即生效；吊销后 401。
  - 账号被停用或不再是管理员 → 立即失效（认证时联查 `account.status` 与 `account.role`）。
  - 老师修改密码 → 同一账号的全部令牌一并吊销（与「改密码撤销其他会话」同一安全口径），需要重新创建。
- 记录 `last_used_at`：每次认证更新，但同一令牌 60 秒内最多写一次，避免放大数据库写入。

### 3.2 认证与 CSRF

- 认证头：`Authorization: Bearer <token>`。
- 过滤器链顺序：`ApiTokenAuthenticationFilter` → `SessionAuthenticationFilter` → `SessionCsrfFilter` → 业务。
  - 请求带 `Authorization: Bearer …` 时只按令牌认证；令牌无效直接 `401 invalid_api_token`，**不会**回退到 Cookie 或匿名。
  - 令牌认证成功后写入与管理员会话完全相同的 `AccountPrincipal` 和 `ROLE_ADMINISTRATOR` 权限，
    所以现有 controller / service 的 `principal.accountId()` 逻辑一行都不用改。
  - 令牌不是浏览器环境，不会自动携带 Cookie，因此该请求跳过 CSRF 校验（不要求 `X-CSRF-TOKEN`）。
  - 没有 `Authorization: Bearer` 的请求走原有会话 + CSRF，行为不变。
- 令牌认证的请求只允许访问**白名单路径**（见 §3.4），其余一律 `403 api_token_scope_forbidden`。
  这个检查在过滤器里做，不依赖各 controller 自觉。

### 3.3 老师之间怎么做到互相独立

1. **身份来自令牌本身**：令牌行有 `account_id`，认证后 `principal.accountId()` 就是该老师；
   所有课件 service 都以这个值作为 `teacherId`，请求体和路径里都没有 `teacherId` 参数可篡改。
2. **命名空间天然隔离**：`manifest/files/push` 的 SQL 全部带 `teacher_account_id = :teacherId`；
   `articleId` 只在本人当前发布版本内解析，查不到返回 404；`logicalPath` 查重只对比本人的当前版本。
3. **配额独立**：沿用 `tutor.courseware.quota-bytes` 的按老师配额（发布前校验）。
4. **作用域隔离**：令牌只能访问课件上传相关接口，不能：
   - 访问其他老师的资源目录、分享、获取（`/admin/courseware/resources|shares|copies|updates|notifications`）；
   - 访问学员管理、批阅、改密码、进入学员账号、教师申请审核；
   - 管理令牌本身（`/admin/api-tokens`）。
5. **两个老师用同一逻辑路径互不影响**：`高中化学/一轮/原电池.md` 在 A、B 两位老师名下是两篇独立课件。

### 3.4 令牌可用路径白名单

前缀匹配（`/api/v1` 之后）：

| 前缀 | 覆盖能力 |
| --- | --- |
| `/admin/courseware/workspace/` | 清单、拉正文、推送发布 |
| `/admin/courseware/articles` | 列表、单篇读/建/改/删/移动 |
| `/admin/courseware/drafts` | 草稿与预检（兼容旧流程） |
| `/admin/courseware/folders` | 空目录登记 |
| `/admin/courseware/media` | 图片查重、上传 |
| `/admin/courseware/templates`、`/layouts` | 模板与布局注册表（只读骨架） |
| `/admin/courseware/import`、`/export` | zip 导入导出 |
| `/admin/courseware/releases` | 整科全量发布 |
| `/admin/courseware/overview` | 「我的课件」概览 |
| `/admin/articles/{articleId}/answer-keys` | 读写单篇答案键（仅此子路径，GET/PUT） |

明确不开放：`shares`、`copies`、`resources`、`updates`、`notifications`、`maintenance`、`/admin/learners/**`、
`/admin/teacher-applications/**`、`/admin/api-tokens/**`、`/admin/articles/{id}/study-state|review` 等。

### 3.5 方便：Agent 的两步上传

**扩展一：`workspace/push` 接受答案。**

`files[]` 每项新增可选 `answers: [{ questionId, answer, autoGrade }]`（与 `POST /admin/courseware/releases` 的
`answers` 字段同构）：

- 传了 `answers`：本次发布以它为准替换该篇答案（校验规则不变：必须与正文里的 `【@N】` 一一对应、数量一致）。
- 不传：沿用库里已有答案（旧行为），新篇未传则是空答案。

**扩展二：`baseVersion: 0` 表示「科目尚无发布版本」。**

- `GET /admin/courseware/workspace/manifest?subject=…` 对未发布科目仍返回 404（契约不变）。
- `POST /admin/courseware/workspace/push` 在 `baseVersion=0` 且该科目没有当前版本时创建首个 release；
  如果科目其实已有版本，按版本冲突返回 `409`（提示先拉清单）。
- 由此 Agent 的标准流程变成：

```
GET  /api/v1/admin/courseware/workspace/manifest?subject=高中化学   → 200 记 version；404 记 0
POST /api/v1/admin/courseware/workspace/push
     { subject, baseVersion, files: [{ logicalPath, markdown, answers }], deletedPaths }
```

一次请求即一个不可变发布版本；校验失败整批回滚，不会留下半成品。

**兜底接口**（不改变，继续可用）：单篇 `POST /admin/courseware/articles` + `PUT /admin/articles/{id}/answer-keys`；
整科全量 `GET workspace/files` → 合并 → `POST /admin/courseware/releases`；zip `POST /admin/courseware/import`；
图片 `POST /admin/courseware/media`。

**给 Agent 的接口清单**单独成文：[agent-courseware-api.md](agent-courseware-api.md)，
只列令牌能用的接口、所需字段、最小示例、校验规则和错误码。

### 3.6 CLI 同步增强

`tutor-nest-vue/scripts/courseware-cli.mjs`：

- 支持 `TUTOR_API_TOKEN`（优先）——带 `Authorization: Bearer`，不再需要 Cookie/CSRF；两者都没有时沿用旧方式。
- 对 `manifest` 404 的科目按 v0 处理，`pull` / `status` / `push` 都能直接用于新科目。
- 如果工作区根目录有 `answers.json`（与导出包同构：`{ "<logicalPath>": { "<questionId>": { "answer", "autoGrade" } } }`），
  `push` 会把它转成 `answers` 数组随对应文件提交；答案变化也会触发推送。

### 3.7 网页端令牌管理

管理员「我的」页新增「Agent 接入令牌」区块：

- 创建：名称（如「课件 Agent」）+ 有效期（7 / 30 / 90 天），提交后弹窗显示完整令牌并提供复制；
- 列表：名称、提示（`tbt_pat_…`）、状态（有效 / 已过期 / 已吊销）、到期时间、最近使用时间；
- 吊销：二次确认后立即生效。

## 4. 数据模型（V27）

```sql
CREATE TABLE public.account_api_token (
    id bigint GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    account_id bigint NOT NULL REFERENCES public.account (id) ON DELETE CASCADE,
    name text NOT NULL,
    token_hash bytea NOT NULL UNIQUE,
    token_hint text NOT NULL,
    scopes text[] NOT NULL DEFAULT ARRAY['courseware']::text[],
    expires_at timestamp with time zone NOT NULL,
    last_used_at timestamp with time zone,
    revoked_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT account_api_token_name_check CHECK (btrim(name) <> '' AND char_length(name) <= 60),
    CONSTRAINT account_api_token_expiry_check CHECK (expires_at > created_at)
);
CREATE INDEX account_api_token_account_idx ON public.account_api_token (account_id, created_at DESC);

ALTER TABLE public.course_operation_log
    ADD COLUMN api_token_id bigint REFERENCES public.account_api_token (id) ON DELETE SET NULL;
```

- `scopes` 目前固定为 `{courseware}`，只表达「课件上传相关」这一种能力；接口返回 `["courseware"]`。
- `course_operation_log.api_token_id`：由令牌发起的发布 / 推送 / 编辑会写入对应令牌 ID，
  网页会话操作保持 `NULL`，审计可以一眼区分来源。令牌删除后置空（`ON DELETE SET NULL`）。
- 运行时角色 `tutor_base_runtime` 按 V21 惯例授予表权限与 RLS 策略（角色不存在则跳过）。

领域词：(`CONTEXT.md`) **教师接入令牌（Teacher API Token）**——老师签发给自动化程序、只代表本人且只能操作本人课件的凭据。

## 5. 接口清单

### 5.1 令牌管理（会话 Cookie + CSRF，仅管理员可调用）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/v1/admin/api-tokens` | 我的令牌列表（不含明文）：`{ items: [{ id, name, hint, scopes, createdAt, expiresAt, lastUsedAt, revokedAt, status }] }` |
| POST | `/api/v1/admin/api-tokens` | 创建令牌：`{ name, expiresInDays? }` → `201`，响应 `{ id, name, token, hint, scopes, expiresAt, createdAt }`，`token` 只返回这一次 |
| DELETE | `/api/v1/admin/api-tokens/{tokenId}` | 吊销令牌，幂等返回 `204`；不是自己的或不存在返回 `404 api_token_not_found` |

`status` 取值：`active` / `expired` / `revoked`（由服务端按当前时间推导）。

### 5.2 Agent 可用接口（`Authorization: Bearer`，或会话 Cookie 也可）

详见 [agent-courseware-api.md](agent-courseware-api.md) 与 `backend/api/openapi.yaml` 的 `bearerToken` 安全声明。

### 5.3 新增错误码

| HTTP | code | 含义 |
| --- | --- | --- |
| 401 | `invalid_api_token` | 令牌缺失格式、无效、已过期、已吊销，或账号不可用 |
| 403 | `api_token_scope_forbidden` | 令牌有效，但请求路径不在课件接口白名单内 |
| 404 | `api_token_not_found` | 令牌不存在或不属于当前账户 |
| 429 | `rate_limited` | 令牌请求超过频率上限（每令牌 120 次/分钟），按 `Retry-After` 重试 |

### 5.4 对已有接口的兼容性变更

| 接口 | 变更 | 兼容性 |
| --- | --- | --- |
| `POST /admin/courseware/workspace/push` | `files[].answers` 可选字段 | 向后兼容（旧客户端不传则沿用原行为） |
| `POST /admin/courseware/workspace/push` | `baseVersion=0` 允许创建首版 | 向后兼容（原先不存在该成功路径） |
| `CORS` | `allowedHeaders` 增加 `Authorization` | 向后兼容 |

## 6. 安全分析与缓解

| 威胁 | 缓解 |
| --- | --- |
| 令牌泄露到日志 / 仓库 | 只存哈希；明文仅创建时返回一次；文档与页面提示只放环境变量、不贴聊天记录；GitHub secret 扫描可命中 `tbt_pat_` 前缀 |
| 令牌被拿去访问学员隐私、改密码、进学员账号 | 路径白名单：令牌只能走课件上传相关接口，其他一律 403 |
| 令牌被拿去操作别的老师课件 | 身份只取自令牌的 `account_id`，所有查询带 `teacher_account_id`；没有可传入的 `teacherId` 参数 |
| Agent 盲写覆盖老师正在改的版本 | `baseVersion` 乐观锁：不一致返回 409，要求重新拉取；`deletedPaths` 必须显式列出，不会因为本地缺文件就删线上 |
| Agent 写坏内容 | 与网页发布同一套 `CoursewareValidator` + 布局校验 + 图片/脚本/外链检查；失败整批回滚 |
| Agent 跑飞刷写 / 刷爆存储 | 每令牌 120 次/分钟限流；按老师配额 413；正文 1 MB 上限 |
| 令牌被长期盗用 | 默认 30 天、最长 90 天自动过期；可随时吊销；改密码一并吊销；`last_used_at` 供老师发现异常 |
| 令牌管理接口被令牌自己调用（提权/续命） | `/admin/api-tokens/**` 不在白名单内，令牌调用返回 403 |
| 跨站请求伪造（CSRF） | 令牌走 `Authorization` 头，浏览器不会自动附带；带令牌的请求不依赖 Cookie，不存在 CSRF 面 |
| 令牌被枚举 | 256 bit 随机；认证失败不区分「格式错 / 不存在 / 已过期」，统一 401 `invalid_api_token` |

关于图片：现有媒体桶是全局公开桶，按文件名寻址（同名冲突返回 409 并给建议名），
并不按老师隔离——这是存量行为，本次不改；令牌只开放上传与查重，且文件名冲突报错不会泄露图片内容。
后续若要做按老师前缀隔离，单列 P1。

## 7. 实施清单（本次）

1. 迁移 `V27__teacher_api_tokens.sql`：`account_api_token` 表、`course_operation_log.api_token_id`、RLS 与运行时授权。
2. identity：`ApiTokenService`（签发、哈希查询、列表、吊销、`last_used_at`、限流）、`ApiTokenAuthenticationFilter`、
   `AdminApiTokenController`；`SessionCsrfFilter` 对令牌请求放行；`SecurityConfiguration` 加入过滤器与
   `Authorization` CORS 头；改密码时吊销全部令牌。
3. courseware：`workspace/push` 支持 `answers` 与 `baseVersion=0`；
   发布 / 推送 / 单篇编辑的审计日志写入 `api_token_id`。
4. CLI：`TUTOR_API_TOKEN`、新科目 v0、`answers.json`。
5. 前端：「我的」页令牌管理区块 + gateway + 单测。
6. 契约同步：`openapi.yaml`、`api-standards.md`、`CONTEXT.md`、`业务对象清单.md`、
   `软件需求规格说明书.md`、`用户故事.md`、`docs/文档索引.md`、`courseware-hosting-design.md` 补充说明。
7. 测试：令牌纯逻辑单测、`ApiTokenHttpContractTest`（令牌创建 / Bearer 上传 / 隔离 / 作用域 / 吊销 / 过期）、
   workspace push 新科目与答案的契约测试、CLI 相关前端单测。

## 8. 后续（P1，不在本次）

- 令牌按学科限制范围（`scopes: ["courseware:高中化学"]`）。
- 令牌使用明细审计页（按令牌看最近发布记录）；`course_operation_log.api_token_id` 已预留。
- 媒体桶按老师前缀隔离；`/admin/courseware/media` 返回老师专属路径。
- 写接口 `Idempotency-Key` 支持，网络超时重试无需先拉清单。
- 令牌数量上限（例如每位老师最多 10 个有效令牌）。

## 9. 验收清单

- [ ] 老师 A 在网页创建令牌，列表能看到提示与到期时间；明文只出现一次。
- [ ] 用 A 的令牌（无 Cookie、无 CSRF）`GET workspace/manifest?subject=新科目` 返回 404，
      随后 `POST workspace/push`（`baseVersion: 0`，带 `answers`）返回 200 和新版本号；网页端「我的课件」可见。
- [ ] 再用同一令牌 `pull/status/push` 修改一篇，带答案或不带答案都正常；版本冲突返回 409。
- [ ] 令牌调用 `/api/v1/admin/learners`、`/api/v1/admin/api-tokens`、`/api/v1/admin/courseware/shares` 一律 403。
- [ ] 老师 B 的令牌看不到也改不了 A 的科目；同一 `logicalPath` 在 B 名下可独立创建。
- [ ] 吊销、过期、修改密码、停用账号后，旧令牌返回 401 `invalid_api_token`。
- [ ] 网页会话上传（编辑器 / 导入 zip / 图片）流程不受影响。
- [ ] `npm run test:frontend`、`npm run test:openapi`、`npm run build`、后端 `mvnw verify` 通过。