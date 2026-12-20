# 人工测试与审查报告（plugin-nav v1.0.0 审核整改）

> 对应 Halo 应用市场审核意见（2026-12-20）第 3、4 条与审核指南 `#41-功能与用户体验`、`#46-AI-辅助生成`。
> 测试环境：Halo 2.27.4（H2，Windows 本地，deployment 模式），插件制品 `build/libs/plugin-nav-1.0.0.jar`（493567 字节，sha256 `c3e18a2a99d6fa1b5b4ec0301b70b5a69c3ea75184a4e871a9ef2454de8a798d`），浏览器 Chrome 159.0.8154.58 Headless（CDP 自动化操作真实页面，非接口 mock）。
> 测试账号：`admin`（超级管理员）、`navtester`（普通用户，仅分配角色模板 `plugin-nav-role-manage`）、`navnobody`（普通用户，仅默认 `guest`，未分配本插件角色）。

## 1. 自动化单元测试

命令：`./gradlew test --offline`（JDK 21，Gradle 9.4）

| 测试类 | 用例数 | 失败 | 覆盖内容 |
|---|---|---|---|
| `NavPluginTest` | 2 | 0 | 插件注册/注销 `NavConfig` Scheme；命名空间归属断言（`eunsio.github.io` 不以 `run.halo` 开头、不以 `.halo.run` 结尾，Console API group 为 `console.api.eunsio.github.io`，主类包名非 `run.halo.*`） |
| `NavRenderTest` | 16 | 0 | 前台/后台渲染、占位符、页脚链接、拼音搜索键、徽标、favicon 开关；**站内内容分组**渲染与转义、空分组跳过、默认值与 1~50 校验、标题 24 字截断 |
| `RoleTemplateTest` | 2 | 0 | 解析 `extensions/role-template.yaml`：`session`/`export`/`html` 必须且仅授予 `list`，`state` 授予 `list`+`update`，不含 `*`/`create`/`patch`/`delete`；所有 `apiGroups` 以 `console.api.` 开头且不是 Halo 保留命名空间 |
| **合计** | **20** | **0** | |

## 2. 权限分配场景实测（审核意见第 3 条 + 第 4 条）

脚本通过 CDP 驱动 Chrome 真实登录（每个账号先 `Network.clearBrowserCookies` + `Storage.clearDataForOrigin` 再登录，并读取 `GET /apis/api.console.halo.run/v1alpha1/users/-` 校验当前会话身份，避免会话串号）。

### 2.1 准备：在 Console 为普通用户分配角色模板

1. `admin` 登录 → 创建普通用户 `navtester`、`navnobody`（`POST /apis/api.console.halo.run/v1alpha1/users`，均 200）。
2. `POST /apis/api.console.halo.run/v1alpha1/users/navtester/permissions` body `{"roles":["plugin-nav-role-manage"]}` → 200。
3. `GET /users/navtester/permissions` 返回角色模板 `plugin-nav-role-manage`，其规则已为新分组 `console.api.eunsio.github.io`。

### 2.2 `navtester`（非超级管理员，仅 `plugin-nav-role-manage`）

登录后 `GET /users/-` 返回 `name=navtester`，`role-names=["plugin-nav-role-manage"]`（确认不是超级管理员）。

