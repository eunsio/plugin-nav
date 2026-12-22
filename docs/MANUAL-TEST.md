# 人工测试与审查报告（plugin-nav v1.0.0 审核整改 + 后台 UI 重构 + 导航模式切换）

> 对应 Halo 应用市场审核意见（2026-12-20）第 3、4 条与审核指南 `#41-功能与用户体验`、`#46-AI-辅助生成`；另含 2026-12-21 后台重构为 Halo Console 原生页面的验证记录（见第 7 节）与 2026-12-23「常规导航 / 站内导航」模式切换的验证记录（见第 8 节）。
> 测试环境：Halo 2.27.4（H2，Windows 本地，deployment 模式），插件制品 `build/libs/plugin-nav-1.0.0.jar`（486499 字节，sha256 以 `sha256sum build/libs/plugin-nav-1.0.0.jar` 为准），浏览器 Chrome 159.0.8154.58 Headless（CDP 自动化操作真实页面，非接口 mock）。
> 测试账号：`admin`（超级管理员）、`navtester`（普通用户，仅分配角色模板 `plugin-nav-role-manage`）、`navnobody`（普通用户，仅默认 `guest`，未分配本插件角色）。

## 1. 自动化单元测试

命令：`./gradlew test --offline`（JDK 21，Gradle 9.4）

| 测试类 | 用例数 | 失败 | 覆盖内容 |
|---|---|---|---|
| `NavPluginTest` | 2 | 0 | 插件注册/注销 `NavConfig` Scheme；命名空间归属断言（`eunsio.github.io` 不以 `run.halo` 开头、不以 `.halo.run` 结尾，Console API group 为 `console.api.eunsio.github.io`，主类包名非 `run.halo.*`） |
| `NavRenderTest` | 16 | 0 | 前台渲染、占位符、页脚链接、拼音搜索键、徽标、favicon 开关；**站内内容分组**渲染与转义、空分组跳过、默认值与 1~50 校验、标题 24 字截断；**导航模式**：常规/站内面板分开输出、有站内内容时显示切换控件、无站内内容时隐藏切换控件 |
| `RoleTemplateTest` | 2 | 0 | 解析 `extensions/role-template.yaml`：`session`/`export`/`html` 必须且仅授予 `list`，`state` 授予 `list`+`update`，不含 `*`/`create`/`patch`/`delete`；所有 `apiGroups` 以 `console.api.` 开头且不是 Halo 保留命名空间 |
| **合计** | **20** | **0** | |

UI 单元测试：`cd ui && pnpm test:unit`（Node 22 内置测试运行 `tests/nav-utils.test.ts`）共 12 项全部通过，覆盖首字/图标域名推导、URL 与图片校验、搜索引擎逐项校验、站内内容默认值与 1~50 校验、`normalizeSpec` 补齐空 id、`parseFooterLinks` 中文标点截断、`checkImageFile` 图片类型/大小、`parseSiteCount`/`formatTime`、`validateSpec` 各分支与 `syncSpecInPlace` 保留对象引用。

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
| `GET .../html` | **200**，`text/html;charset=UTF-8`，含站内分组 `inner-group` 与 `#webPanel` / `#sitePanel` 两个模式面板，共 143 张卡片 |
| `PUT .../state`（合法配置） | **200** |
| 后台页 `/console/nav` | 页面标题「网址导航」；三个标签页「站点 150 / 配置 / 预览」；分类胶囊 11 个；当前分类行 `.nav-row` 10 条；底部保存条显示「已保存」；**无**加载失败提示 |
| 后台界面改配置并保存 | 「配置」标签页把「最新文章」分组标题改为「普通用户保存测试」→ 点底部保存条「保存」→ toast「已保存」→ 刷新 `/nav` 输出 `<h2 ...>普通用户保存测试</h2>`，证明写权限链路可用（测后已还原为「最新文章」） |
| Console 侧边栏 | 「工具」分组下可见「网址导航」菜单项（`/console/nav`），点击进入原生插件页面 |
| **越权动词** | `DELETE /state` 403、`POST /state` 403、`PATCH /state` 403、`PUT /session` 403、`DELETE /session` 403、`PUT /export` 403、`DELETE /html` 403、`GET /apis/eunsio.github.io/v1alpha1/navconfigs/default` 403（扩展原生接口未授予该角色，符合最小权限） |
| `PUT /state` 非法配置（`maxTags=99`） | **400** `{"error":"站内内容分组最多显示条数需在 1~50 之间"}` |

