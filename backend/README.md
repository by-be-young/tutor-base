# Tutor Base 后端

Tutor Base 的可信后端，采用 Java 21、Spring Boot 4.1 和模块化单体架构。

## 环境要求

- Java 21，不使用预览特性
- Docker，用于 PostgreSQL 集成测试和容器镜像构建

项目使用 Maven Wrapper 固定 Maven 版本，因此不要求系统单独安装 Maven。

## 当前集成状态

Java 后端已经接管身份与会话、学习者和文章授权、签到、积分与卡片、学习作答、参考答案、人工批阅和错题本。
Vue 只通过 `/api/v1` 访问业务数据；Supabase 当前只作为受限 PostgreSQL 托管服务，浏览器不再持有 Supabase URL、
anon key 或数据库写权限。

### 开发阶段与部署门槛

当前采用“模块化单体 + 分层 MVC”架构。Controller 负责 HTTP，按业务能力划分的 Service 负责授权、事务与业务规则，
JdbcClient 直接访问 PostgreSQL；数据库结构由 Flyway V1 至 V19 管理。OpenAPI、Testcontainers HTTP contract、
前端 gateway 测试和 Playwright E2E 均进入 CI。

首次发布 V5 的门槛是：

1. 修复真实数据库与 V1/V2 的结构差异，并让接管检查全部为 0。
2. 完成可恢复备份验证和 Flyway V3 baseline。
3. 一次性激活管理员账户。
4. 运行 V4/V5 前置审计，接管既有 V4 签到表，再用一次性 migration 容器升级到 V5。
5. 重新执行运行角色授权与审计，发布后端和前端并完成 smoke/E2E 验证。

新版前后端验证通过后，最后运行 `database/operations/revoke_browser_table_access.sql`，撤销 Supabase `anon` 和
`authenticated` 对业务表的直接权限，再用 `database/audit/browser_table_access_checks.sql` 验证。该顺序不可提前，
否则仍在运行的旧 Pages 版本会立刻失效。

## 首次完整启动

### 1. 准备环境

需要安装：

- Java 21；可以用 `java -version` 检查。
- Node.js 20 或更新的 LTS 版本；可以用 `node --version` 检查。
- Docker Desktop；本地 PostgreSQL 和集成测试都会使用它。

以下命令均从仓库根目录执行：

```powershell
cd ..\tutor-base
```

### 2. 启动一次性本地 PostgreSQL

首次创建开发数据库容器：

```powershell
docker run --name tutor-base-postgres `
  -e POSTGRES_DB=tutor_base_dev `
  -e POSTGRES_USER=tutor_base_dev `
  -e POSTGRES_PASSWORD=local-dev-password `
  -p 5432:5432 `
  -d postgres:17-alpine
```

以后容器停止时只需执行：

```powershell
docker start tutor-base-postgres
```

这个数据库只用于本地开发。不要在本地验证阶段把 `DATABASE_URL` 指向 Supabase 生产库。

### 3. 启动 Java 后端

项目提供不含真实密钥的 `.env.example`。首次运行先复制成本地 `.env`：

```powershell
cd ..\tutor-base\backend
Copy-Item .env.example .env
```

Spring Boot 会从当前 `backend` 工作目录自动读取 `.env`。该文件已经被 Git 忽略，可以按本机情况修改。然后执行：

```powershell
.\mvnw.cmd spring-boot:run
```

首次启动会由 Flyway 自动执行 V1 至 V19；以后启动只校验历史，不会重复执行已经成功的 migration。出现
`Started TutorBaseApplication` 后，后端地址为 `http://localhost:8080`。

系统环境变量的优先级高于 `.env`，因此仍可以在 CI、Docker 或云服务器中直接注入变量。生产环境不要复制本地示例值；
推荐通过 systemd `EnvironmentFile`、容器 secret 或云服务密钥管理配置，并限制配置文件读取权限。

#### 课件图片上传（可选）

编辑器「插入图片」通过后端写入 Supabase Storage 的 `courseware-media` 桶。需要配置：