| 检查项 | 结果 |
|---|---|
| `GET /apis/console.api.eunsio.github.io/v1alpha1/session` | **200** |
| `GET .../state` | **200**（`groups=11`，`settings.siteContent` 13 个字段完整回填） |
| `GET .../export` | **200**，`content-disposition: attachment; filename="nav-site.json"`，内容含 `"groups"` 与 `"siteContent"` |
| `GET .../html` | **200**，`text/html;charset=UTF-8`，含站内分组 `inner-group`，共 158 张卡片 |
| `PUT .../state`（合法配置） | **200** |
| 后台页 `/nav-admin?embed=1` | 标题 `导航后台`；`#catTabs .cat-tab` 11 个；`#groups .item` 10 条（当前「搜索引擎」分类）；**无**「无法读取导航配置」错误卡片；`#siteContentPanel` 存在且 `#scEnabled=true`、`#scPostsMax=12` |
| 后台界面改配置并保存 | 配置页把「最新文章」分组标题改为「普通用户保存测试」→ 点「保存」→ toast「已保存」→ 刷新 `/nav` 输出 `<h2 ...>普通用户保存测试</h2>`，证明写权限链路可用（测后已还原为「最新文章」） |
| Console 侧边栏 | 展开「工具」分组后可见「网址导航」菜单项（`/console/nav`） |
| **越权动词** | `DELETE /state` 403、`POST /state` 403、`PATCH /state` 403、`PUT /session` 403、`DELETE /session` 403、`PUT /export` 403、`DELETE /html` 403、`GET /apis/eunsio.github.io/v1alpha1/navconfigs/default` 403（扩展原生接口未授予该角色，符合最小权限） |
| `PUT /state` 非法配置（`maxTags=99`） | **400** `{"error":"站内内容分组最多显示条数需在 1~50 之间"}` |

### 2.3 `navnobody`（非超级管理员，未分配本插件角色）

登录后 `GET /users/-` 返回 `name=navnobody`，`role-names=["guest"]`。

| 检查项 | 结果 |
|---|---|
| `GET session / state / export / html` | **全部 403**（body：`Access Denied`） |
| `PUT state` | **403** |
| `/nav-admin?embed=1` | HTTP 403，页面标题「无权限访问」，正文「当前 Halo 账号没有「网址导航」管理权限，请联系管理员分配相应角色。」 |
| Console 侧边栏 | 无「网址导航」入口（菜单资源受 `plugin:plugin-nav:manage` 权限约束） |

### 2.4 匿名用户

| 检查项 | 结果 |
|---|---|
| `/nav-admin?embed=1` | HTTP 200 提示页，标题「请先登录 Halo 控制台」，正文含「前往 Halo 控制台」链接 |
| `GET session / state / export / html` | **302**（Halo 重定向到登录页） |
| `PUT state` | **403** |
| `/nav` | **200**，标题「网址导航」，158 张卡片（150 外部 + 8 站内），15 个分组 |

### 2.5 结论

审核意见第 3 条所述「角色模板只授予 `get`，无资源名 GET 按 `list` 鉴权导致 403」的根因已修复：`extensions/role-template.yaml` 现为

```yaml
rules:
  - apiGroups: ["console.api.eunsio.github.io"]
    resources: ["session", "export", "html"]
    verbs: ["list"]
  - apiGroups: ["console.api.eunsio.github.io"]
    resources: ["state"]
    verbs: ["list", "update"]
```

`RoleTemplateTest` 对上述规则做了自动化守护；非超级管理员账号的真实浏览器会话已实际验证后台页面可加载、可保存、可导出，未授权用户与匿名用户被正确拒绝。

## 3. 核心功能路径实测

### 3.1 站内内容导航（本次新增的差异化功能）

测试站点内容：已发布公开文章 3 篇（含新建的 `welcome-nav-guide`、`organize-content` 与原有 `hello-halo`）、独立页面 3 个（隐私政策 / 用户协议 / 关于）、分类 1 个（默认分类）、标签 1 个（Halo）。