### 2.3 `navnobody`（非超级管理员，未分配本插件角色）

登录后 `GET /users/-` 返回 `name=navnobody`，`role-names=["guest"]`。

| 检查项 | 结果 |
|---|---|
| `GET session / state / export / html` | **全部 403**（body：`Access Denied`） |
| `PUT state` | **403** |
| `/console/nav` | 直接访问该路由由 Halo 前端路由守卫与权限拦截，不渲染导航页面（接口 403）；侧边栏无「网址导航」菜单 |
| Console 侧边栏 | 无「网址导航」入口（菜单资源受 `plugin:plugin-nav:manage` 权限约束） |

### 2.4 匿名用户

| 检查项 | 结果 |
|---|---|
| `/console/nav` | 重定向到 Console 登录页（未登录不可进入） |
| `GET session / state / export / html` | **302**（Halo 重定向到登录页） |
| `PUT state` | **403** |
| `/nav` | **200**，标题「网址导航」，143 张卡片（135 外部 + 8 站内，示例站点调整后），常规 10 个分组在 `#webPanel`、4 个站内分组在 `#sitePanel` |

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
| `/nav` 的「站内导航」面板出现 4 个站内分组 | 最新文章 3、独立页面 3、内容分类 1、内容标签 1（位于 `#sitePanel` 内，`<section class="inner-group">`，卡片 `class="card inner"`）；常规站点在 `#webPanel` 内，两个面板分开显示，由顶部切换控件控制 |
| 卡片链接 | `/archives/welcome-nav-guide`、`/archives/organize-content`、`/archives/hello-halo`、`/privacy-policy`、`/user-agreement`、`/about`、`/categories/default`、`/tags/halo`（均为站内相对路径，来自 `Post/SinglePage/Category/Tag.status.permalink`） |
| 只聚合「已发布 + 公开」内容 | 另建 `nav-demo-private`（`visible=PRIVATE`，已发布）与 `nav-demo-draft`（未发布草稿，`visible=PUBLIC`），刷新 `/nav` 两者均**未出现**（页面中「私密」「草稿」出现 0 次）；测试后已删除 |
| 新增内容立即生效 | 发布 `welcome-nav-guide` 后无需任何操作，`/nav` 最新文章数从 2 变为 3 |
| 删除内容立即消失 | 删除演示文章 `nav-demo-public` 后 `/nav` 中不再出现该链接 |
| 后台配置面板回填 | `#scEnabled=true`、四类开关均选中、标题默认「最新文章/独立页面/内容分类/内容标签」、条数 12/12/12/20 |
| 改标题 + 改条数 + 关闭「内容标签」并保存 | 保存后 `/nav` 分组变为「最近更新 1 / 独立页面 3 / 内容分类 2」，内容标签分组消失，未保存前显示「未保存」标记 |
| 关闭「把本站已发布的文章…聚合为导航分组」并保存 | 配置页站内内容四行变灰（`.nav-sc-rows.is-off`）；`/nav` 只剩 150 张外部卡片、无站内分组，且顶部模式切换控件隐藏（`#modes[hidden]`） |
| 恢复默认并保存 | `/nav` 站内导航模式恢复「最新文章 3 / 独立页面 3 / 内容分类 1 / 内容标签 1」，共 143 张卡片，切换控件恢复显示 |
| 服务端校验 | 标题 >20 字 → 400「站内内容分组标题…过长（最多 20 字）」；`maxTags=51` → 400「站内内容分组最多显示条数需在 1~50 之间」；`maxPosts=0` 视为未填写 → 归一为默认 12 |
| 搜索兼容 | 常规导航模式下搜索 `halo` 只过滤 `#webPanel`，不存在时提示「没有找到相关站点」；站内导航模式下搜索 `halo` 命中「最新文章 3 + 内容标签 1」共 4 张卡片，不存在时提示「没有找到相关内容」；清空后当前模式的分组全部恢复 |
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
| 禁用 | `/nav` 返回 404，Console 菜单与 `/console/nav` 入口消失；重新启用后 `/nav` 恢复 200，配置保留 |
| 卸载（删除插件对象） | 插件对象删除，`/nav` 404；客户端重启后插件目录干净，无残留 |
| 重新安装 + 启用 | 200；自动按 `extensions/nav-config.yaml` 重建 11 分类 150 站点与默认 `siteContent`；`/nav` 200，143 张卡片（无站内内容时切换控件隐藏） |

## 4. 安全自查