```text
TUTOR_COURSEWARE_MEDIA_SUPABASE_URL=https://<project-ref>.supabase.co
TUTOR_COURSEWARE_MEDIA_SUPABASE_ANON_KEY=<anon-key>
TUTOR_COURSEWARE_MEDIA_SUPABASE_EMAIL=<upload-bot-email>
TUTOR_COURSEWARE_MEDIA_SUPABASE_PASSWORD=<upload-bot-password>
TUTOR_COURSEWARE_MEDIA_BUCKET=courseware-media
```

上传账号只需要该桶的 `INSERT` 策略（`authenticated` 角色，`WITH CHECK` 限定 bucket 与账号 UID），
不要使用 `service_role` 密钥。未配置这些变量时，阅读与已有图片不受影响，插图接口返回 503。
单图上限由 `TUTOR_COURSEWARE_MAX_MEDIA_BYTES` 控制，默认 10 MB；Servlet multipart 单文件上限
`TUTOR_MULTIPART_MAX_FILE_SIZE` 默认 12 MB（留出表单开销），二者需要一起调整。

### 4. 验证后端

再打开一个 PowerShell 窗口：

```powershell
Invoke-RestMethod http://localhost:8080/api/v1/system/status
Invoke-RestMethod http://localhost:8080/actuator/health/liveness
Invoke-RestMethod http://localhost:8080/actuator/health/readiness
```

系统状态应包含 `status = ok`，两个健康检查都应返回 `status = UP`。

验证匿名 CSRF Cookie 和 token：

```powershell
$csrf = Invoke-RestMethod `
  -Uri http://localhost:8080/api/v1/csrf `
  -SessionVariable browser

$csrf
$browser.Cookies.GetCookies('http://localhost:8080')
```

响应应包含 `token` 和 `headerName = X-CSRF-TOKEN`，Cookie 应为 `TUTOR_SESSION` 且带有 `HttpOnly`。匿名 CSRF
不会在 `account_session` 表中创建记录。完整的登录、激活和管理员授权流程建议先运行自动化契约测试，因为全新的本地库
没有可直接登录的账户。

### 5. 启动 Vue 前端

在仓库根目录的另一个 PowerShell 窗口执行：

```powershell
cd ..\tutor-base
npm install
```

在前端目录创建不提交 Git 的 `tutor-nest-vue/.env.local`（Vite 的环境文件根目录是
`tutor-nest-vue`，不是仓库根目录）：

```text
VITE_API_BASE_URL=http://localhost:8080/api/v1
```

然后启动：

```powershell
npm run dev
```

浏览器访问 `http://localhost:3000`。全部动态业务连接本机 Java API；不要在浏览器环境变量里放数据库密码、
Supabase key 或后端 `TUTOR_CSRF_SECRET`。

### 6. 启动完成检查清单

- `http://localhost:3000` 可以打开 Vue 页面。
- `http://localhost:8080/api/v1/system/status` 返回 `status = ok`。
- liveness 和 readiness 都返回 `UP`。
- `GET /api/v1/csrf` 返回 token 和 HttpOnly Cookie。
- 管理员建号/授权/设密、学习者作答、批阅、错题、签到和奖励均通过 Java API。

停止开发环境时，在前端和后端窗口分别按 `Ctrl+C`。本地数据库容器可以保留；不使用时执行：

```powershell
docker stop tutor-base-postgres
```

## 自动化验证

在 Linux 或 macOS 中执行：

```shell
./mvnw clean verify
./mvnw spring-boot:run
```

在 Windows PowerShell 中执行：

```powershell
.\mvnw.cmd clean verify
```

完整验证会启动临时 PostgreSQL 17 容器，执行 V1 至 V19，并再次调用 Flyway，确认第二次 migrate 执行数为 0。

前端构建验证：

```powershell
cd D:\newdir\cc\tutor-base
npm run build
npm run test:frontend
npm run test:openapi
npx playwright install chromium
npm run test:e2e
```

本地一键启动临时 PostgreSQL、管理员自举、后端、Vue 和 Playwright，并在结束后清理临时容器：