| 检查项 | 结果 |
|---|---|
| `/nav` 末尾自动出现 4 个站内分组 | 最新文章 3、独立页面 3、内容分类 1、内容标签 1（`<section class="inner-group">`，卡片 `class="card inner"`） |
| 卡片链接 | `/archives/welcome-nav-guide`、`/archives/organize-content`、`/archives/hello-halo`、`/privacy-policy`、`/user-agreement`、`/about`、`/categories/default`、`/tags/halo`（均为站内相对路径，来自 `Post/SinglePage/Category/Tag.status.permalink`） |
| 只聚合「已发布 + 公开」内容 | 另建 `nav-demo-private`（`visible=PRIVATE`，已发布）与 `nav-demo-draft`（未发布草稿，`visible=PUBLIC`），刷新 `/nav` 两者均**未出现**（页面中「私密」「草稿」出现 0 次）；测试后已删除 |
| 新增内容立即生效 | 发布 `welcome-nav-guide` 后无需任何操作，`/nav` 最新文章数从 2 变为 3 |
| 删除内容立即消失 | 删除演示文章 `nav-demo-public` 后 `/nav` 中不再出现该链接 |
| 后台配置面板回填 | `#scEnabled=true`、四类开关均选中、标题默认「最新文章/独立页面/内容分类/内容标签」、条数 12/12/12/20 |
| 改标题 + 改条数 + 关闭「内容标签」并保存 | 保存后 `/nav` 分组变为「最近更新 1 / 独立页面 3 / 内容分类 2」，内容标签分组消失，未保存前显示「未保存」标记 |
| 关闭「把本站已发布的文章…聚合为导航分组」并保存 | `#scDetail` 变灰；`/nav` 只剩 150 张外部卡片、无站内分组 |
| 恢复默认并保存 | `/nav` 恢复「最新文章 3 / 独立页面 3 / 内容分类 1 / 内容标签 1」，158 张卡片 |
| 服务端校验 | 标题 >20 字 → 400「站内内容分组标题…过长（最多 20 字）」；`maxTags=51` → 400「站内内容分组最多显示条数需在 1~50 之间」；`maxPosts=0` 视为未填写 → 归一为默认 12 |
| 搜索兼容 | 前台搜索 `halo` 命中「最新文章 3 + 内容标签 1」；搜索不存在词显示「没有找到相关站点」空状态；清空后 15 个分组全部恢复 |
| 导出兼容 | `GET /export` 的 JSON 含 `settings.siteContent`；`GET /html` 下载的静态页含站内分组 |

### 3.2 配置校验与乐观锁

| 用例 | 结果 |
|---|---|
| 站点链接 `javascript:alert(1)` | 400「站点「百度」的链接不合法（需以 http:// 或 https:// 开头）」 |
| 站点图标 `data:text/html;base64,…` | 400「站点「百度」的图标地址不合法（需为 http://、https:// 或 png/jpeg/webp/gif 的 data:image/ 地址）」 |
| 网站 Logo `javascript:alert(1)` | 400「网站 Logo 地址不合法…」 |
| 页面标题 61 字 / 页脚 501 字 | 400「页面标题过长（最多 60 字）」/「页脚文字过长（最多 500 字）」 |
| 分类名 21 字 / 站点名 41 字 | 400（名称过长） |
| 关闭全部搜索引擎 | 400「至少开启一个搜索引擎」 |
| 空 body / `settings:null` | 400「至少保留一个分类」 |
| 重复分类 id | 自动重新生成 id（200，不冲突） |
| 使用旧 `rev` 保存 | 409 `{"error":"配置已被其他页面更新，请刷新后重试","state":{…}}` |
| 多次非法保存后 | 配置保持原值（`rev` 仅随成功保存递增） |

### 3.3 生命周期（安装 / 启用 / 禁用 / 卸载 / 重装）

| 步骤 | 结果 |
|---|---|
| 上传 `plugin-nav-1.0.0.jar` 安装（Console 插件上传接口） | 200，插件对象创建，字段 `logo/homepage/repo/issues/license/description` 为新版内容 |
| 启用 | 200；日志 `io.github.eunsio.nav.NavPlugin` 启动，索引前缀 `/registry/eunsio.github.io/navconfigs`；`/nav` 200 |
| 禁用 | `/nav`、`/nav-admin` 均 404；重新启用后 `/nav` 恢复 200，配置保留 |
| 卸载（删除插件对象） | 插件对象删除，`/nav` 404；客户端重启后插件目录干净，无残留 |
| 重新安装 + 启用 | 200；自动按 `extensions/nav-config.yaml` 重建 11 分类 150 站点与默认 `siteContent`；`/nav` 200，158 张卡片 |