- [x] 不再使用 `run.halo.*` Java 包名与 `*.halo.run` 自定义资源 group；模型 group 为开发者自有 `eunsio.github.io`，Console API group 为 `console.api.eunsio.github.io`。
- [x] Console 接口鉴权完全交给 Halo RBAC（端点自身只做登录态判断，不绕过权限）；未登录 GET 由 Halo 重定向登录页，PUT 返回 403。
- [x] 角色模板最小权限：无 `*`、无 `create/patch/delete`，仅 `list` 与 `update`，且 `apiGroups` 限定为本插件 Console 组。
- [x] 后台为 Console 原生路由，菜单与路由均受 `plugin:plugin-nav:manage` 权限约束；接口层对未授权用户返回 403，不依赖前端隐藏。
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

1. 在 Halo 2.27.4 安装并启用 `plugin-nav-1.0.0.jar`，访问 `/nav`，点击搜索栏下方的「站内导航」即可看到 4 个站内内容分组（默认显示「常规导航」的外部站点）。
2. 在 Console「用户 → 角色」中新建/分配角色模板「管理网址导航（`plugin-nav-role-manage`）」给一个非超级管理员账号。
3. 用该账号登录 `/console/` → 左侧「工具 → 网址导航」，页面应正常显示分类胶囊与站点列表；切到「配置」标签页应看到「站内内容导航」面板并能保存。
4. 用未分配角色的普通用户登录 Console，侧边栏无「网址导航」入口，直接请求 `/apis/console.api.eunsio.github.io/v1alpha1/state` 应返回 403。
5. 未登录访问 `/console/nav` 会被重定向到 Console 登录页，访问 `/nav` 正常。


## 7. 后台 UI 重构验证（2026-12-21，第八轮）

后台由 iframe 嵌入的手写单页（`/nav-admin` + `web/admin.html`）重构为 Halo Console 原生插件页面（`ui/` 模块，`definePlugin` 注册 `/console/nav` 路由与「工具」分组菜单）。验证环境同上，`admin` 登录 Chrome 159 Headless，通过 CDP 在真实页面操作；每轮先读取 `GET /apis/console.api.eunsio.github.io/v1alpha1/state` 备份原始配置，测后按备份恢复（最终 `rev=20`，标题「网址导航」、11 分类 / 150 站点）。

### 7.1 构建与单元测试

| 检查项 | 结果 |
|---|---|
| `cd ui && pnpm build` | 通过：`main.Cx_dNFcY.js` 3.10 kB、`chunks/NavAdminView.BawJiUUH.js` 53.49 kB、`assets/index.CaFh06pS.css` 17.38 kB；仅提示 `vue provider 3.5.47 vs Halo host 3.5.41 (best-effort)`，非错误 |
| `cd ui && pnpm test:unit` | 12 项全部通过（纯函数：规范化、校验、页脚链接、图片校验等） |
| `./gradlew clean build --offline` | 成功（Java 20 项 + UI 12 项测试通过），JAR 含 `ui/main.*.js`、`ui/chunks/NavAdminView.*.js`、`ui/assets/*.css`、`ui/ui-plugin.json`、`web/nav.html`，**不含** `web/admin.html` |

### 7.2 风格与结构对齐（浏览器实测）

| 检查项 | 结果 |
|---|---|
| 菜单入口 | 侧边栏「工具」分组下出现「网址导航」（`group: 'tool'` 并入宿主原生分组），图标为与 Logo 同款的内联 SVG |
| 页面骨架 | `VPageHeader`（标题「网址导航」+ 右上「打开导航页」按钮，高度 56px、白底、padding 8px 16px）与宿主 `/console/settings` 一致；内容容器 ≥768px 时 `margin: 16px`、`gap: 12px` |
| 标签页 | `VTabs type="outline"` 三项「站点 150 / 配置 / 预览」，底条 `rgb(243 244 246)`（宿主同款），激活项白底圆角 2px、padding 4px 24px |
| 卡片/列表 | 全部使用宿主 `VCard`（`--p-0` 卡片体）、`VEntityContainer`（`divide-y` 行分隔）、`VEntity`（hover 浅灰、`entity-start/end` 布局）；主按钮取自宿主 `.btn-primary`，底色 `rgb(76, 203, 160)`（当前主题主色） |
| 主题变量 | `.nav-page` 使用 `--colors-primary` / `--colors-danger` / `--borderRadius-base`，切主题色时自动跟随 |
| 表单控件 | 输入框 36px 高 / 文字 14px / 边框 `1px solid rgb(209, 213, 219)` / 圆角 4px（与宿主设置页 FormKit 输入框量测值一致）；列表行内输入框 32px / 13px 紧凑版；修复了宿主 preflight 用 `input[type=text]{border-style:none}` 抹掉插件输入框边框的问题（规则加 `.nav-page` 前缀 + `border-width/style/color` 长写法） |
| 窄屏（390×844） | 站点页与配置页均无横向溢出（`scrollWidth == innerWidth == 390`），两端截图留档 |

