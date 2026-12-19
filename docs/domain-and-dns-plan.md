# be-young.top 域名与 DNS 配置

博客继续使用 `be-young.top`，学习平台使用独立子域名，不修改博客现有的 `@`、`www` 或其他记录。

| 用途 | 地址 | DNS |
| --- | --- | --- |
| 现有博客 | `http://be-young.top/` | 保持现状；建议后续单独启用 HTTPS |
| 学习平台前端 | `https://staging-learn.be-young.top` | ESA 加速，源站为 GitHub Pages |
| Java API | `https://staging-api.be-young.top` | A 记录指向云服务器公网 IPv4 |

## 前端域名配置

当前前端通过 ESA 访问 GitHub Pages。排查时先核对 Pages 自定义域名和 ESA 回源配置。开启代理时，公网 DNS 可直接返回边缘节点的 A 记录。

以下步骤仅供重新配置直连 GitHub Pages 时参考。

1. 在 GitHub 个人账户设置中验证 `be-young.top`，按 GitHub 给出的内容在阿里云添加 TXT 记录。
2. 打开仓库 `by-be-young/tutor-base` → Settings → Pages。
3. 在 Custom domain 填写 `staging-learn.be-young.top` 并保存。
4. 打开阿里云云解析 DNS → `be-young.top` → 解析设置 → 添加记录：

   | 字段 | 值 |
   | --- | --- |
   | 记录类型 | `CNAME` |
   | 主机记录 | `staging-learn` |
   | 解析请求来源 | 默认 |
   | 记录值 | `by-be-young.github.io` |
   | TTL | 默认或 10 分钟 |

5. 不要把记录值写成 `by-be-young.github.io/tutor-base`，DNS 记录不能包含路径。
6. DNS 生效并且 GitHub 证书签发后，在 Pages 设置中启用 Enforce HTTPS。
7. 不添加 `*.be-young.top` 泛域名记录，避免未使用子域被接管。

当前仓库只维护一个 Pages 站点。`main` 的 CI 通过后，`.github/workflows/deploy.yml` 自动构建并发布前端。
工作流读取 GitHub Pages 返回的 `base_path`：未绑定自定义域名时使用 `/tutor-base/`，绑定
`staging-learn.be-young.top` 后自动使用 `/`，不需要手工修改 Vite base。

当前站点使用以下构建变量。

```text
VITE_API_BASE_URL=https://staging-api.be-young.top/api/v1
```

## API 域名配置

在阿里云核对以下记录。

| 字段 | 值 |
| --- | --- |
| 记录类型 | `A` |
| 主机记录 | `staging-api` |
| 解析请求来源 | 默认 |
| 记录值 | `<云服务器公网 IPv4>` |
| TTL | 默认或 10 分钟 |

服务器复用现有 Nginx，通过 Certbot 为 `staging-api.be-young.top` 申请 TLS 证书并代理到只监听
`127.0.0.1:8080` 的 Java container。后端允许前端来源的配置示例如下。

```text
TUTOR_WEB_ALLOWED_ORIGINS=https://staging-learn.be-young.top
```

只允许完整的 HTTPS origin；不要填写裸域名、路径、尾随 `/` 或 `*`。

使用默认 `by-be-young.github.io` 地址只能做页面加载和基础接口检查。密码登录依赖服务端 Cookie，浏览器可能拦截
跨站 Cookie，因此完整验收必须使用 `https://staging-learn.be-young.top`。

## 验证命令

Windows PowerShell：

```powershell
Resolve-DnsName staging-learn.be-young.top -Type A
Resolve-DnsName staging-api.be-young.top -Type A
(Invoke-WebRequest https://staging-learn.be-young.top/).StatusCode
Invoke-RestMethod https://staging-api.be-young.top/api/v1/system/status
```

前端域名应能解析到可用节点，API A 记录指向云服务器。前端返回 HTTP 200，状态接口返回 `status: ok`。