```powershell
.\scripts\e2e-local.ps1
```

公开的运行状态接口包括：

- `GET http://localhost:8080/api/v1/system/status`
- `GET http://localhost:8080/actuator/health/liveness`
- `GET http://localhost:8080/actuator/health/readiness`

管理员学员查询接口为：

- `GET http://localhost:8080/api/v1/admin/learners?limit=50`
- `PUT http://localhost:8080/api/v1/admin/learners/{learnerId}/password`

查询接口按学员 ID 稳定排序，通过不透明的 `nextCursor` 获取下一页，默认每页 50 条、最大 100 条。密码接口接收
`{"password":"..."}`，密码长度必须为 6～128 个字符。首次设置会把待激活学员转为可登录状态；再次设置会重置密码，
同时撤销该学员已有的全部会话和未使用激活码。两个接口都要求当前账户具有 `ADMINISTRATOR` 角色，写请求还必须携带
与会话 Cookie 绑定的 `X-CSRF-TOKEN`。项目不提供绕过生产认证的临时开关。

只验证学员查询的完整 HTTP 契约：

```shell
./mvnw -Dtest=AdminLearnerHttpContractTest test
```

PowerShell 需要为测试选择器加引号：

```powershell
.\mvnw.cmd '-Dtest=AdminLearnerHttpContractTest' test
```

测试会启动临时 PostgreSQL 17 容器、执行全部 Flyway migration，并覆盖数据库映射、分页、参数校验和授权规则。

## 账户、会话与 CSRF

后端已经实现以下身份接口：

- `GET /api/v1/csrf`：签发无状态匿名 CSRF token；匿名访问不会写入会话表。
- `POST /api/v1/sessions`：用户名和密码登录，并轮换会话 ID。
- `GET /api/v1/session`：查询当前账户的安全投影。
- `DELETE /api/v1/session`：撤销当前服务端会话并清除 Cookie。
- `POST /api/v1/accounts`：注册学习者账户并直接建立会话。
- `POST /api/v1/teacher-applications`：提交教师注册申请；只存密码哈希，不建账户/会话。
- `GET /api/v1/admin/teacher-applications`：超级管理员查看教师申请（`pending`/`approved`/`rejected`/`all`）。
- `POST /api/v1/admin/teacher-applications/{applicationId}/approve`：超级管理员通过申请，同事务创建管理员账户。
- `POST /api/v1/admin/teacher-applications/{applicationId}/reject`：超级管理员驳回申请，必须填写理由。
- `PUT /api/v1/admin/learners/{learnerId}/password`：管理员直接设置或重置学生密码，并撤销该学生的旧会话。
- `POST /api/v1/account-activations/complete`：使用一次性激活码设置初始密码。
- `POST /api/v1/admin/account-activations`：管理员为待激活账户发行新激活码。

当前前端采用管理员直接设置密码的流程，不生成激活码。激活码接口暂时保留为兼容能力，但不作为当前管理操作入口。
管理员不能通过学生密码接口修改独立管理员、已禁用账户或没有学习者身份的账户。明文密码不会写入日志、响应或浏览器存储。

浏览器必须先请求 `/api/v1/csrf`，随后为所有 `POST`、`PUT`、`PATCH` 和 `DELETE` 请求发送
`X-CSRF-TOKEN`。登录和账户激活同样需要 CSRF token。密码使用 Argon2id 保存；会话和激活码只在数据库中保存
SHA-256 摘要。管理员发行激活码时，明文只在创建响应中出现一次。

登录和账户激活默认按来源地址分别限制为每分钟 10 次，可通过 `TUTOR_PUBLIC_MUTATION_LIMIT` 和
`TUTOR_PUBLIC_MUTATION_WINDOW` 调整。该内存限流适用于当前单实例部署；扩展为多实例时还必须在统一网关增加共享限流。
已撤销或过期的已认证会话每小时自动从数据库清理。