## 4. 安全自查

- [x] 不再使用 `run.halo.*` Java 包名与 `*.halo.run` 自定义资源 group；模型 group 为开发者自有 `eunsio.github.io`，Console API group 为 `console.api.eunsio.github.io`。
- [x] Console 接口鉴权完全交给 Halo RBAC（端点自身只做登录态判断，不绕过权限）；未登录 GET 由 Halo 重定向登录页，PUT 返回 403。
- [x] 角色模板最小权限：无 `*`、无 `create/patch/delete`，仅 `list` 与 `update`，且 `apiGroups` 限定为本插件 Console 组。
- [x] `/nav-admin` 页面入口对已登录但无权限用户返回 403 提示页，而非只靠前端隐藏；Console 菜单入口受 `plugin:plugin-nav:manage` 约束。
- [x] 输出转义：`NavRender` 对标题、名称、URL、搜索键均 `esc`/`escAttr`；单测覆盖 `<script>` 注入转义。
- [x] URL/图片校验：仅允许 `http(s)://` 与 `png/jpeg/webp/gif` 的 `data:image/`；拒绝 `javascript:`、SVG、`data:text/html`；图片上限 300KB。
- [x] 站内内容链接全部来自 Halo 自身 `status.permalink` 或站内相对路径兜底（`/archives/`、`/pages/`、`/categories/`、`/tags/`），不拼接用户输入 URL。
- [x] 站内聚合只读已发布且公开的内容，不泄露私密文章、草稿、回收站内容（已实测）。
- [x] 无自建统计/埋点；唯一第三方请求 favicon.im 默认关闭并在 README 与后台提示中披露。
- [x] 卸载/重装后无残留 JAR（此前在 Windows 下卸载时文件被占用导致删除失败，是本地测试进程持有 JAR 句柄所致，重启客户端后正常清理；重复验证通过）。

## 5. AI 辅助生成范围与人工审查（审核指南 `#46`）

| 范围 | 说明 |
|---|---|
| AI 参与内容 | 初始代码骨架、预置 150 站点清单、部分测试用例与文档初稿由 AI 辅助生成。 |
| 人工审查动作 | 逐条对照审核指南自查；对本报告第 2~4 节所有场景在真实 Halo 2.27.4 上实际操作并记录结果；对 AI 生成的校验、渲染、权限规则逐项核对 Halo 源码（`RequestInfoFactory`/`RbacRequestEvaluation`/`CustomEndpoint`）后修正；删除未使用的代码与旧命名空间残留。 |
| 已知修正 | ① 包名/命名空间从 `run.halo.nav`/`nav.halo.run` 迁至 `io.github.eunsio.nav`/`eunsio.github.io`；② 角色模板动词 `get` → `list`（根因：Halo 无资源名 GET 按 `list` 鉴权）；③ 新增站内内容导航作为实质差异化功能；④ 修正预置数据与 README 描述不一致处。 |
| 责任声明 | 开发者对插件全部代码、预置数据、文案与截图承担完整责任；预置站点清单为公开常用站点，图标统一使用名称首字母徽标，不内嵌第三方受版权保护的图标资源。 |

## 6. 复现步骤（供审核复核）

1. 在 Halo 2.27.4 安装并启用 `plugin-nav-1.0.0.jar`，访问 `/nav`，滚动到底部可见 4 个站内内容分组。
2. 在 Console「用户 → 角色」中新建/分配角色模板「管理网址导航（`plugin-nav-role-manage`）」给一个非超级管理员账号。
3. 用该账号登录 `/console/` → 左侧「工具 → 网址导航」，页面应正常显示分类与站点列表；切到「配置」标签页应看到「站内内容导航」面板并能保存。
4. 用未分配角色的普通用户访问 `/nav-admin`，应显示「无权限访问」，直接请求 `/apis/console.api.eunsio.github.io/v1alpha1/state` 应返回 403。
5. 未登录访问 `/nav-admin` 显示「请先登录 Halo 控制台」，访问 `/nav` 正常。