### 7.3 交互路径实测（无控制台 error / warning）

| 路径 | 结果 |
|---|---|
| 分类胶囊切换 | 点击「购物生活」→ 列表 15 行、分类名回填「购物生活」；点击无刷新 |
| 行内编辑 + 保存 | 改站点名为「百度一下」→ 保存条变「有未保存的修改」→ 点「保存」→ toast「已保存」→ `GET /state` 返回 `rev=18`、首项名称已更新 |
| 编辑模式批量 | 「编辑」→ 全选 10 项 → 「禁用」→ 10 行出现「已禁用」标签 → 退出编辑 → 「放弃修改」→ 回到原值（`rev` 不再增长） |
| 新增站点 | 点「新增站点」→ 新行聚焦名称输入框（值「新站点」）；删除弹窗出现「确定删除站点「临时测试站点」？」→ 取消后弹窗关闭 |
| 更多设置手风琴 | 同一时刻仅展开一行；图标地址 / 取图标域名 / 自定义首字 / 徽标底色（44×32 色块）/ 首字颜色字段均正常，上传按钮可点 |
| 配置页 | 5 张卡片「基本信息 / 网站 Logo / 搜索引擎 / 站内内容导航 / 数据」；站内内容条数输入 `999` 被夹到 `50`；总开关关闭后 4 行变灰（`.nav-sc-rows.is-off`） |
| 搜索引擎编辑 | 展开后 4 个引擎行，首个带「默认」标签；可上移/下移/删除，校验错误行有红框与提示 |
| 预览实时同步 | 改标题为「我的导航站」→ 切预览 → iframe 标题同步；不切 Tab 再改为「我的导航站2」→ iframe 立即同步（修复了 `postMessage` 传 Vue 响应式代理导致 `DataCloneError` 的问题，改为传纯对象，发送 `title/footer/logo/showClock/showModes`） |
| 导出 | 导出 JSON 下载 `nav-site.json`、导出 HTML 下载 `index.html`，toast 提示正确 |
| 409 冲突 | 另一会话推进 `rev` 后保存 → 弹窗「配置已更新…是否重新加载最新配置？」→ 点「重新加载」→ 页面回到最新配置，保存条显示「已保存」 |
| 离开保护 | dirty 时点侧栏「文章」→ 弹窗「放弃未保存的修改？」；「留在本页」停留在 `/console/nav`；`Ctrl+S` 触发保存并清 dirty |
| 分类批量 | 「编辑」分类 → 胶囊变复选框 → 全选 11 个（`indeterminate` 状态正常）→ 禁用 2 个 toast「已禁用 2 个分类，保存后生效」→ 删除弹窗「确定删除选中的 1 个分类及其中的 15 个站点？」→ 取消；「新建分类」新增第 12 个并聚焦分类名 |
| 复制/移动弹窗 | 选 2 个站点 → 「复制」→ 弹窗列出 11 个分类、默认选中当前分类 → 选「购物生活」确认 → toast「已复制 2 个站点到「购物生活」」→ 该分类由 15 行变 17 行、末尾为「百度 副本」「必应 副本」 |
| 排序 | 上下移按钮生效；HTML5 拖拽（`DragEvent` + `DataTransfer`）同分类拖到首行前 → `Google` 移到第 1 位、行带 `nav-drop-before` 高亮；拖到分类末尾生效；拖拽手柄 `draggable="true"` |
| 分类恢复 | 每次测试后「放弃修改」或按备份恢复，最终 `rev=20`、11 分类 / 150 站点、首项「百度」 |

### 7.4 截图

`docs/screenshots/03-console-admin.png`（站点标签页）、`04-admin-config.png`（配置标签页「站内内容导航」与数据导出）已替换为新后台实拍，`deploy/store-assets/` 同步。

## 8. 导航模式切换验证（2026-12-23，第九轮）

