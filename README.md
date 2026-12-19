# plugin-nav（网址导航 Halo 插件）

[![Release](https://img.shields.io/github/v/release/eunsio/plugin-nav)](https://github.com/eunsio/plugin-nav/releases)
[![License](https://img.shields.io/github/license/eunsio/plugin-nav)](LICENSE)

Halo 2.27+ 网址导航插件：把常用网址导航站搬进 Halo，站点、分类、搜索引擎与外观配置保存在 Halo 自定义模型中。

- 前台导航页：`/nav`（公开访问）
- 后台管理：Console 左侧菜单 **工具 → 网址导航**（内嵌管理单页，路径 `/nav-admin`）
- 数据存储：Halo 自定义模型 `nav.halo.run/v1alpha1 NavConfig` 的 `default` 对象
- 首次启用时自动创建一份中性预置配置（11 个分类、150 个常用站点、4 个搜索引擎），可在后台任意修改

## 构建

要求：JDK 21、Node.js 22+、pnpm。

```bash
cd plugin-nav
./gradlew build          # Windows: gradlew.bat build
```

产物：`build/libs/plugin-nav-1.0.0.jar`（已包含 UI 资源、`extensions/` 预置对象与 pinyin4j 依赖）。

其他常用任务：

```bash
./gradlew test           # Java 单元测试（NavRenderTest / NavPluginTest）
./gradlew haloServer     # 需要本地 Docker，自动起 Halo 联调
```

## 界面截图

前台导航页 `/nav`：

![前台导航页](docs/screenshots/01-front-nav.png?v=20261220)

Console 内嵌后台（工具 → 网址导航）：

![Console 后台](docs/screenshots/02-console-admin.png?v=20261220)

后台配置页（含自动获取图标开关与隐私提示）：

![后台配置页](docs/screenshots/03-admin-config.png?v=20261220)

分类与站点管理页（后台「站点」标签）：

![分类与站点管理](docs/screenshots/04-admin-groups.png?v=20261220)

## 安装到 Halo

1. 在 [Releases](https://github.com/eunsio/plugin-nav/releases) 下载最新 `plugin-nav-1.0.0.jar`，在 Halo 2.27+ 的 Console →「插件」→ 上传安装并启用。
2. 启用后访问：
   - 前台：`http://<你的站点>/nav`
   - 后台：Console 左侧菜单「工具 → 网址导航」；直接打开 `http://<你的站点>/nav-admin` 也可以（需已登录 Halo）。
3. 首次启用会由 Halo 创建预置 `NavConfig/default`（带 `halo.run/do-not-overwrite: "true"` 标签，插件重启/升级不会覆盖你在后台改过的配置）。

> 如果 Console 左侧菜单里没看到「工具 → 网址导航」，把侧边栏向下滚动即可（它排在「系统」分组下面）。

## 功能特性

| 能力 | 说明 |
|---|---|
| 数据存储 | Halo 自定义模型 `NavConfig`（`nav.halo.run/v1alpha1`），单个 `default` 对象 |
| 登录与权限 | 复用 Halo 账号与角色模板 `plugin-nav-role-manage`，不引入独立口令与会话 |
| 前台渲染 | 由 Halo 实时渲染 `/nav`，保存即生效，无需发布静态页；也可「导出 HTML」下载当前页面 |
| 后台入口 | Console 菜单「工具 → 网址导航」（iframe 内嵌 `/nav-admin`），支持分类/站点/搜索引擎/Logo/页脚/页脚链接/数据导入导出 |
| 搜索 | 多搜索引擎切换；站点支持名称、拼音全拼与首字母搜索（如 `xxt` → 学习通） |
| 外观 | 分组面板 + 等宽网格布局（桌面 5 列，按宽度收敛为 4/3/2 列）、深浅色与多套配色（本机 `localStorage['nav-device-theme']` 记忆）、时钟开关、网站 Logo |
| 图标 | 站点首字徽标（默认统一风格）或自定义图标地址 / 本地图片；可选开启第三方 favicon.im 自动取图标（默认关闭） |

### 与市场已有导航插件的差异

应用市场里已有一些网址导航类插件（例如 Palette Nav 等），本插件的定位与取舍是：

- **数据模型**：配置保存在 Halo 自定义模型 `nav.halo.run/v1alpha1 NavConfig`（单个 `default` 对象）中，可直接在 Console 里查看/编辑/导出，不依赖额外的外部存储或主题模板；升级、备份都跟随 Halo 自身的扩展机制。
- **前后台一体**：前台 `/nav` 由 Halo 实时渲染，改完即生效，不使用独立静态构建；后台是 Console 左侧菜单内的管理页，复用 Halo 账号鉴权，不引入第二套口令与会话。
- **内置能力**：多搜索引擎切换、时钟、分类/站点分组、名称/拼音/首字母搜索、深浅色与配色切换、站点图标（自定义 URL / 本地上传 / 可选第三方 favicon 开关且默认关闭）。
- **权限模型**：角色模板按最小权限拆分（只读接口与保存接口分离），不是通配符授权。
- **轻量**：除可选的中文拼音搜索库 pinyin4j 外无额外服务端依赖，不需要外部数据库、Redis 或第三方统计。

## 接口

### Console API（需要 Halo 登录 + 权限）

Group：`console.api.nav.halo.run/v1alpha1`，前缀 `/apis/console.api.nav.halo.run/v1alpha1`

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/session` | 当前登录用户（`{authed:true, username}`） |
| GET | `/state` | 读取配置 |
| PUT | `/state` | 保存配置（`rev` 乐观锁，过期返回 409 + `{error, state}`；校验失败返回 400 + `{error}`） |
| GET | `/export` | 导出 JSON（`nav-site.json`） |
| GET | `/html` | 按当前已保存数据渲染并下载 `index.html` |

权限：超级管理员默认可访问；其他用户需要管理员在「用户 → 角色」中为其分配角色模板 **管理网址导航**（`plugin-nav-role-manage`，由 `extensions/role-template.yaml` 提供）。角色模板按最小权限授权：`session` / `export` / `html` 只读（`get`），`state` 为 `get` + `update`。登录、改密、退出统一使用 Halo 账号，本插件不提供独立口令入口。

### 页面路由

| 路径 | 说明 |
|---|---|
| `GET /nav`、`GET /nav/` | 前台导航页（公开，`Cache-Control: no-store`） |
| `GET /nav-admin` | 管理页面（需要已登录且具备管理权限的 Halo 用户） |

## 数据模型

`src/main/java/run/halo/nav/NavConfig.java` 定义扩展：

```text
apiVersion: nav.halo.run/v1alpha1
kind: NavConfig
metadata.name: default
spec:
  settings: { title, footer, logo, showClock, iconMode, faviconEnabled, engines[] }
  groups: [{ id, name, disabled, items: [{ id, name, url, icon, iconHost, tint, letterColor, initial, disabled }] }]
  updatedAt, rev
```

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
├── src/main/java/run/halo/nav/
│   ├── NavPlugin.java           # 插件入口：注册/注销 NavConfig Scheme
│   ├── NavConfig.java           # 自定义模型（spec / settings / groups / items / engines）
│   ├── NavConfigService.java    # ReactiveExtensionClient 读写 + 乐观锁 + 默认配置
│   ├── NavValidator.java        # 校验与规范化、默认配置
│   ├── NavRender.java           # 前台/后台 HTML 渲染、页脚链接、徽标、拼音搜索键
│   ├── NavConsoleEndpoint.java  # Console API（CustomEndpoint，console.api.nav.halo.run）
│   └── NavPageRouter.java       # /nav、/nav-admin 路由与登录校验
├── src/main/resources/
│   ├── plugin.yaml
│   ├── logo.png
│   ├── extensions/nav-config.yaml     # 预置分类与站点
│   ├── extensions/role-template.yaml  # 角色模板 plugin-nav-role-manage
│   └── web/nav.html / admin.html      # 前台/后台页面模板（占位符 + Halo 适配）
├── src/test/java/run/halo/nav/        # 单元测试
└── ui/                                # Console UI（Vue，菜单页面内嵌 /nav-admin）
```

## 隐私说明

- 本插件不收集、不上传任何用户数据，没有自建统计或埋点。
- 页面渲染完全在 Halo 服务端完成，`/nav` 与后台页面只读取本插件自己的 `NavConfig` 对象。
- **唯一的第三方请求是 `favicon.im`，且默认关闭**：当后台「配置 → 基本信息 → 自动获取站点图标」被开启后，未单独设置图标的站点/搜索引擎会由访客浏览器直接向 `https://favicon.im/<域名>?size=64` 请求图标，此时访客的 IP、User-Agent 与所访问的域名会发送给该第三方服务。关闭时（默认）页面不发起任何第三方图标请求，徽标显示站点名称首字。
- 站点图标推荐使用「更多设置 → 图标地址」自行填写 https 图片地址或上传本地图片（转换为内联 data URI 存在 Halo 中，不经过第三方）。
- 访客在前台右上角调色板选择的配色、深浅色偏好只写入浏览器 `localStorage`（`nav-device-theme`、`nav-theme`），不会上传服务器。

## 第三方依赖与许可

| 组件 | 版本 | 许可 | 用途 |
|---|---|---|---|
| `com.belerweb:pinyin4j` | 2.5.1 | BSD 2-Clause | 由中文站点名生成全拼、分词拼音与首字母搜索键（已随 JAR 打包）。该项目已多年未发新版，仅做离线汉字转拼音之用，不联网、不处理用户输入之外的任何数据；其能力已由 `NavValidator`/`NavRender` 的少量调用封装，如后续需要替换只影响 `NavRender.searchKey` |
| Halo API (`run.halo.app:api`) | 2.27.4 | GPL-3.0 | 编译期依赖，由 Halo 运行时提供 |

本插件以 GPL-3.0 发布，许可证全文见仓库根目录 [`LICENSE`](LICENSE)。

## 卸载与数据清理

- **禁用插件**（Console → 插件 → 停用）：`/nav`、`/nav-admin` 与 Console API 停止服务，`NavConfig/default` 保留不动；重新启用后数据仍在。
- **卸载插件**（Console → 插件 → 卸载）：Halo 只移除插件 JAR，**不会自动删除自定义模型 `NavConfig/default`**，重新安装后可继续使用原数据。
- 如彻底不想保留数据，卸载前后均可手动删除：Console → 插件 → 本插件 → 「自定义模型 / NavConfig」中删除 `default` 对象；或用 `kubectl`/API 删除 `navconfigs.nav.halo.run` 下的 `default`。删除后再次启用会按预置 `extensions/nav-config.yaml` 重新创建一份。
- 迁移或备份：后台「配置 → 数据 → 导出 JSON」，或直接查看 `NavConfig/default` 的 `spec`。

## 支持与反馈

- 问题反馈：<https://github.com/eunsio/plugin-nav/issues>
- 源码仓库：<https://github.com/eunsio/plugin-nav>
- 安装、升级中遇到问题请附上 Halo 版本、插件版本与相关日志（Console → 系统 → 日志）。

## 发布验收记录

- Commit / tag：`main` 分支（v1.0.0 整改提交，见仓库提交记录）；`v1.0.0`
- 插件版本：`1.0.0`（`plugin.yaml` `spec.version` 与 JAR 文件名一致）
- 制品：`build/libs/plugin-nav-1.0.0.jar`
- 测试过的 Halo 版本：2.27.4（H2，Windows 本地，deployment 模式）
- 单元测试：`./gradlew test` — NavRenderTest 12 项 + NavPluginTest 1 项，全部通过
- 干净安装：通过（上传 JAR → 启用 → 预置配置创建 → `/nav` 200）
- 升级：无上一正式版（首版）
- 禁用 / 重新启用：通过（`/nav` 恢复 200，`NavConfig/default` 数据保留）
- 卸载 / 重新安装：通过（卸载后 `/nav` 不再由插件提供；重装后原 `NavConfig/default` 仍可用）
- 证据：见 `.workbuddy/memory/2026-12-19.md` 运行记录
- 预置数据更新（2026-12-19 晚）：调整为 11 个分类、150 个常用站点，站点徽标统一为默认风格（无自定义底色）
- 布局调整（2026-12-19 晚）：前台 `/nav` 改为分组面板 + 等宽网格（桌面 5 列，递减 4/3/2 列），分组标题右侧带站点数量；每个分组的站点数按 5 列对齐，分类顺序按使用频率重排
- Logo 更新（2026-12-19 晚）：内置 `logo.png` 换为 512×512 透明底新标识（网页头图、后台、页面 favicon 同步生效），上架资料 `deploy/store-assets/logo.png` 同步提供
- 图标与预览修复（2026-12-20）：内置 Logo 改由插件路由 `/nav/logo.png` 提供（不再依赖站点根路径，后台「预览」标签页 Logo 正常显示）；Console 侧边栏「工具 → 网址导航」菜单图标由通用图标改为新 Logo 同款（云朵 + 纸飞机，内联 SVG，随主题色自适应）

## 已知说明

- 目标 Halo：`>=2.27.0`（`run.halo.tools.platform:plugin:2.27.4`，Java 21）；本地在 Halo 2.27.4 + H2 上实测通过。
- 首次启用时创建的预置分类/站点（11 个分类、150 个站点）只是示例数据，首次初始化后即可在后台删除或替换，不影响安装与卸载。
- 本地验证覆盖：插件安装启用、预置数据导入、`/nav`、`/nav-admin`、Console 菜单内嵌页面、`/state` 保存/乐观锁 409/校验 400、导出 JSON/HTML、重启后配置保留。