本地 HTTP 开发使用 `TUTOR_SESSION` Cookie 且默认关闭 `Secure`；生产 profile 强制使用
`__Host-TUTOR_SESSION; HttpOnly; Secure; Path=/; SameSite=Lax`。生产环境必须设置随机高强度的：

```text
TUTOR_CSRF_SECRET=<至少 32 字节的随机值>
```

只验证认证、CSRF、激活和服务端会话契约：

```powershell
.\mvnw.cmd '-Dtest=IdentityHttpContractTest' test
```

首次管理员不能通过公共 HTTP 接口自举。请按照 `../docs/bootstrap-administrator.md` 在受控环境执行一次性离线流程；
成功后立即清除相关环境变量，正常运行服务时不得启用 `bootstrap-admin` profile。

当前 Supabase 生产库已于 2026-08-15 完成 `young` 管理员自举，并通过登录、管理员角色、登出和会话失效验证。
不得在当前生产库再次运行该流程；`.env` 中的 `TUTOR_BOOTSTRAP_PASSWORD` 应保持为空，
`TUTOR_BOOTSTRAP_ENABLED` 必须保持为 `false`。

本地或 staging 启动后，可以在 `../deploy` 目录运行交互式完整验证：

```powershell
.\api-smoke-test.ps1 -BaseUrl http://127.0.0.1:8080
```

脚本验证健康检查、CSRF、管理员登录、会话角色、管理员学员查询、登出和会话失效，管理员密码不会显示或写入命令历史。

## 数据库

PostgreSQL 结构只通过 Flyway 管理：

- `V1__application_baseline.sql`：建立四张已经确认的原有业务表。
- `V2__strengthen_data_invariants.sql`：增加生产数据审计已经证明安全的约束，并为参考答案、作答和错题表安装统一的
  `updated_at` 触发器。
- `V3__add_identity_and_sessions.sql`：增加账户、一次性激活码和服务端会话，并把原有 `student` 回填为待激活账户；
  如果当时存在 `young` 学员账户，它会在回填时获得管理员角色。当前生产数据当时没有该用户名，因此一次性自举流程
  创建了不绑定 `student` 的独立管理员账户。正常运行时代码不会按用户名授予权限。
- `V4__add_daily_checkin.sql`：建立每日签到和积分余额，并设置引用完整性与幂等约束。
- `V5__complete_rewards_schema.sql`：补齐奖励领取与卡片收藏结构、外键、约束和索引。
- `V6`–`V10`：成就/任务、抽卡收藏、累计积分、移除里程碑，以及数据驱动卡池。
- `V11__add_learner_claiming.sql`：为 `student` 增加管理员认领字段、配对约束、部分索引和账户删除时的认领清理触发器。
- `V12__add_courseware_claiming.sql`：新增课件目录与管理员课件/学科认领表；学科与管理员多对多，认领学科自动覆盖该学科当前及未来全部课件。
- `V14__grant_courseware_runtime_privileges.sql`：为已存在的运行时角色补齐 V12 表/序列权限与 RLS policy，避免升级后管理端接口因权限缺失返回 503。
- `V15__add_courseware_exclusion.sql`：新增课件排除表；学科认领覆盖下可单独释放某篇课件，重新认领恢复，释放学科时清理该科排除。
- `V16__add_test_learners.sql`：为 `student` 增加测试学员/特殊测试学员标记、唯一特殊测试约束，并回填既有学员（除 pyt、Mel. 外全部测试，test 为特殊测试）。
- `V17__teacher_registration_review.sql`：为 `account` 增加 `is_super_admin` 标记并把 `young` 置为超级管理员；新增 `teacher_registration_application`、待审核用户名部分唯一索引、审核状态约束与运行角色授权。
- `V18__student_subjects.sql`：为 `student` 增加 `subjects text[]` 科目归属列与非空字符串约束；按既有 `permissions × courseware_catalog` 幂等回填科目，作为科目与文章授权分离的存储基础。
- `V19__admin_courseware_abandonment.sql`：新增 `admin_courseware_abandonment` 放弃记录表、主键/索引、RLS 与运行角色授权；放弃课件不再计入该管理员的待认领。