需求：把「常规导航（外部站点）」与「站内导航（站内内容）」分开显示，并让访客自行切换导航模式。实现方式：`NavRender` 把两类分组分别输出到 `#webPanel` / `#sitePanel`，搜索栏下方新增 `.mode-switch`（`role="tablist"`，两个 `role="tab"` 按钮），访客选择存 `localStorage['nav-mode']`。验证环境同上，CDP 在真实 Chrome 中操作 `/nav` 与 `/console/nav`，测后配置未改动（`rev=23`，站内内容仍开启）。

### 8.1 构建与单元测试

| 检查项 | 结果 |
|---|---|
| `./gradlew clean build --offline` | BUILD SUCCESSFUL；Java 20 项通过（`NavRenderTest` 16 / `NavPluginTest` 2 / `RoleTemplateTest` 2），UI 12 项通过；JAR 486499 字节，sha256 `23a24025b58260f7072f199c0a3d62309afcb189353c484abfc73f2b1547c0ea` |
| 新增 Java 测试 | `renderPageAppendsSiteContentGroups` 扩充：断言 `#webPanel` 在 `#sitePanel` 之前、外部站点在 `#webPanel` 内、站内链接在 `#sitePanel` 内、有站内内容时 `#modes` 不带 `hidden`、默认 `aria-selected="true"` 在常规导航、站内面板默认 `hidden`；新增 `renderPageHidesModeSwitchWhenNoSiteContent`：无站内内容时 `#modes` 带 `hidden` |

### 8.2 前台交互实测（15 项断言全部通过，控制台 0 error / warning，唯一 404 为 Halo 自身 `/favicon.ico`）

| 路径 | 结果 |
|---|---|
| 首次访问（清空 `localStorage`） | `#modes` 可见；「常规导航」`aria-selected="true"`、「站内导航」`false`；`#webPanel` 可见（10 个分组 / 135 张卡片），`#sitePanel.hidden === true`（4 个分组 / 8 张卡片）；`tabindex` 为 `0,-1` |
| 点击「站内导航」 | 面板切换：`#webPanel.hidden`、`#sitePanel` 可见；`localStorage['nav-mode'] = 'site'`；`tabindex` 变 `-1,0`；标题依次为「最新文章 / 独立页面 / 内容分类 / 内容标签」 |
| 刷新页面 | 仍停留在站内导航模式（`aria-selected="true"`、`#sitePanel` 可见） |
| 站内模式搜索 `halo` | 只过滤 `#sitePanel`：2 个分组可见（最新文章 3 张 + 内容标签 1 张，共 4 张卡片命中），空状态隐藏 |
| 站内模式搜索不存在词 | 空状态显示且文案为「没有找到相关内容」 |
| 切回「常规导航」并搜索 `github` | 只过滤 `#webPanel`：1 张卡片命中；不存在时文案为「没有找到相关站点」 |
| 键盘操作 | 焦点在「常规导航」按 `→` 切到站内导航且焦点移到「站内导航」，按 `←` 切回；均写入 `localStorage` |
| 样式量测 | `.mode-switch` 234×40、圆角 13px、白底；激活按钮 112×32、圆角 10px、主色底白字（`rgb(59, 91, 253)` / `#fff`）；未激活文字 `rgb(139, 145, 156)`；页面无横向溢出 |
| 深色模式 | 切换控件随主题变量变化，两种模式截图留档（`mode-04-web-dark.png` / `mode-05-site-dark.png`） |
| 窄屏 390×844 | 无横向溢出（`scrollWidth 375 ≤ innerWidth 390`），切换控件 214×38 完整可见 |

### 8.3 后台联动实测

| 路径 | 结果 |
|---|---|
| 预览标签页 | iframe 内 `#modes` 可见，默认常规导航（iframe 内不读取也不写访客 `nav-mode`） |
| 在预览 iframe 内点「站内导航」 | iframe 内成功切到站内面板，后台页面的 `localStorage['nav-mode']` 前后不变（`web` → `web`） |
| 配置页关闭「启用站内内容导航」开关（未保存） | 切回预览：`#modes.hidden === true`、`#webPanel` 可见、`#sitePanel.hidden === true`、常规导航选中——`postMessage` 的 `showModes` 实时生效 |
| 重新打开开关 | 预览恢复显示切换控件，`#modeSite.disabled === false` |
| 点「放弃修改」 | `GET /state` 返回 `siteContent.enabled === true`（配置未被测试改动） |

### 8.4 截图

`docs/screenshots/01-front-nav.png`（常规导航模式，顶部可见「常规导航 / 站内导航」切换控件）、`02-front-site-content.png`（站内导航模式）已重拍为 1414×900，`deploy/store-assets/` 同步。
