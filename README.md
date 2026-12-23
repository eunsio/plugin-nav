# plugin-nav（网址导航 Halo 插件）

[![Release](https://img.shields.io/github/v/release/in12s/plugin-nav)](https://github.com/in12s/plugin-nav/releases)
[![License](https://img.shields.io/github/license/in12s/plugin-nav)](LICENSE)

Halo 2.27+ 网址导航插件：把常用网址导航站搬进 Halo，站点、分类、搜索引擎与外观配置保存在 Halo 自定义模型中，并自动把**当前站点已发布的文章、独立页面、分类与标签**聚合为导航分组，与常规站点分成「常规导航 / 站内导航」两种模式由访客切换——让导航页同时成为站内内容入口，而不是一份与站点内容割裂的外链清单。外观可在后台「主题」标签页 DIY（12 套模板 + 6 色 + 圆角/卡片/密度/列数/最大宽度/背景/字体/动效/搜索框/默认深浅/访客覆盖开关，左侧调参、右侧所见即所得实时预览）。安装官方插件 **AI Foundation**（`>=1.4.0 & <2.0.0`，可选）后，还可在后台输入一句提示词，由 AI 生成「分类 + 站点」草稿，勾选后一键应用到导航；也可以在「主题」标签页输入一句描述（如「深色科技风，亮青主色，点阵背景，等宽字体，直角卡片」），让 AI 生成/调整导航样式并立即刷新预览，支持多轮追问与一键撤销。

- 前台导航页：`/nav`（公开访问）
- 后台管理：Console 左侧菜单 **工具 → 网址导航**（Halo 原生插件页面，路径 `/console/nav`，复用 Console 的组件、配色与主题变量）
- 数据存储：Halo 自定义模型 `eunsio.github.io/v1alpha1 NavConfig` 的 `default` 对象
- 首次启用时自动创建一份中性预置配置（11 个分类、150 个常用站点、4 个搜索引擎），可在后台任意修改
- **站内内容导航**（默认开启）：自动读取本站已发布且公开的 Post / SinglePage / Category / Tag，按「最新文章」「独立页面」「内容分类」「内容标签」分组显示在 `/nav` 的「站内导航」模式下（与「常规导航」分开，顶部一键切换、按浏览器记忆），卡片直接指向站内永久链接；后台「配置 → 站内内容导航」可逐类开关、改分组标题、限制每类条数
- **主题 DIY**（v1.2.0）：后台「主题」标签页可自定义导航页外观——12 套模板（晨雾蓝 / 薄荷青 / 森林绿 / 藕荷紫 / 暖桃橙 / 暖沙米 / 暮光粉 / 石墨灰 / 纸白极简 / 夜航深蓝 / 霓虹赛博 / 暖木阅读）一键套用，再逐项微调浅/深色各 3 色、圆角、卡片样式、密度、宽屏列数、最大宽度、背景（渐变/纯色/网格/点阵）、字体（默认/衬线/圆体/等宽）、动效、搜索框、默认深浅与「是否允许访客在本机覆盖配色」；右侧内嵌实时预览，保存后 `/nav`、导出的 JSON 与 HTML 同步生效；旧配置（无 `theme`）继续按默认主题渲染
- **AI 生成主题**（v1.3.0，可选，依赖 AI Foundation）：后台「主题」标签页顶部的「AI 生成样式」面板，参考应用市场「登录工坊」的 AI 设计交互——输入样式描述（或点示例：清爽浅色 / 深色科技 / 暖色阅读 / 色调微调）→ 默认语言模型只返回需要改动的样式字段（如主色、背景、圆角、卡片样式、字体、默认深浅等）→ 服务端白名单清洗并合并到当前主题 → 自动应用到本地草稿并实时刷新右侧预览 → 底部「保存」才落库；可继续追问微调（自动带入最近对话历史）、可「撤销上次 AI 调整」；配色对比度不足（主色/背景 < 4.5:1）时自动让模型修正一次，仍不足则给出警告而不阻断；AI 只能改白名单样式参数（`preset` 与「允许访客覆盖」不由 AI 改动），不接受任意 CSS/HTML/脚本/`url()`；未安装 AI Foundation 或未配置默认模型时给出明确引导，不影响其它 DIY 控件
- **AI 创作**（可选，依赖 AI Foundation）：后台「AI 创作」标签页输入提示词（如「整理一批常用的 AI 工具网站，覆盖对话助手、AI 绘画、AI 编程与办公提效」），选择分类数量（1~12）与每分类站点数（1~60）、应用方式（追加 / 合并同名 / 替换全部），AI 返回结构化草稿后可在草稿里逐条勾选、删除，再点「应用到站点」进入本地草稿，最后仍需在底部点「保存」才会写入数据库；未安装 / 未启用 AI Foundation 或未配置默认语言模型时页面给出明确提示，不影响导航的其他功能

## 构建

要求：JDK 21、Node.js 22+、pnpm。

```bash
cd plugin-nav
./gradlew build          # Windows: gradlew.bat build
```

产物：`build/libs/plugin-nav-1.3.0.jar`（已包含 UI 资源、`extensions/` 预置对象与 pinyin4j 依赖；AI Foundation API 为 `compileOnly`，不打进 JAR）。

其他常用任务：

```bash
./gradlew test           # Java 单元测试（NavRenderTest / NavPluginTest / RoleTemplateTest / NavAi*Test / NavThemeTest / NavAiTheme*Test）
./gradlew haloServer     # 需要本地 Docker，自动起 Halo 联调
```

## 界面截图

前台导航页 `/nav`（顶部：Logo、时钟、搜索框、**常规导航 / 站内导航** 切换控件；当前为「常规导航」模式，11 个分组共 150 个常用站点）：

![前台导航页](docs/screenshots/01-front-nav.png?v=20261224)

前台 `/nav` 切到「站内导航」模式：**站内内容导航**（自动聚合本站已发布公开的文章、独立页面、分类与标签）：

![前台站内内容分组](docs/screenshots/02-front-site-content.png?v=20261224)

Console 原生后台（菜单「工具 → 网址导航」），五个标签页「站点 / 配置 / 主题 / 预览 / AI 创作」：

![Console 后台](docs/screenshots/03-console-admin.png?v=20261224)

「配置」标签页（基本信息、网站 Logo、搜索引擎、站内内容导航、数据导出）：

![后台配置页](docs/screenshots/04-admin-config.png?v=20261224)

「AI 创作」标签页（需安装并启用 AI Foundation 并配置默认语言模型）：输入提示词与数量、选择应用方式，生成的「分类 + 站点」草稿可逐条勾选，点「应用到站点」后进入草稿并提示点击保存生效：

![AI 创作标签页](docs/screenshots/05-ai-creation.png?v=20261224)

「主题」标签页：左侧 12 套模板 + 配色/形状与布局/背景与字体/模式与开关，右侧实时预览（图中套用「藕荷紫」模板）：

![主题 DIY 标签页](docs/screenshots/06-theme-diy.png?v=20261224)

「主题」标签页顶部的「AI 生成样式」面板（v1.3.0）：输入提示词让 AI 生成/调整导航样式，结果自动应用到草稿并刷新右侧预览，显示改动清单与用量，可撤销、可继续追问：

![AI 生成主题](docs/screenshots/07-theme-ai.png?v=20261224)

## 安装到 Halo

1. 在 [Releases](https://github.com/in12s/plugin-nav/releases) 下载最新 `plugin-nav-1.3.0.jar`，在 Halo 2.27+ 的 Console →「插件」→ 上传安装并启用。
   - 如需使用「AI 创作 / AI 生成主题」，再安装并启用官方插件 [AI Foundation](https://github.com/halo-dev/plugin-ai-foundation) `>=1.4.0 & <2.0.0`，在 AI Foundation 中配置一个支持结构化输出的语言模型并设为默认语言模型；未安装时本插件其他功能完全不受影响（`plugin.yaml` 中声明为可选依赖 `ai-foundation?`，并在应用市场标注推荐搭配应用）。
2. 启用后访问：
   - 前台：`http://<你的站点>/nav`
   - 后台：Console 左侧菜单「工具 → 网址导航」；也可以登录 Console 后直接打开 `http://<你的站点>/console/nav`。
3. 首次启用会由 Halo 创建预置 `NavConfig/default`（带 `halo.run/do-not-overwrite: "true"` 标签，插件重启/升级不会覆盖你在后台改过的配置）。

> 如果 Console 左侧菜单里没看到「工具 → 网址导航」，把侧边栏向下滚动即可（它排在「系统」分组下面）。

## 功能特性

| 能力 | 说明 |
|---|---|
| 数据存储 | Halo 自定义模型 `NavConfig`（`eunsio.github.io/v1alpha1`），单个 `default` 对象；可导出 JSON / 静态 HTML |
| 站内内容导航 | 自动聚合本站已发布且公开的文章、独立页面、分类、标签为导航分组；逐类开关、分组标题（≤20 字）、每类最多条数（1~50）均可配置，卡片指向站内永久链接，与站内内容同步变化 |
| 导航模式切换 | 常规导航（外部站点）与站内导航（本站内容）**分开显示**：前台搜索栏下方提供「常规导航 / 站内导航」分段控件（`role="tablist"`，支持左右方向键），访客点击即可切换；选择只记在本机 `localStorage['nav-mode']`，刷新后保持；搜索过滤、空状态提示按当前模式生效；后台关闭站内内容导航或站点没有站内内容时自动隐藏切换控件、只显示常规导航 |
| 登录与权限 | 复用 Halo 账号与角色模板 `plugin-nav-role-manage`（读取类接口 `list`、保存接口 `update`），不引入独立口令与会话；菜单与路由受 `plugin:plugin-nav:manage` 权限控制 |
| 前台渲染 | 由 Halo 实时渲染 `/nav`，保存即生效，无需发布静态页；也可「导出 HTML」下载当前页面 |
| 后台入口 | Console 原生插件页面（菜单「工具 → 网址导航」），风格与 Halo Console 一致：`VPageHeader` + outline `VTabs`（站点 / 配置 / 主题 / 预览 / AI 创作）+ `VCard` + `VEntity` 列表 + `VModal` / `VEmpty` / `VSwitch`，颜色、圆角跟随 Halo 主题变量 |
| AI 创作 | 可选功能，依赖官方插件 AI Foundation（`>=1.4.0 & <2.0.0` 可选依赖，推荐应用 `app-acslk9nu`）：在「AI 创作」标签页输入提示词（4~2000 字），指定分类数量（1~12）与每分类站点数（1~60），选择应用方式（**追加** / **合并同名分类** / **替换全部分类**，默认追加），调用 AI Foundation 默认语言模型一次性生成结构化「分类 + 站点」草稿；草稿可全选/取消全选、逐条勾选或删除、清空，点「应用到站点」写入本地草稿（仅标记未保存，不直接写库），替换全部需二次确认，最后走底部「保存」（`rev` 乐观锁 + 服务端校验）；生成可取消，失败按原因给出中文提示（未安装/停用 AI Foundation → 503、未配置默认语言模型 → 400、提示词不合法 → 400、输出截断 → 422 等）；未就绪时标签页显示引导（去应用市场安装 / 去 AI Foundation 配置 / 重新检测），不影响其他标签页 |
| 站点管理 | 分类胶囊切换 + 单分类聚焦列表，行内直接改名称/链接；「编辑」进入批量模式（勾选后复制、移动、禁用、启用、删除）；按住左侧圆点可拖拽排序或拖到其它分类；「更多设置」手风琴配置图标地址/上传图片/首字/底色 |
| 主题 DIY | 「主题」标签页：12 套模板一键套用；浅/深色各 3 色（取色器 + `#rrggbb` 输入，主色与背景对比度过低时给出 WCAG 软提示，不阻断保存）；圆角（直角/小/标准/大）、卡片样式（柔和/描边/实底/无底）、密度（紧凑/标准/宽松）、宽屏列数（自动/4/5/6）、最大宽度（960/1120/1280/1440）、背景（渐变/纯色/网格/点阵）、字体（默认/衬线/圆体/等宽，仅系统字体栈不加载外部字体）、启用动效、显示搜索框、默认深浅（跟随系统/浅色/深色）、允许访客在本机覆盖配色；右侧内嵌 `/nav` 实时预览（可切换预览浅色/深色），所有改动只写本地草稿，保存后生效；「恢复默认主题」需二次确认；旧配置无 `theme` 时按默认「晨雾蓝」渲染 |
| 实时预览 | 「预览」标签页用 iframe 加载 `/nav`，标题、页脚、Logo、时钟开关、站内内容导航开关与主题修改后通过 `postMessage` 实时同步，不必先保存 |
| 保存与离开保护 | 底部常驻保存条显示未保存状态与最后保存时间，支持 `Ctrl/Cmd+S` 保存、放弃修改、409 冲突重新加载、离开页面前确认 |
| 搜索 | 多搜索引擎切换；站点支持名称、拼音全拼与首字母搜索（如 `xxt` → 学习通） |
| 外观 | 分组面板 + 等宽网格布局（默认桌面 5 列，按宽度收敛为 4/3/2 列，列数与最大宽度可由主题自定义）；管理员主题为站点默认，访客仍可点右上角调色板选 8 套预设或在 6 色弹窗自定义配色（仅存本机 `localStorage['nav-device-theme']`）；深浅色偏好记 `localStorage['nav-theme']`；时钟开关、网站 Logo |
| 图标 | 站点首字徽标（默认统一风格）或自定义图标地址 / 本地图片；可选开启第三方 favicon.im 自动取图标（默认关闭） |

### 站内内容导航（与已上架导航插件的实质差异）

应用市场已有的导航插件（如 Palette Nav 上网导航、禅导航 ZenNavigator）都是「外部网址收藏夹」：分类 + 链接 + 搜索引擎 + 图标 + 主题，再叠加时钟、小组件、书签同步等站点**外围**能力。本插件保留这些基础能力的同时，增加了与 Halo 原生内容生态联动的一组能力，这是它们都没有的：

- **内容自动进导航**：不额外建表、不额外录数据，直接读取本站已发布且公开的内容，按四类自动生成导航分组：
  - **最新文章**：已发布、非回收站、可见性为公开的 Post，置顶优先、按发布时间倒序，链接取 `Post.status.permalink`（缺失时兜底 `/archives/<name>`）；
  - **独立页面**：已发布的 SinglePage，链接取 `SinglePage.status.permalink`（兜底 `/pages/<name>`）；
  - **内容分类**：未删除且未设置「不在列表显示」的 Category，按 `spec.priority` 升序，链接取 `Category.status.permalink`（兜底 `/categories/<name>`）；
  - **内容标签**：Tag 按 `status.postCount` 降序，链接取 `Tag.status.permalink`（兜底 `/tags/<name>`）。
- **与站点同步，无需二次维护**：新发文章、改分类、加标签后刷新 `/nav` 即生效；删除或设为私有的内容自动从导航中消失。相比同类插件需要手动维护一份链接清单，这里不再有「站点更新了导航还挂着旧链接」的同步成本。
- **谁在写内容、谁在管导航可以分开**：内容由编辑/作者在生产环境正常发布，导航页只需一个开关即可把它变成入口；不需要给内容作者开放导航后台权限。
- **细粒度可配置**：后台「配置 → 站内内容导航」可整体开关，也可逐类开关；每类可改分组标题（默认「最新文章」「独立页面」「内容分类」「内容标签」，≤20 字）与最多显示条数（1~50，默认 12/12/12/20），校验失败会明确提示并拒绝保存。
- **两种导航模式分开呈现**：外部站点与站内内容不再混排在同一列分组里，而是放在两个面板中，由搜索栏下方的「常规导航 / 站内导航」切换控件切换；访客的选择按浏览器记忆（`localStorage['nav-mode']`），搜索过滤与空状态提示只针对当前模式。这样「常用外部站点」和「本站内容」各自成页、互不干扰，也避免站内文章多时把外部站点挤出首屏。
- **复用同一套前台体验**：站内分组与外部站点共用卡片、网格、搜索过滤（名称/拼音/首字母）、深浅色与配色，搜索「halo」在站内导航模式下同样能搜到站内文章；不额外引入脚本或第三方请求。

使用场景举例：

- 个人博客/技术站：把「最近写的文章」「独立页面（关于、友链）」「主题分类」「常用标签」放在导航页，访客从导航页就能直接进站内内容，而不只是跳去外部站点。
- 团队/企业站：导航页作为「内部常用系统 + 站内公告/文档页面」的统一入口，独立页面即站内文档入口。
- 多分类内容站：分类与标签数量多、更新频繁时，导航页自动跟随内容结构，不必人工维护分类链接。

### 与其他配置/实现层面的取舍

- **数据模型**：配置保存在 Halo 自定义模型 `eunsio.github.io/v1alpha1 NavConfig`（单个 `default` 对象）中，可直接在 Console 里查看/编辑/导出，不依赖额外的外部存储或主题模板；升级、备份都跟随 Halo 自身的扩展机制。命名空间 `eunsio.github.io` 为开发者自有域名形态，不使用 `run.halo.*` 等 Halo 平台命名空间，也不使用 `*.halo.run`。
- **前后台一体**：前台 `/nav` 由 Halo 实时渲染，改完即生效，不使用独立静态构建；后台是 Console 内的原生 Vue 插件页面（`ui/` 模块，由 `@halo-dev/ui-plugin-bundler-kit` 打成 `main.js` + 懒加载分包），复用 Halo 的账号权限、组件库与主题变量，不引入第二套口令与会话，也不再用 iframe 套壳。
- **权限模型**：角色模板 `plugin-nav-role-manage` 按最小权限拆分——`session` / `export` / `html` 只授予 `list`（Halo 会把无资源名的 GET 按 `list` 鉴权），`state` 授予 `list` + `update`，`ai` 授予 `list` + `create`（`GET /ai` 与 `POST /ai`），不含通配符；后台页面是 Console 内部路由，菜单项与路由均由 Halo 按 `plugin:plugin-nav:manage` 权限决定可见性，未授权用户既看不到菜单也打不开页面。
- **AI 集成为可选依赖**：`plugin.yaml` 以 `pluginDependencies: "ai-foundation?": ">=1.4.0 & <2.0.0"` 声明可选依赖，并在应用市场标注推荐应用 `app-acslk9nu`（AI Foundation）；`build.gradle` 中 `run.halo.aifoundation:api:1.4.0` 为 `compileOnly`（不打进 JAR），且所有对 AI Foundation 类的引用集中在 `NavAiBridge` 一个类里，其余代码只依赖本插件自己的 `NavAiGateway` 接口——因此未安装或停用 AI Foundation 时插件照常启动，AI 相关调用返回明确的降级状态而不是 `NoClassDefFoundError`。
- **AI 生成只产草稿，不直接改数据**：AI 响应先由 `NavAiMapper` 做第二道过滤（非法 URL 丢弃、同分类合并去重、超限截断、截断原因告警），再进入前端草稿供管理员逐条勾选；「应用到站点」只改本地 `spec.groups` 并标记未保存，最终仍走 `PUT /state`（`rev` 乐观锁 + `NavValidator` 全量校验），AI 永远不会绕过既有校验链路写库。
- **主题只暴露白名单参数，不做任意 CSS**：主题保存在 `NavConfig.spec.settings.theme`，服务端 `NavRender.themeCSS(settings)` 把配色/圆角/卡片/密度/列数/最大宽度/背景/字体/动效/开关输出为 `:root` 与 `[data-theme="dark"]` 变量，非法颜色/枚举/数值一律回落默认值而不报错；不接受任何用户输入的 CSS 片段、`url()`、外部字体或脚本，字体只用系统字体栈，不加载外部字体；旧配置 `theme == null` 与默认外观等价，无需迁移。
- **管理员主题与访客本机偏好分层**：站点主题由管理员在后台配置并随 `NavConfig` 持久化；访客的调色板（8 套预设 + 自定义 6 色）只是本机覆盖，存 `localStorage` 不上传；主题里 `allowVisitorOverride`（默认 `true`）可关闭本机覆盖——关闭后前台隐藏调色板入口、忽略已存本机偏好但不删除，重新开启后原样恢复。
- **轻量**：除可选的中文拼音搜索库 pinyin4j、以及可选的 AI Foundation API（仅编译期）外无额外服务端依赖，不需要外部数据库、Redis 或第三方统计。

## 接口

### Console API（需要 Halo 登录 + 权限）

Group：`console.api.eunsio.github.io/v1alpha1`，前缀 `/apis/console.api.eunsio.github.io/v1alpha1`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/session` | 当前登录用户（`{authed:true, username}`） |
| GET | `/state` | 读取配置 |
| PUT | `/state` | 保存配置（`rev` 乐观锁，过期返回 409 + `{error, state}`；校验失败返回 400 + `{error}`） |
| GET | `/export` | 导出 JSON（`nav-site.json`） |
| GET | `/html` | 按当前已保存数据渲染并下载 `index.html` |
| GET | `/ai` | AI 创作可用性（`{available, foundationEnabled, modelReady, reason}`） |
| POST | `/ai` | 按提示词生成「分类 + 站点」草稿（一次性返回，不落库；见下） |
| POST | `/ai-theme` | 按提示词生成/调整导航主题样式（v1.3.0；返回合并后的主题与改动清单，不落库；见下） |

`POST /ai` 请求体：`{prompt, mode?: "append"|"merge"|"replace", groupCount?: 1..12, itemsPerGroup?: 1..60}`（`mode` 默认 `append`，数量超范围自动收敛）。成功返回 `{groups:[{name, items:[{name,url}]}], stats:{groups,items,dropped,duplicates}, warnings:[], dropped:[], finishReason, usage:{inputTokens,outputTokens}}`。失败返回 `{error, code}` 与对应状态码：`400 ai-prompt-invalid`（提示词不足 4 字）/ `ai-prompt-too-long`（超过 2000 字）/ `ai-bad-request`（请求体不是合法 JSON）、`400 ai-model-not-configured`（未配置默认语言模型）、`400 ai-model-unavailable`（默认模型或其供应商已停用/删除）、`400 ai-unsupported`（模型不支持结构化输出）、`503 foundation-unavailable`（未安装/未启用 AI Foundation 或版本不满足）、`422 ai-output-truncated`（输出被长度截断）/ `ai-invalid-output`（输出不符合结构要求或无可用分类）、`499 ai-cancelled`（客户端取消生成）、`504 ai-timeout`、`502 ai-provider-error` / `ai-failed`（模型服务调用失败）。

`POST /ai-theme` 请求体：`{prompt, current?: NavTheme, history?: [{role: "user"|"assistant", content}]}`（`prompt` 2~2000 码点；`history` 服务端只保留最近 8 条、单条 ≤600 码点；`current` 缺省按默认主题为基准）。成功返回 `{theme, changes:[{field,label,from,to}], warnings:[], usage:{inputTokens,outputTokens}, finishReason}`：`theme` 是**合并清洗后的完整主题**（可只返回需要改动的字段，未提及字段保持 `current` 原值；`preset` 置为 `custom`；`allowVisitorOverride` 不由 AI 修改），`changes` 为按固定字段顺序生成的改动清单（中文名与中文展示值，如「圆角 标准圆角 → 大圆角」）。失败返回 `{error, code}` 与对应状态码：`400 ai-prompt-invalid`（不足 2 字）/ `ai-prompt-too-long`（超过 2000 字）/ `ai-bad-request`（请求体不是合法 JSON）、`400 ai-model-not-configured` / `ai-model-unavailable` / `ai-unsupported`、`503 foundation-unavailable`、`422 ai-no-change`（AI 未改动任何样式）/ `ai-invalid-output`（模型没有返回可用的主题样式）/ `ai-output-truncated`、`499 ai-cancelled`、`504 ai-timeout`、`502 ai-provider-error` / `ai-failed`。服务端只接受 12 个白名单样式字段（`defaultMode/light/dark/radius/card/density/columns/maxWidth/background/font/motion/showSearch`），颜色必须 `^#[0-9a-fA-F]{6}$` 并转小写，枚举/数值/布尔越界或类型错误一律忽略并 warning；返回的主题最终再由 `NavValidator.normalizeTheme` 归一。

权限：超级管理员默认可访问；其他用户需要管理员在「用户 → 角色」中为其分配角色模板 **管理网址导航**（`plugin-nav-role-manage`，由 `extensions/role-template.yaml` 提供）。角色模板按最小权限授权：

- `session` / `export` / `html`：`verbs: ["list"]`——Halo 的 `RequestInfoFactory` 会把「没有资源名的 GET」解析为 `list` 动词（路径里带 `{name}` 的 GET 才是 `get`），本插件这几个接口路径都没有 `{name}` 段，因此必须授予 `list`；
- `state`：`verbs: ["list", "update"]`——读取是 `GET /state`（`list`），保存是 `PUT /state`（`update`）；
- `ai`：`verbs: ["list", "create"]`——读取可用性是 `GET /ai`（无资源名 → `list`），生成是 `POST /ai`（集合 POST → `create`）；
- `ai-theme`：`verbs: ["create"]`——仅 `POST /ai-theme`（集合 POST → `create`），不授予 `list`/`update`/`delete`；可用性检测复用 `GET /ai`；
- 不授予 `patch` / `delete` / `*`；`apiGroups` 仅限 `console.api.eunsio.github.io`。

已用非超级管理员账号实测（详见 `docs/MANUAL-TEST.md`）：仅分配 `plugin-nav-role-manage` 的用户登录 Console 后能看到「工具 → 网址导航」并正常读写配置；未分配角色的普通用户调用上述接口均为 403，侧边栏也没有「网址导航」入口。登录、改密、退出统一使用 Halo 账号，本插件不提供独立口令入口。

### 页面路由

| 路径 | 说明 |
|---|---|
| `GET /nav`、`GET /nav/` | 前台导航页（公开，`Cache-Control: no-store`） |
| `GET /nav/logo.png` | 内置 Logo（供页面图标与默认 Logo 使用） |
| `/console/nav` | 后台管理页面（Halo Console 内部路由，由 `ui/` 模块注册；需要登录且具备 `plugin:plugin-nav:manage` 权限） |

## 数据模型

`src/main/java/io/github/eunsio/nav/NavConfig.java` 定义扩展：

```text
apiVersion: eunsio.github.io/v1alpha1
kind: NavConfig
metadata.name: default
spec:
  settings:
    title, footer, logo, showClock, iconMode, faviconEnabled, engines[]
    siteContent: { enabled, postsEnabled, postsTitle, maxPosts, pagesEnabled, pagesTitle, maxPages,
                   categoriesEnabled, categoriesTitle, maxCategories, tagsEnabled, tagsTitle, maxTags }
    theme: { preset, defaultMode, light:{accent,bgTop,bgBottom}, dark:{accent,bgTop,bgBottom},
             radius, card, density, columns, maxWidth, background, font,
             motion, showSearch, allowVisitorOverride }
  groups: [{ id, name, disabled, items: [{ id, name, url, icon, iconHost, tint, letterColor, initial, disabled }] }]
  updatedAt, rev
```

- `settings.siteContent`：站内内容导航配置，默认 `enabled: true`、四类均开启，标题默认「最新文章」「独立页面」「内容分类」「内容标签」，条数默认 12/12/12/20（1~50）。
- `settings.theme`：主题外观（v1.2.0 新增，可为空）。字段与取值域——`preset`（`^[a-z0-9-]{1,32}$`，默认 `mist`，仅记录来源）、`defaultMode`（`system|light|dark`，默认 `system`）、`light`/`dark`（各含 `accent`/`bgTop`/`bgBottom`，`#rrggbb`，默认 `#3b5bfd/#f8fbff/#e3e9f4` 与 `#8496ff/#101319/#0d1016`）、`radius`（`none|sm|md|lg`，默认 `md`）、`card`（`soft|outline|solid|ghost`，默认 `soft`）、`density`（`compact|normal|cozy`，默认 `normal`）、`columns`（`0|4|5|6`，默认 `0`=宽屏 5 列自动）、`maxWidth`（`960|1120|1280|1440`，默认 `1120`）、`background`（`gradient|plain|grid|dots`，默认 `gradient`）、`font`（`system|serif|round|mono`，默认 `system`）、`motion` / `showSearch` / `allowVisitorOverride`（布尔，默认 `true`）；保留字段 `@JsonInclude(NON_NULL)`。
- 站内分组**不写入** `groups`，每次渲染 `/nav` 时由 `NavSiteContentService` 实时读取 Halo 内容后追加，因此不需要迁移数据，也不受 `groups` 编辑影响。

- 预置数据：`src/main/resources/extensions/nav-config.yaml`（11 个分类、150 个站点、`faviconEnabled: false`）
- `faviconEnabled`（默认 `false`）：是否允许在未单独设置图标时，按站点域名向第三方服务 `favicon.im` 请求图标。详见下文「隐私说明」。
- 校验规则：`NavValidator`（URL 仅允许 http/https，图片仅允许 http(s) 或 png/jpeg/webp/gif 的 data URI，名称/数量/图片大小有上限）
- 备份 / 迁移：Console →「插件」→ 本插件详情页查看/编辑 `NavConfig` 对象，或用后台「导出 JSON」

## 目录结构

```text
plugin-nav/
├── LICENSE（GPL-3.0）
├── build.gradle / settings.gradle / gradle.properties
├── gradlew / gradlew.bat / gradle/wrapper
├── src/main/java/io/github/eunsio/nav/
│   ├── NavPlugin.java           # 插件入口：注册/注销 NavConfig Scheme
│   ├── NavConfig.java           # 自定义模型（spec / settings / siteContent / theme / groups / items / engines）
│   ├── NavConfigService.java    # ReactiveExtensionClient 读写 + 乐观锁 + 默认配置
│   ├── NavSiteContentService.java # 站内内容导航：读取已发布公开的 Post/SinglePage/Category/Tag
│   ├── NavValidator.java        # 校验与规范化、默认配置（含 siteContent 规范化与 1~50 校验、normalizeTheme 主题归一）
│   ├── NavRender.java           # 前台/后台 HTML 渲染、页脚链接、徽标、拼音搜索键、站内分组、themeCSS/themeAttrs 主题输出
│   ├── NavConsoleEndpoint.java  # Console API（CustomEndpoint，console.api.eunsio.github.io）
│   ├── NavPageRouter.java       # /nav、/nav/logo.png 前台路由
│   ├── NavAiEndpoint.java       # AI 创作 API（GET/POST /ai）
│   ├── NavAiService.java        # 状态检测 + 提示词校验 + 网关调用 + 结果映射编排
│   ├── NavAiBridge.java         # 唯一引用 AI Foundation 类的类（反射隔离，可选依赖）
│   ├── NavAiGateways.java       # 网关提供者（AI Foundation 缺失时返回 null，用于降级）
│   ├── NavAiGateway.java        # 本插件自己的网关接口（隔离 AI Foundation 类型）
│   ├── NavAiPrompts.java        # 系统/用户提示词与结构化输出 schema、防提示词注入
│   ├── NavAiMapper.java         # AI 输出 → 导航草稿的第二道过滤（URL/去重/截断/告警）
│   ├── NavAiThemePrompts.java   # AI 生成主题的系统/用户/对比度修正提示词与样式输出 schema
│   ├── NavAiThemeMapper.java    # AI 输出 → 主题样式白名单合并、改动清单 diff、对比度问题与警告
│   ├── NavAiThemeRequest.java / NavAiThemeResult.java
│   ├── NavAiRequest.java / NavAiStatus.java / NavAiResult.java / NavAiRawResult.java / NavAiException.java
├── src/main/resources/
│   ├── plugin.yaml
│   ├── logo.png
│   ├── extensions/nav-config.yaml     # 预置分类与站点
│   ├── extensions/role-template.yaml  # 角色模板 plugin-nav-role-manage
│   └── web/nav.html                   # 前台导航页模板（占位符 + Halo 适配）
├── src/test/java/io/github/eunsio/nav/ # 单元测试（NavRenderTest / NavPluginTest / RoleTemplateTest / NavAi*Test / NavThemeTest / NavAiTheme*Test）
└── ui/                                # Console 原生插件页面（Vue 3 + @halo-dev/components）
    ├── src/index.ts                   # definePlugin：注册 /nav 路由与「工具 → 网址导航」菜单
    ├── src/views/NavAdminView.vue     # 页面骨架：VPageHeader + 五个标签页 + 保存条 + 离开保护
    ├── src/components/                # SitesTab / SettingsTab / ThemeTab（含 AI 生成样式面板） / PreviewTab / AiTab 与表单原子组件
    ├── src/stores/ai.ts               # AI 创作会话状态（prompt/选项/草稿/生成中/错误）
    ├── src/stores/themeAi.ts          # AI 生成主题会话状态（提示词/历史/生成中/结果/撤销快照/应用同步）
    ├── src/styles/console.css         # 复用 Console 组件类，颜色圆角取宿主 CSS 变量
    ├── src/api/nav.ts                 # Console API 封装（state / export / html / ai / ai-theme）
    ├── src/utils/nav.ts               # 规范化、校验、搜索键、草稿应用（applyDraft）等纯函数
    ├── src/utils/theme.ts             # 主题模板库（12 套）、normalizeTheme、matchingPresetId、对比度与 themeKey
    ├── src/utils/themeAi.ts           # AI 生成主题纯逻辑：提示词校验、改动摘要、历史追加/携带/回退
    └── tests/                         # Node 内置测试（node --test）
```

## 隐私说明

- 本插件不收集、不上传任何用户数据，没有自建统计或埋点。
- 页面渲染完全在 Halo 服务端完成，`/nav` 与后台页面只读取本插件自己的 `NavConfig` 对象。
- **AI 创作（可选功能，默认不可用）**：仅当管理员安装并启用 AI Foundation、并配置了默认语言模型后，才会在后台「AI 创作」标签页把**提示词**（以及用于避免重名的**现有分类名称**）通过 AI Foundation 发送给**管理员自己在 AI Foundation 中配置的模型供应商**。请求由服务端发起（不经过访客浏览器），生成结果只返回给当前操作的管理员；插件自身不存储提示词与模型输出，也不向除该供应商以外的任何第三方发送数据；日志只记录数量/耗时/错误类型，不记录提示词与输出原文。**AI 生成主题（v1.3.0，可选功能，默认不可用）**：同样仅在安装并启用 AI Foundation 且配置默认语言模型后，后台「主题」页的「AI 生成样式」才会把**样式描述、当前主题（12 个样式字段）与最近对话历史**发送给管理员自己在 AI Foundation 中配置的模型供应商；插件不存储提示词与模型输出，日志只记录改动条数/警告数/结束原因/token 用量，不记录提示词与输出原文；AI 返回内容经白名单清洗后只影响主题样式参数，不涉及导航数据与站点配置。未安装 AI Foundation 或未配置默认模型时，不会发起任何外部请求。
- **`favicon.im` 第三方请求，默认关闭**：当后台「配置 → 基本信息 → 自动获取站点图标」被开启后，未单独设置图标的站点/搜索引擎会由访客浏览器直接向 `https://favicon.im/<域名>?size=64` 请求图标，此时访客的 IP、User-Agent 与所访问的域名会发送给该第三方服务。关闭时（默认）页面不发起任何第三方图标请求，徽标显示站点名称首字。
- 站点图标推荐使用「更多设置 → 图标地址」自行填写 https 图片地址或上传本地图片（转换为内联 data URI 存在 Halo 中，不经过第三方）。
- 访客在前台右上角调色板选择的配色、深浅色偏好、导航模式（常规导航 / 站内导航）只写入浏览器 `localStorage`（`nav-device-theme`、`nav-theme`、`nav-mode`），不会上传服务器；管理员在后台「主题」页配置的主题保存在站点自己的 `NavConfig` 中，不新增任何第三方请求与外部字体。

## 第三方依赖与许可

| 组件 | 版本 | 许可 | 用途 |
|---|---|---|---|
| `com.belerweb:pinyin4j` | 2.5.1 | BSD 2-Clause | 由中文站点名生成全拼、分词拼音与首字母搜索键（已随 JAR 打包）。该项目已多年未发新版，仅做离线汉字转拼音之用，不联网、不处理用户输入之外的任何数据；其能力已由 `NavValidator`/`NavRender` 的少量调用封装，如后续需要替换只影响 `NavRender.searchKey` |
| Halo API (`run.halo.app:api`) | 2.27.4 | GPL-3.0 | 编译期依赖，由 Halo 运行时提供 |
| AI Foundation API (`run.halo.aifoundation:api`) | 1.4.0 | GPL-3.0 | **可选**依赖，`compileOnly`（不打进 JAR），运行时由官方插件 AI Foundation 提供；未安装时插件照常工作，仅 AI 创作不可用 |

本插件以 GPL-3.0 发布，许可证全文见仓库根目录 [`LICENSE`](LICENSE)。

## 人工测试与审查记录

审核整改期间对权限分配（超级管理员 / 仅角色模板用户 / 无角色用户 / 匿名）、站内内容聚合、配置校验、生命周期与安全自查的完整实测记录见 [`docs/MANUAL-TEST.md`](docs/MANUAL-TEST.md)，其中包含后台 UI 重构（第 7 节）、导航模式切换（第 8 节）、**AI 创作**（第 9 节）、**主题 DIY**（第 10 节）与 **AI 生成主题**（第 11 节）的真实浏览器端到端验证。

## 卸载与数据清理

- **禁用插件**（Console → 插件 → 停用）：`/nav`、Console 后台页面与 Console API 停止服务，`NavConfig/default` 保留不动；重新启用后数据仍在。
- **卸载插件**（Console → 插件 → 卸载）：Halo 只移除插件 JAR，**不会自动删除自定义模型 `NavConfig/default`**，重新安装后可继续使用原数据。
- 如彻底不想保留数据，卸载前后均可手动删除：Console → 插件 → 本插件 → 「自定义模型 / NavConfig」中删除 `default` 对象；或用 `kubectl`/API 删除 `navconfigs.eunsio.github.io` 下的 `default`。删除后再次启用会按预置 `extensions/nav-config.yaml` 重新创建一份。
- 迁移或备份：后台「配置 → 数据 → 导出 JSON」，或直接查看 `NavConfig/default` 的 `spec`。

## 支持与反馈

- 问题反馈：<https://github.com/in12s/plugin-nav/issues>
- 源码仓库：<https://github.com/in12s/plugin-nav>
- 安装、升级中遇到问题请附上 Halo 版本、插件版本与相关日志（Console → 系统 → 日志）。

## 发布验收记录

### v1.3.0（AI 生成主题，2026-12-24，第十二轮）

- Commit / tag：`main` 分支；`v1.3.0`（主题页 AI 生成样式）
- 插件版本：`1.3.0`（`gradle.properties` `version` 与 JAR 文件名一致；`plugin.yaml` 无独立版本字段）
- 制品：`build/libs/plugin-nav-1.3.0.jar`（574069 字节，sha256 `31f8737e8a8beb9ef5c5fe72c6d5bec1ea5e7fa9dbd8f017a660530263392339`）
- 测试过的 Halo 版本：2.27.4（H2，Windows 本地，deployment 模式），搭配 AI Foundation 1.4.0（DeepSeek `deepseek-chat`）
- 单元测试：`./gradlew clean build --offline` — Java **99** 项全过（v1.2.0 的 74 项 + 新增 `NavAiThemeMapperTest` 8、`NavAiThemePromptsTest` 6、`NavAiThemeServiceTest` 8、`NavAiEndpointTest` +3、`RoleTemplateTest` 追加 `ai-theme` 断言）；UI **34** 项全过（v1.2.0 的 27 项 + 新增 `tests/theme-ai.test.ts` 7 项）
- 升级：通过（已安装的 `plugin-nav@1.2.0` 经后台升级接口上传为 `1.3.0`，`NavConfig/default` 数据保留，`/nav` 200）
- 端到端（真实浏览器 CDP + 真实 DeepSeek 模型）：**46/46** 项断言通过，`exceptions: []`、`consoleErrors: []`；v1.2.0 主题 DIY 回归脚本 **61/61** 通过；RBAC 四类身份（匿名 / admin / navtester / navnobody）通过
- 功能要点：
  - 后端：新增 `POST /apis/console.api.eunsio.github.io/v1alpha1/ai-theme`（`NavAiEndpoint.generateTheme`）、`NavAiThemeRequest/NavAiThemeResult`、`NavAiThemePrompts`（系统提示词 8 条规则、字段说明 + 当前主题 JSON + 对话历史的用户提示词、对比度修正提示词、只含 12 个白名单字段且全部可选的结构化输出 schema）、`NavAiThemeMapper`（白名单宽容合并、固定顺序 diff 生成中文改动清单、WCAG 对比度问题/警告、容错 `{"theme":{…}}` 包裹、`ai-no-change`/`ai-invalid-output` 422）、`NavAiService.generateTheme`（提示词 2~2000 码点校验、历史截断为最近 8 条×600 码点、以 `normalizeTheme(current)` 为基准合并、对比度不足自动修正一次且修正失败保留首轮并警告、错误映射沿用现有 `asNavAiException`）；`NavConfig.Theme.copy()` 深拷贝；`NavAiThemeMapper` 不允许 AI 修改 `preset` 与 `allowVisitorOverride`；角色模板新增 `ai-theme: ["create"]`（`RoleTemplateTest` 守护最小权限）；
  - 前端：`ThemeTab.vue` 顶部新增「AI 生成样式」卡片（状态标签/检测、未就绪降级空状态「去应用市场安装 AI Foundation」、未配置默认模型警告「去 AI Foundation 配置」、样式描述输入框计数与 `Enter` 生成/`Shift+Enter` 换行/输入法组合忽略、4 个示例 chips、生成/取消/撤销按钮、结果区改动数量与「已应用到草稿」标签、提示词摘要、改动清单、warnings、用量）；`stores/themeAi.ts` 模块级状态（切标签不丢状态不中止请求、`revision/appliedRevision` 同步结果、`undo` 快照、最近 8 条历史）；`api/nav.ts` 的 `generateAiTheme`（180s 超时 + `AbortSignal`）；`types/nav.ts` 新增主题 AI 类型；`utils/themeAi.ts` 纯逻辑（`checkThemePrompt/changeSummary/appendThemeAiHistory/historyForRequest/dropLastThemeAiTurn`）；`NavAdminView.vue` 在 409 重新加载与放弃修改时 `resetThemeAiSession()`；`console.css` 新增 AI 结果区样式；
  - 实测：示例「深色科技」生成 8 项改动并实时刷新预览（`data-default-mode=dark`、点阵、等宽、直角、透明卡片）→ 未保存不落库 → 保存后 `/nav`、`/export` 生效；第二轮追问只改 2 项（圆角→大圆角、最大宽度→1440）；撤销恢复第一轮并移出本轮历史；短提示词 400、非法 JSON 400、注入描述被白名单拒绝且 `state` 完整、`/nav` 无注入；未配置模型仅警告不阻断 DIY；409 后 AI 会话清空；停用 AI Foundation 显示降级空状态且模板仍可套用；访客 `/nav` 回归正常；
  - 文档与素材：`docs/MANUAL-TEST.md` 第 11 节、`docs/THEME-DIY-REQUIREMENTS.md`（FR8 第 7 项标记完成并记录实现与验收）、新增 `07-theme-ai.png` 截图、`deploy/store-assets/SUBMIT.md` 1.3.0 说明、`plugin.yaml` 描述更新。

### v1.2.0（主题 DIY，2026-12-24，第十一轮）

- Commit / tag：`main` 分支；`v1.2.0`（主题 DIY）
- 插件版本：`1.2.0`（`gradle.properties` `version` 与 JAR 文件名一致；`plugin.yaml` 无独立版本字段）
- 制品：`build/libs/plugin-nav-1.2.0.jar`（545319 字节，sha256 `234bf6572a13388fe4255e144e3cee2858d6373438b56664f9a30b2d02abf1e3`）
- 测试过的 Halo 版本：2.27.4（H2，Windows 本地，deployment 模式），搭配 AI Foundation 1.4.0（第 9 节测试供应商 DeepSeek `deepseek-chat`）
- 单元测试：`./gradlew clean build --offline` — Java **74** 项全过：`NavRenderTest` 16 + `NavPluginTest` 2 + `RoleTemplateTest` 2 + `NavAiPromptsTest` 6 + `NavAiMapperTest` 12 + `NavAiBridgeTest` 9 + `NavAiServiceTest` 12 + `NavAiEndpointTest` 8 + `NavThemeTest` 7；UI **27** 项全过（`node --test`，含 `applyDraft` 的追加/合并/替换、去重与上限、`draftUrlKey` 归一化与 `theme.test.ts` 8 项）；UI 构建由 `Sync` 任务复制到 `build/resources/main/ui`，避免旧 chunk 残留进 JAR
- 干净安装：通过（上传 JAR → 启用 → 预置配置创建 → `/nav` 200）
- 升级：通过（本地把已安装的 `plugin-nav@1.1.0` 覆盖安装为 `1.2.0`，`NavConfig/default` 数据保留，`theme` 字段缺失按默认主题渲染；Windows 上需先停 Halo 替换 JAR 再启动，避免旧 JAR 被进程锁定导致升级接口 500）
- 禁用 / 重新启用：通过（`/nav` 恢复 200，`NavConfig/default` 数据保留）
- 卸载 / 重新安装：通过（卸载后 `/nav` 不再由插件提供；重装后原 `NavConfig/default` 仍可用）
- 兼容性：`requires: ">=2.27.0"` 保持不变；AI Foundation 为可选依赖 `>=1.4.0 & <2.0.0`（未安装时插件完整可用）
- 证据：见 `docs/MANUAL-TEST.md`（第 1~10 节，第 9 节为 AI 创作验证，第 10 节为主题 DIY 验证）
- 主题 DIY（2026-12-24，第十一轮）：后台新增「主题」标签页，导航外观可在后台自定义并实时预览：
  - 后端：`NavConfig.Settings` 新增嵌套 `theme`（`@JsonInclude(NON_NULL)`，字段含 `preset/defaultMode/light/dark/radius/card/density/columns/maxWidth/background/font/motion/showSearch/allowVisitorOverride`）；`NavValidator.normalizeTheme/defaultTheme` 统一归一（非法值回落默认、颜色转小写、`columns`/`maxWidth` 按集合判定，不抛异常）；`NavRender.themeCSS(settings)` 输出 `:root` 与 `[data-theme="dark"]` 主题变量、`themeAttrs(settings)` 仅在非默认时输出 `data-motion="off"` / `data-search="off"` / `data-allow-override="false"` / `data-default-mode`（占位符 `__NAV_THEME_ATTRS__`）；未新增 GVK、权限、依赖与外部字体；
  - 前台：`nav.html` 全面变量化（圆角/内边距/卡片最小高/网格间距/列数/最大宽度/卡片底色描边/背景纹理与渐变/字体/动效/搜索框/访客覆盖），`IN_FRAME` 提前使预览 iframe 不读写访客偏好；`applyLiveTheme` 让后台预览实时反映未保存主题（含 `previewMode` 深浅切换与 `data-default-mode`）；`allowVisitorOverride=false` 时隐藏调色板、忽略但不删除 `nav-device-theme`，重新开启后恢复；
  - 后台：新增 `ui/src/utils/theme.ts`（12 套模板 `mist/mint/forest/violet/peach/sand/berry/slate/paper/midnight/neon/wood`、`normalizeTheme`、`matchingPresetId`（不把 `allowVisitorOverride` 当外观）、WCAG 对比度软提示、`themeKey`）与 `ui/src/components/ThemeTab.vue`（左控件右预览两栏，模板卡片 + 6 色 + 8 组分段 + 3 开关 + 恢复默认二次确认，`postMessage` 推送 + 120ms 防抖 + iframe `load` 补推）；`PreviewTab.vue` 的 `liveSettings/settingsKey` 纳入 `theme`；`NavAdminView.vue` 标签页变为 5 个；
  - 实测（真实浏览器 CDP，61/61 项断言通过）：旧数据 `theme==null` 与默认外观一致；模板/逐项微调/开关实时反映预览；保存后 `/nav`、`/export` JSON、`/html` 导出一致且 `rev` 递增；409 冲突重载正常；注入（`</style><script>`、`url(javascript:…)`）与非法枚举/数值回落默认；访客 `defaultMode=dark` 生效、`nav-device-theme` 被忽略但保留并可恢复；停用/启用后主题保留；预览页同步未保存主题；390/768/1040/1440 无横向滚动；`prefers-reduced-motion` 与关闭动效后过渡为 0s、键盘焦点轮廓仍可见；
  - 修复：`ThemeTab.vue` 的 `theme` 原为 `normalizeTheme` 返回的副本导致微调不生效，改为直接返回 `spec.settings.theme`；`matchingPresetId` 不再把 `allowVisitorOverride` 计入匹配；`applyLiveTheme` 同步 `data-default-mode`；`build.gradle` 的 `processUiResources` 由 `Copy` 改为 `Sync`，防止旧前端 chunk 残留进 JAR；
  - 截图更新（全部 1414×900，按 `1.2.0` 重拍）：`01-front-nav.png`、`02-front-site-content.png`（默认主题）、`03-console-admin.png`（五个标签页）、`04-admin-config.png`、`05-ai-creation.png`（就绪态）、新增 `06-theme-diy.png`（主题页套用「藕荷紫」模板 + 实时预览）；
  - 文档：新增 `docs/THEME-DIY-REQUIREMENTS.md`（状态已改为「已实现并验证」，§10 验收清单 12 项全部勾选）、`docs/MANUAL-TEST.md` 第 10 节、`deploy/store-assets/SUBMIT.md` 1.2.0 说明。
- AI 创作（2026-12-23，第十轮）：后台新增「AI 创作」标签页，输入提示词由 AI Foundation 默认语言模型生成「分类 + 站点」草稿：
  - 后端新增 `NavAiEndpoint`（`GET/POST /apis/console.api.eunsio.github.io/v1alpha1/ai`）、`NavAiService`、`NavAiBridge`（唯一引用 AI Foundation 类的类，反射隔离）、`NavAiGateways`、`NavAiPrompts`、`NavAiMapper`、`NavAiRequest/Status/Result/RawResult/Exception`；`build.gradle` 加 `compileOnly`/`testImplementation 'run.halo.aifoundation:api:1.4.0'`（不打进 JAR）；`plugin.yaml` 加 `pluginDependencies: "ai-foundation?": ">=1.4.0 & <2.0.0"` 与推荐应用 `store.halo.run/recommended-apps: '["app-acslk9nu"]'`；角色模板新增 `ai: ["list","create"]`；
  - 前端新增 `ui/src/components/AiTab.vue`、`ui/src/stores/ai.ts`、`ui/src/types/nav.ts` 的 AI 类型、`ui/src/api/nav.ts` 的 `getAiStatus/generateAi`、`ui/src/utils/nav.ts` 的 `applyDraft/toDraftGroups/draftUrlKey`；`NavAdminView.vue` 新增「AI 创作」标签页，409 冲突重载或放弃修改时 `resetAiSession()` 清空 AI 会话；
  - 交互：表单式一次性生成（非流式，可取消），生成后可全选/取消全选、逐条勾选、删除站点、清空草稿；三种应用方式——**追加**（同名分类自动改名为「原名 2」）、**合并同名**（合并站点并跳过重复 URL）、**替换全部**（二次确认，显示将替换的现有分类/站点数）；应用后只改本地 `spec.groups` 并标「有未保存的修改」，仍走底部「保存」（`rev` 乐观锁 + `NavValidator`）；
  - 降级与提示：未安装/停用 AI Foundation → `GET /ai` `available:false`、`POST /ai` 503 `foundation-unavailable`，标签页显示「AI 创作暂不可用」+「去应用市场安装 AI Foundation」/「重新检测」（`/nav`、站点页、配置页不受影响）；未配置默认模型 → `400 ai-model-not-configured`，显示警告条 +「去 AI Foundation 配置」且「生成」按钮禁用；提示词 4~2000 字校验、模型输出截断/无可用分类等均映射为中文提示；
  - 实测（真实 DeepSeek 生成，非 mock）：Halo 2.27.4 + AI Foundation 1.4.0；`append`/`merge`/`replace` 三种模式均秒级返回（0.7~1.5 s）；生成→应用到草稿（不落库）→保存（`rev` 递增）→`/nav` 立即出现新分类；取消生成、清空草稿、放弃修改、409 冲突重载均通过；RBAC：`admin` 与仅 `plugin-nav-role-manage` 的 `navtester` 可 `GET/POST /ai`，无权限的 `navnobody` 403，匿名被重定向到登录页；详见 `docs/MANUAL-TEST.md` 第 9 节；
  - 截图更新：`03-console-admin.png`、`04-admin-config.png` 重拍为 1414×900（含「AI 创作」标签页），新增 `05-ai-creation.png`，`01/02` 按预置 11 分类 / 150 站点数据重拍。
- 导航模式切换（2026-12-23，第九轮）：常规导航（外部站点）与站内导航（站内内容）**分开显示**，由访客在搜索栏下方的「常规导航 / 站内导航」分段控件切换：
  - 服务端 `NavRender` 不再把站内分组拼在常规分组末尾，而是分别输出到 `#webPanel` 与 `#sitePanel` 两个 `role="tabpanel"` 面板（占位符 `__NAV_WEB_GROUPS__` / `__NAV_SITE_GROUPS__`），没有站内内容时给切换控件加 `hidden`；
  - 前台 `nav.html` 新增 `mode-switch` 分段控件（`role="tablist"` + `aria-selected`，支持左右方向键，样式取主题色变量，深浅色与窄屏均适配）；访客选择写入 `localStorage['nav-mode']`，刷新后保持，多标签页通过 `storage` 事件同步；搜索过滤与空状态提示（「没有找到相关站点」/「没有找到相关内容」）只作用于当前模式；后台预览 iframe 内不写访客偏好，默认显示常规导航；
  - 后台「配置 → 站内内容导航」说明文案同步，预览页 `postMessage` 增加 `showModes`（站内内容总开关），关闭开关时预览立即隐藏切换控件并回到常规导航；`NavRenderTest` 新增 1 项（无站内内容时隐藏切换）并扩充站内内容断言（共 16 项 / 合计 20 项）；
  - 前台截图 `01-front-nav.png`、`02-front-site-content.png` 重拍为「常规导航 / 站内导航」两种模式。
- 预置数据更新（2026-12-19 晚）：调整为 11 个分类、150 个常用站点，站点徽标统一为默认风格（无自定义底色）
- 布局调整（2026-12-19 晚）：前台 `/nav` 改为分组面板 + 等宽网格（桌面 5 列，递减 4/3/2 列），分组标题右侧带站点数量；每个分组的站点数按 5 列对齐，分类顺序按使用频率重排
- Logo 更新（2026-12-19 晚）：内置 `logo.png` 换为 512×512 透明底新标识（网页头图、后台、页面 favicon 同步生效），上架资料 `deploy/store-assets/logo.png` 同步提供
- 图标与预览修复（2026-12-20）：内置 Logo 改由插件路由 `/nav/logo.png` 提供（不再依赖站点根路径，后台「预览」标签页 Logo 正常显示）；Console 侧边栏「工具 → 网址导航」菜单图标由通用图标改为新 Logo 同款（云朵 + 纸飞机，内联 SVG，随主题色自适应）
- 后台 UI 重构（2026-12-21，第八轮）：后台从 iframe 嵌入的手写单页（`/nav-admin` + `web/admin.html`）重构为 **Halo Console 原生插件页面**（`ui/` 模块，`definePlugin` 注册路由与「工具」分组菜单，菜单图标为与 Logo 同款的内联 SVG）：
  - 页面骨架改用宿主组件 `VPageHeader` / `VTabs`(outline) / `VCard` / `VEntityContainer`+`VEntity` / `VModal` / `VEmpty` / `VSwitch` / `VButton` / `Dialog` / `Toast`，样式取宿主 `--colors-primary` 等 CSS 变量，跟随 Halo 主题色与浅/深色；
  - 差异化布局：三个标签页「站点 / 配置 / 预览」；站点页为**分类胶囊 + 单分类聚焦列表**，行内改名称与链接，「编辑」进入批量模式（复制/移动/禁用/启用/删除），圆点手柄跨分类拖拽，「更多设置」手风琴配图标上传/域名/首字/颜色；底部常驻保存条（`Ctrl/Cmd+S`、放弃修改、409 冲突重新加载、`beforeunload` 与路由离开确认）；配置页为「基本信息 / 网站 Logo / 搜索引擎（标签开关 + 编辑列表，带逐项校验）/ 站内内容导航 / 数据导出」；预览页 iframe 加载 `/nav` 并用 `postMessage` 实时同步标题、页脚、Logo 与时钟；
  - 删除服务端 `/nav-admin` 路由与 `web/admin.html`，后台读写全部走 `console.api.eunsio.github.io` 并交给 Halo RBAC 鉴权；
  - 修复宿主 preflight 覆盖输入框边框的问题（自定义控件规则加 `.nav-page` 前缀并使用 `border-width/style/color` 长写法）。
- 审核整改（2026-12-20，第七轮）：
  - Java 包名 `run.halo.nav` → `io.github.eunsio.nav`，Gradle group 同步；自定义模型 group `nav.halo.run` → `eunsio.github.io`，Console API group `console.api.nav.halo.run` → `console.api.eunsio.github.io`，扩展 YAML、路由、测试、文档全部同步；
  - 角色模板 `plugin-nav-role-manage` 修正为 `session`/`export`/`html` → `list`，`state` → `list` + `update`；新增 `RoleTemplateTest` 守护；
  - 新增站内内容导航（`NavSiteContentService` + `SiteContent` 配置 + 前台分组 + 后台配置面板 + `NavValidator` 校验 + 5 项单测），作为与 Palette Nav / 禅导航的实质差异功能；
  - 用非超级管理员账号实测权限场景（`docs/MANUAL-TEST.md`）

## 已知说明

- 目标 Halo：`>=2.27.0`（`run.halo.tools.platform:plugin:2.27.4`，Java 21）；本地在 Halo 2.27.4 + H2 上实测通过。
- 首次启用时创建的预置分类/站点（11 个分类、150 个站点）只是示例数据，首次初始化后即可在后台删除或替换，不影响安装与卸载。
- AI 创作与 AI 生成主题都是**可选功能**：需在应用市场安装官方插件 AI Foundation（`>=1.4.0 & <2.0.0`）并在其中配置一个支持结构化输出的语言模型作为默认语言模型；未安装或未配置时，后台「AI 创作」标签页与「主题」页的 AI 面板会给出明确引导文案，其余功能（`/nav`、站点/配置/主题 DIY/预览）完全不受影响。AI 生成的内容（分类、站点、主题样式）未经人工逐项校验，不代表开发者推荐；主题改动只作用于当前草稿、不点保存不生效，可随时「撤销上次 AI 调整」，应用到站点前请管理员自行确认。
- 本地验证覆盖：插件安装启用与 1.0.0→1.1.0→1.2.0→1.3.0 升级、预置数据导入、`/nav`（含「常规导航 / 站内导航」模式切换、记忆、键盘操作、搜索过滤、空状态、窄屏、主题变量与响应式）、Console 原生后台页面（五个标签页、主题 DIY 模板/配色/形状/布局/背景/字体/开关/恢复默认/实时预览、分类/站点增删改、批量复制/移动/禁用/删除、拖拽排序、配置文件上传与校验、实时预览、导出 JSON/HTML、AI 创作生成/勾选/应用/取消/清空/三种应用方式、主题页 AI 生成样式/多轮追问/撤销/降级/未配置模型/注入防护、409 冲突、离开保护、`Ctrl+S`）、`/ai` 与 `/ai-theme` 状态机（就绪 / 未配置模型 / 未启用 AI Foundation）、`/state` 保存/乐观锁 409/校验 400、重启后配置保留。