### Supabase 出现 `relation "account" already exists`

不要再次执行 V3，也不要删除 `account`、`account_activation`、`account_session` 或
`flyway_schema_history`。Flyway migration 是版本化历史，不应通过 `IF NOT EXISTS` 掩盖部分执行状态。

该错误只说明 `public.account` 已存在。请在 Supabase SQL Editor 中运行只读文件：

```text
../database/audit/post_v3_identity_checks.sql
```

保存最后返回的 `post_v3_report` JSON。所有 `anomaly_count` 应为 `0`，并检查：

- `student_rows` 与 `account_rows` 是否一致；当前已知生产盘点应都是 `2`。
- `flyway_history_exists` 当前是否符合预期。
- 三张身份表、字段、约束和索引是否全部存在。

当前 Supabase 报告已经确认 V3 完整，但 `flyway_history_exists = false`。因此不要直接启动生产后端连接该库。继续运行：

```text
../database/audit/flyway_adoption_checks.sql
```

该报告核验 V1/V2 的字段类型、空值约束、主外键、组合唯一键、索引、级联删除、ID 生成器和更新时间触发器。全部为零后，
按照 `../docs/flyway-baseline-adoption.md` 进行备份验证和一次性 baseline 接管。不要手工向历史表插入记录。

实际明细已确认部分 V2 对象确实缺失，另有约束和索引只是名称不同。仓库提供经过生产漂移模拟测试的 reconciliation：

```text
../database/reconciliation/2026-08-15_align_existing_schema_through_v3.sql
```

它是生产写操作，只能在完成可恢复备份并进入维护窗口后执行；不得把“脚本已通过本地测试”当作跳过备份的理由。

题目标识继续使用 `text`，调用方不得假设它一定是数字。`clean verify` 会通过 Testcontainers 在 PostgreSQL 17
上从空数据库执行全部 migration。开发环境缺少 Docker 时，独立 migration 测试可以跳过；GitHub Actions CI
必须具有 Docker 并完整执行测试。

本地开发默认连接：

```text
jdbc:postgresql://localhost:5432/tutor_base_dev
```

可以通过环境变量覆盖：

```text
DATABASE_URL=jdbc:postgresql://localhost:5432/tutor_base_dev
DATABASE_USERNAME=tutor_base_dev
DATABASE_PASSWORD=<本地数据库密码>
```

生产环境必须启用 `production` Spring profile，并显式设置以上三个变量。不要把 Supabase `anon` 或
`service_role` 密钥当作 PostgreSQL 登录凭据，也不要把数据库端口直接暴露到公网。

## GitHub Pages 前端

当前站点使用同一主域名下的两个子域名。

- `https://staging-learn.be-young.top`：GitHub Pages 前端
- `https://staging-api.be-young.top`：Java 后端

带凭据的 CORS 默认拒绝所有来源。通过逗号分隔的环境变量配置精确可信来源：

```text
TUTOR_WEB_ALLOWED_ORIGINS=https://staging-learn.be-young.top
```

不要使用 `*`。浏览器请求 API 时必须设置 `credentials: 'include'`。不建议让默认 `*.github.io` 域名直接使用
独立 API 域名的 Cookie 会话，因为两者属于 cross-site，可能受到第三方 Cookie 策略限制。

## 容器镜像

在 `backend` 目录执行：

```shell
docker build -t tutor-base-backend:dev .
docker run --rm -p 8080:8080 tutor-base-backend:dev
```

机器可读的接口契约位于 `api/openapi.yaml`。新增或修改接口时，必须同步更新契约和 MockMvc 测试。

## 学习者与文章授权接口

本阶段已把前端对 `student` 表的直接访问收口到 Java 后端：

- `GET /api/v1/me/content-grants`：登录学习者查询自己的文章授权，身份仅从服务端会话取得。
- `GET /api/v1/admin/learners`：管理员分页查询学习者、内容授权、认领归属与最近动态；排除管理员账户。
- `POST /api/v1/admin/learners`：管理员新增测试学员（固定 `isTest=true`），同时创建待设置密码账户，并由创建者自动认领。
- `PUT /api/v1/admin/learners/{learnerId}/claim`：认领学习者；已被其他管理员认领返回 `409 learner_already_claimed`。
- `DELETE /api/v1/admin/learners/{learnerId}/claim`：取消自己的认领；未认领时幂等返回 `204`。
- `DELETE /api/v1/admin/learners/{learnerId}`：删除学习者及其账户与学习数据；管理员账户关联学习者受保护。
- `PUT /api/v1/admin/learners/{learnerId}/content-grants`：在“我的课件”范围内完整替换科目归属（`enrolledSubjects`）与文章授权（`articleIds`），范围外既有授权保留；开通科目初始不授权任何文章。
- `POST /api/v1/admin/learners/{learnerId}/impersonate`：只能进入当前管理员自己认领的已激活学习者账号；未认领或他人认领返回 `403 learner_not_claimed`。
- `PUT /api/v1/admin/learners/{learnerId}/password`：只能设置当前管理员自己认领的学习者密码；未认领或他人认领返回 `403 learner_not_claimed`。
- `PUT /api/v1/admin/learners/{learnerId}/password`：管理员设置或重置学习者密码。
- `GET /api/v1/admin/learners/{learnerId}/study-progress`：只返回该学习者已授权、且属于当前管理员“我的课件”的作答与待批阅进度。
- `POST /api/v1/admin/courseware-catalog/sync`：管理端同步静态课件目录（articleId → 学科/标题），幂等 upsert。
- `GET /api/v1/admin/courseware-claims`：查询当前管理员显式认领的学科、单篇课件、排除与已放弃的课件 ID。
- `PUT/DELETE /api/v1/admin/courseware-claims/subjects/{subject}`：认领/释放学科；认领自动覆盖该学科当前及未来课件，并在认领时清理该科排除与放弃记录。
- `PUT/DELETE /api/v1/admin/courseware-claims/articles/{articleId}`：单篇认领/释放；学科覆盖下释放会写入排除，重新认领会清除排除与放弃。
- `POST /api/v1/admin/courseware-claims/articles/{articleId}/abandonment`：放弃单篇课件（幂等 `204`）；进入“已放弃”，不再计入当前管理员待认领。
- `GET /api/v1/admin/courseware-claims/catalog?scope=mine|unclaimed|abandoned|all`：课件认领目录、归属与当前管理员的 `excluded`/`abandoned` 标记。
- `GET /api/v1/admin/analytics/overview`：管理台概览指标（不含“待认领课件”）；待批阅/提交数与 `pendingReviewTarget` 只统计当前管理员“我的课件”中的非测试学员。
- `GET /api/v1/admin/analytics/activity?days=30`：近 7～90 天每日提交/批阅趋势（Asia/Shanghai 自然日补零，只统计“我的课件”）。
- `GET /api/v1/admin/learners/{learnerId}/profile`：学员详情（积分/等级/近 30 天签到/分学科进度/最近作答/30 天动态）；学习数据只含“我的课件”。
- 管理端参考答案、作答状态、人工批阅与内容授权都限定在“我的课件”范围，范围外返回 `403 courseware_not_claimed`。

部署该版本前，必须先重新运行 `../database/operations/provision_runtime_role.sql`，再执行
`../database/audit/runtime_role_checks.sql`，确认所有 `anomaly_count` 都为 `0`，最后更新后端容器。

本地自动验证新增学习者与文章授权的完整 HTTP 契约：

```powershell
cd D:\newdir\cc\tutor-base\backend
.\mvnw.cmd '-Dtest=LearnerContentGrantHttpContractTest' test
```

手工联调时依次验证：管理员登录、新增学习者、设置密码、勾选并保存文章授权；随后用该学习者登录，确认
只显示获授权文章。答题、参考答案、批阅、错题本、签到和卡片奖励也已通过各自的 `/api/v1` gateway 接管。
上线新版 Pages 并验证后，按 `../deploy/README.md` 的安全收口步骤撤销浏览器角色对业务表的直接权限。
