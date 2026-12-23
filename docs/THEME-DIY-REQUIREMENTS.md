# plugin-nav 导航主题样式 DIY 自定义 —— 需求分析

> 状态：**已实现并验证（P0 v1.2.0 + AI 生成主题 v1.3.0）**。调研基线：`in12s/plugin-nav` 提交 `5744073`（`v1.1.0`：AI 创作 + 四个后台标签页）；P0 手工 DIY 见 `v1.2.0`（端到端实测 61/61 项，`docs/MANUAL-TEST.md` 第 10 节，验收清单见 §10）；**AI 生成主题已提前交付于 `v1.3.0`**（原 P1 第 7 项：提示词 → AI 生成/调整样式 → 实时预览 → 不自动保存，端到端 46/46 项，见 `docs/MANUAL-TEST.md` 第 11 节，验收清单见 §11）。
> 已确认范围：P0 全量参数（6 色 + 圆角 + 卡片样式 + 密度 + 列数 + 最大宽度 + 背景纹理 + 字体 + 动效 + 搜索框 + 默认深浅 + 访客覆盖开关）；独立「主题」标签页（`站点 / 配置 / 主题 / 预览 / AI 创作`）；访客调色板保留且可由 `allowVisitorOverride` 关闭；版本 `1.2.0` 已发布，`1.3.0`（AI 生成主题）亦已实现并发布。
> 范围：把当前「访客本机配色偏好」升级为「站点管理员可持久化配置的导航主题（配色 + 形状 + 布局 + 背景 + 字体 + 动效 + 访客覆盖策略）」，并在 Console 提供所见即所得的 DIY 面板；`v1.3.0` 起在主题页提供「AI 生成样式」对话面板（提示词生成/多轮调整/一键撤销/对比度自动修正，参考应用市场「登录工坊」的 AI 设计交互）。

---

## 1. 结论摘要

| 结论 | 说明 |
| --- | --- |
| **可行，且不需要新存储模型** | 在 `NavConfig.Spec.Settings` 新增嵌套对象 `theme`（`@JsonInclude(NON_NULL)`），随 `spec` 原子保存，天然复用 `rev` 乐观锁、409 冲突、`/export`、`/html` 导出与 `NavValidator` 归一路径。 |
| **能力从「换 6 个颜色」升级为「完整主题」** | P0 覆盖：配色（浅/深各 3 色）、圆角、卡片样式、密度、列数、最大宽度、页面背景纹理、字体族、动效开关、搜索框显隐、默认深浅模式、是否允许访客本机覆盖配色。 |
| **推荐入口：Console 新增「主题」标签页** | `/console/nav` 的 `VTabs` 由 4 个变 5 个：`站点 / 配置 / 主题 / 预览 / AI 创作`。主题页 = 左侧 DIY 控件 + 右侧内嵌实时预览（`postMessage` 推送未保存的 `theme`）。 |
| **推荐优先级：管理员主题为站点默认，访客本机偏好为可选覆盖** | 延续现状（访客右上角 8 套调色板 + 自定义 6 色存 `localStorage`）；新增 `allowVisitorOverride`（默认 `true`），设为 `false` 时前台隐藏调色板入口并忽略本机偏好。 |
| **实现方式：CSS 变量 + 白名单枚举，不做任意 CSS 注入** | 服务端 `NavRender.themeCSS(settings)` 输出 `:root` / `[data-theme="dark"]` 变量；颜色一律 `^#[0-9a-fA-F]{6}$`，形状/布局参数一律白名单枚举或 `clamp` 后的数字；**不接受任何用户输入的 CSS 片段、`url()`、字体文件或脚本**。 |
| **不引入外部资源** | 字体只用系统字体栈（无衬线 / 衬线 / 圆体 / 等宽），不加载 Google Fonts 等 CDN，避免隐私、可用性与审核问题。 |
| **预设库放前端，服务端只做校验** | 服务端不硬编码多套主题模板，仅校验取值域并补默认值；预设模板（配色 + 形状组合）由后台 `theme.ts` 与前台 `nav.html` 各自持有（前台只消费 `theme.light/dark` 已解析颜色，不依赖模板库）。 |
| **版本建议 `1.2.0`** | 向后兼容的新功能（旧配置 `theme == null` 时等同于当前默认「晨雾蓝」）。实现 + 实测后再发 Release 并更新上架材料；若 `1.1.0` 尚未提交应用市场，可合并为 `1.2.0` 一次提交。 |

---

## 2. 背景与目标

### 2.1 现状

前台已有的「主题」能力只有三件事：

1. **内置 CSS 变量**：`:root` 与 `[data-theme="dark"]` 共约 22 个变量（`--accent-light/--accent-dark/--accent/--accent-soft/--g-light-a/--g-light-b/--g-dark-a/--g-dark-b/--bg-fallback/--surface/--text/--muted/--line/--tile/--tile-bd/--tile-shadow/--letter/--hover/--panel-shadow` 等），由 `NavRender.themeCSS()` **硬编码输出固定晨雾蓝**。
2. **访客本机配色**：右上角调色板 `#paletteBtn` + `#paletteMenu`（8 套预设 `mist/mint/forest/violet/peach/sand/berry/slate`，再加「自定义」弹窗 `#customModal` 调 6 色），写入 `localStorage` 键 `nav-device-theme`（兼容旧键 `nav-palette-v2`），`applyColors(c)` 只改写上述 9 个颜色变量；**不入库，换设备即回到默认晨雾蓝**。
3. **深浅模式**：`#theme` 按钮切换 `<html data-theme>`，写 `nav-theme`，首访按 `prefers-color-scheme`。

也就是说，站长能改标题、页脚、Logo、时钟、搜索引擎、站内内容开关，但**无法决定导航页长什么样**：配色改了只对自己生效，布局/圆角/密度/列数/背景全部写死在 `nav.html` 的 CSS 里。

### 2.2 目标

- **G1** 站长在后台用**表单 + 实时预览**完成主题 DIY：改颜色、圆角、卡片样式、密度、列数、最大宽度、背景纹理、字体、动效、是否显示搜索框、默认深浅模式，**所见即所得**，点保存后对全站访客生效。
- **G2** 提供**主题模板库**（一键套用整套「配色 + 形状 + 布局」），打开 DIY 的成本为零；套用后仍可逐项微调。
- **G3** 访客体验不倒退：现有 8 套调色板 + 自定义配色仍可用（除非站长关闭）；深浅切换可用；`localStorage` 旧键兼容。
- **G4** 零额外请求、零外部依赖、无注入面：全部样式由服务端计算出的 CSS 变量 + 固定选择器承载。
- **G5** 完全兼容旧数据：旧配置、预置数据（11 分类 / 150 站点）不迁移、不报错，渲染结果与现状逐像素一致。

### 2.3 非目标（本期明确不做）

- 不做页面搭建器：不能拖拽排序区块、不能增删 HTML 结构、不能写自定义 CSS/HTML/JS。
- 不上传字体、不加载外部字体/CDN、不支持 `url()` 背景图片（P1 再评估内置纹理之外的自定义背景）。
- 不做「多套主题方案」的命名保存与按时间/节日切换（P1/P2）。
- ~~不做 AI 生成主题（P1，复用 AI Foundation 结构化输出）~~ → **已在 `v1.3.0` 实现**（见 §5 FR8 第 7 项与 §11）。仍不做的事：不让 AI 直接输出 CSS/HTML/JS，不做对话式生成主题「内容/站点」，不引入新的 AI 依赖（仅复用既有 AI Foundation 可选依赖）。
- 不改 `NavConfig` 的 `groups`/`engines`/`siteContent`/`iconMode` 行为，不改前台安全模型与站点图标首字徽标策略。

---

## 3. 现状约束（代码事实，来自本仓库）

| 项 | 事实（文件 / 行号 / 键名） | 对主题 DIY 的影响 |
| --- | --- | --- |
| 配置结构 | `NavConfig.Settings{ title, footer, logo, showClock, iconMode, faviconEnabled, engines[], siteContent{...} }`（`NavConfig.java` L79-90），**无任何主题/样式字段** | 新增嵌套 `Theme theme`，其余字段不动；`showClock` 复用配置页现有开关，主题页不重复提供（避免双写） |
| 服务端样式 | `NavRender.themeCSS()`（L623-668）无参数、硬编码晨雾蓝 9 色 + `--surface/--text/--muted/--line/--tile/--tile-bd/--tile-shadow/--letter/--hover/--panel-shadow`；调用点 L90 `vars.put("__NAV_THEME_CSS__", themeCSS())`；`/html` 导出也走 `render.renderPage(spec, groups)`（`NavConsoleEndpoint` L115） | 改为 `themeCSS(settings)`，导出与预览自动跟随；保留无参重载或默认参数以兼容 `NavRenderTest` |
| 占位符机制 | `PLACEHOLDER = __NAV_[A-Z0-9_]+__`，现有 11 个：`__NAV_TITLE__ / __NAV_THEME_CSS__ / __NAV_BRAND_HREF__ / __NAV_LOGO__ / __NAV_CLOCK_HIDDEN__ / __NAV_FIRST_ENGINE_LABEL__ / __NAV_ENGINE_OPTIONS__ / __NAV_WEB_GROUPS__ / __NAV_SITE_GROUPS__ / __NAV_MODES_HIDDEN__ / __NAV_FOOTER__` | 新增 `__NAV_THEME_ATTRS__`（输出到 `<html ...>`，如 ` data-motion="off" data-search="off" data-allow-override="false" data-default-mode="dark"`，全部白名单拼接） |
| 前台 HTML 结构 | `<html lang="zh-CN" data-theme="light">`；`body::before/::after` 两层背景（浅/深各一组 `radial-gradient + linear-gradient`，深色用 opacity 切换 L26-48）；`header > .topbar`（`.brand` + `#paletteBtn` + `#theme`）、`.clock#clock`、`.bar > form.search#sf`、`.modes#modes`、`main#app`、`footer#siteFooter`、`#customModal` | 背景纹理加一层 `--bg-pattern` 变量叠在 `body::before` 最前面；搜索框显隐作用于 `.bar`；其余结构不变 |
| 固定写死的尺寸 | `.topbar/.bar/.modes/main/footer` `max-width:1120px`（L53/111/286/339/589）+ 左右 `32px` padding（≤680px 为 `18px`）；`section{border-radius:18px;padding:16px 20px 20px}`（L344-352）；`.grid{grid-template-columns:repeat(5,minmax(0,1fr));gap:7px}`（L387-390，媒体查询 `≤1040→4`、`≤820→3`、`≤680→3`、`≤620→2`）；`.card{min-height:54px;border-radius:12px}`（L392-398）；`.badge{36×36;border-radius:11px}` | 改为变量：`--page-max`、`--panel-radius`、`--panel-pad`、`--card-radius`、`--badge-radius`、`--card-min-h`、`--grid-gap`、`--cols`；媒体查询断点保留，列数自定义只在宽屏生效 |
| 卡片底色 | `.card{background:color-mix(in srgb,var(--text) 3.2%,transparent)}`，hover 用 `--accent` 混色 + `translateY(-1px)`；`.badge` 用 `--tile/--tile-bd/--letter`（`#tile` 在主题 CSS 里固定 `#ffffff` / 深色 `rgba(255,255,255,.055)`） | `card` 样式枚举映射为 4 组变量（`soft`=现状 / `outline`=透明+边框 / `solid`=实底+阴影 / `ghost`=无底无边，hover 才显） |
| 主题 JS | `nav.html` L768-891：`PRESETS`(8) / `customPalette` / `PALETTES` / `DEVICE_KEY='nav-device-theme'` / `COLOR_KEYS=['accent','bgTop','bgBottom','accentDark','bgTopDark','bgBottomDark']` / `isHex` / `normalizeColors` / `readDevicePref` / `writeDevicePref`（`IN_FRAME` 直接 return）/ `colorsOfPref` / `applyColors`（只写 9 个颜色变量）/ `resetColors` / `applyThemeState` / `currentPaletteId` | 保留这套访客逻辑，前面加一层「站点主题」：`themeCSS` 已输出管理员颜色，`applyColors` 只在本机偏好存在且 `allowVisitorOverride` 时覆盖；`allowVisitorOverride=false` 时 `readDevicePref()` 返回 null、隐藏调色板按钮、不写 `nav-device-theme`（**不清除已有值**） |
| 深浅模式 | L770-777：`root.dataset.theme = savedTheme || (prefers-color-scheme:dark ? 'dark':'light')`；`STORAGE_KEY='nav-theme'` | 改为 `savedTheme || (defaultMode==='system' ? prefers : defaultMode)`；访客点击仍写 `nav-theme` 并立即覆盖 |
| 后台预览同步 | `PreviewTab.vue` L22-44：`liveSettings()` 只返回 `{title, footer, logo, showClock, showModes}`；`postMessage({type:'nav-theme', settings})`；`nav.html` L969-973 监听只调 `applyLiveBrand(settings)`，**不同步任何配色/主题**（注释：「配色由 iframe 自己读取本机偏好」） | `liveSettings()` 加 `theme` + `previewMode`；`nav.html` 新增 `applyLiveTheme(theme, previewMode)`，在 iframe 内用内联 CSS 变量覆盖已保存主题，并按 `previewMode` 强制 `data-theme` |
| 后台页面 | `NavAdminView.vue` L212-223：`VTabItem id="sites" / "config" / "preview" / "ai"`；全局底部 `.nav-savebar`（`dirty` 提示 + 保存/放弃）、`Ctrl+S`、409 冲突弹窗、离开守卫 | 新增 `id="theme" label="主题"`，插在 `config` 与 `preview` 之间；沿用同一保存条与守卫，不新增保存入口 |
| 配置页 | `SettingsTab.vue` 5 张 `VCard`：基本信息(L319) / 网站 Logo(L375) / 搜索引擎(L411) / 站内内容导航(L555) / 数据(L607)；`iconMode` 在 `NavValidator` L105 被强制 `letter` | 配置页不改；主题页面板独立 |
| 校验 | `NavValidator`：`HEX_COLOR=^#[0-9a-fA-F]{6}$`(L26)、`isHex`(L313)、`MAX_IMAGE_BYTES=300_000`、`MAX_GROUPS=30`、`MAX_ITEMS_PER_GROUP=60`、`MAX_ENGINES=20`；`normalize(spec)` 对 settings 逐项归一 | 新增 `normalizeTheme(Theme)`：颜色非法回落默认、枚举非法回落默认、数值 `clamp`；**不抛异常**（保证旧数据/手改配置不 400） |
| 后台工程 | `ui/` Vue 3 + vite，`@halo-dev/components`，`.nav-page` 前缀 + `console.css`（1551 行）规避宿主 preflight 抹边框 | 主题页控件全部带 `.nav-page` 作用域；`input[type=color]` 需显式 `border-width/style/color` |
| 测试基线 | Java 67 项（`NavRenderTest 16` 等）、UI 19 项（`node --test tests/*.test.ts`） | 新增 `NavThemeTest`（Java）+ `tests/theme.test.ts`（UI），基线只增不减 |
| 版本 | `gradle.properties version=1.1.0`；`plugin.yaml requires: ">=2.27.0"`、可选依赖 `ai-foundation? >=1.4.0 & <2.0.0` | 主题 DIY 无新依赖、不改 `requires`；版本升 `1.2.0` |

---

## 4. 角色、入口与场景

### 4.1 角色与入口（推荐）

- **配置者**：拥有 `plugin:plugin-nav:manage` 的 Console 管理员（超管默认拥有）→ `/console/nav` 第 3 个标签 **「主题」**（`id="theme"`）。
- **消费者**：前台 `/nav` 访客 → 看到站点主题；若 `allowVisitorOverride=true`（默认），仍可用右上角调色板微调本机配色与深浅。
- **不做**：不新增权限点（沿用现有 `plugin-nav-role-manage`）；不对匿名访客开放任何主题写入；`role-template.yaml` 不变（`RoleTemplateTest` 无需改）。

### 4.2 用户故事

| 编号 | 场景 | 操作 | 期望 |
| --- | --- | --- | --- |
| S1 | 换整体风格 | 打开「主题」→ 点模板「薄荷青 · 大圆角」→ 右侧预览立即变化 → 保存 | 全站访客看到新主题；刷新后保持；`/export` JSON 含 `theme` |
| S2 | 精细调配色 | 浅色主色改为 `#e11d48`、背景上 `#fff7f8`、背景下 `#fbe3e9`；深色主色 `#fb7185` | 仅改颜色，形状/布局保持；预览即时联动；未保存前不落库 |
| S3 | 调布局 | 圆角「大」、卡片「描边」、密度「宽松」、列数「4 列」、最大宽度「1280」 | 宽屏 4 列居中 1280px；窄屏仍按现有断点降列；`/nav` 与导出 HTML 一致 |
| S4 | 换背景与动效 | 背景「点阵」+ 关闭动效 | 背景叠点阵纹理；卡片 hover 不再位移/过渡 |
| S5 | 关掉访客调色板 | 关闭「允许访客在本机覆盖配色」→ 保存 | 前台右上角调色板图标与自定义配色弹窗消失；已有 `nav-device-theme` 被忽略但不清除 |
| S6 | 恢复默认 | 「恢复默认主题」二次确认 → 保存 | 回到晨雾蓝 + 默认形状（与 `v1.1.0` 前台一致） |
| S7 | 预览未保存改动 | 在「预览」标签页改主题项 | 预览 iframe 实时跟随；顶栏可切「浅色 / 深色 / 跟随系统」仅影响预览 |
| S8 | 旧站点升级 | 升级到 `1.2.0` 不保存任何配置，直接看 `/nav` | 与升级前完全一致（`theme==null` 视为默认） |
| S9 | 并发冲突 | 两个窗口都改主题，后保存者触发 409 | 走现有冲突弹窗；重载后主题为最新已保存值 |

---

## 5. 功能需求

### FR1 数据模型：`settings.theme`（P0）

在 `NavConfig.Settings` 增加 `private Theme theme;`（getter/setter，`@JsonInclude(NON_NULL)`）。`Theme` 为 `NavConfig` 的静态内部类（非独立 GVK），字段建议：

```json
"theme": {
  "preset": "mist",
  "defaultMode": "system",
  "light": { "accent": "#3b5bfd", "bgTop": "#f8fbff", "bgBottom": "#e3e9f4" },
  "dark":  { "accent": "#8496ff", "bgTop": "#101319", "bgBottom": "#0d1016" },
  "radius": "md",
  "card": "soft",
  "density": "normal",
  "columns": 0,
  "maxWidth": 1120,
  "background": "gradient",
  "font": "system",
  "motion": true,
  "showSearch": true,
  "allowVisitorOverride": true
}
```

**取值域与默认值表**

| 字段 | 类型 | 取值 | 默认 | 含义 |
| --- | --- | --- | --- | --- |
| `preset` | string | 内置模板 id（如 `mist/mint/forest/violet/peach/sand/berry/slate/paper/midnight/neon/wood`）或 `custom`；长度 ≤32、`[a-z0-9-]` | `mist` | 仅记录来源模板；颜色与形状值以实际字段为准；若与模板不一致由后台写为 `custom`，服务端只做格式校验 |
| `defaultMode` | enum | `system` / `light` / `dark` | `system` | 访客首次访问的深浅模式；访客仍可手动切换 |
| `light.accent` | hex | `^#[0-9a-fA-F]{6}$` | `#3b5bfd` | 浅色主色 |
| `light.bgTop` / `light.bgBottom` | hex | 同上 | `#f8fbff` / `#e3e9f4` | 浅色背景渐变起止 |
| `dark.accent` | hex | 同上 | `#8496ff` | 深色主色 |
| `dark.bgTop` / `dark.bgBottom` | hex | 同上 | `#101319` / `#0d1016` | 深色背景渐变起止 |
| `radius` | enum | `none` / `sm` / `md` / `lg` | `md` | 圆角：panel 16/18/22/26、card 8/12/16/20、badge 8/11/14/18 |
| `card` | enum | `soft` / `outline` / `solid` / `ghost` | `soft` | 卡片样式（`soft` 为现状） |
| `density` | enum | `compact` / `normal` / `cozy` | `normal` | 密度：卡片最小高 46/54/62、网格 gap 6/7/10、区块 padding 12·16 / 16·20 / 20·26 |
| `columns` | int | `0`(自动=5) / `4` / `5` / `6` | `0` | 宽屏列数；≤1040/820/620 断点仍按现有规则降列 |
| `maxWidth` | int | `960` / `1120` / `1280` / `1440` | `1120` | 页面内容最大宽度 |
| `background` | enum | `gradient` / `plain` / `grid` / `dots` | `gradient` | 背景：渐变（现状）/ 纯色 / 细网格线 / 点阵 |
| `font` | enum | `system` / `serif` / `round` / `mono` | `system` | 系统字体栈，不加载外部字体 |
| `motion` | bool | `true` / `false` | `true` | `false` 时禁用过渡/位移（仍保留 `prefers-reduced-motion` 生效） |
| `showSearch` | bool | `true` / `false` | `true` | 是否显示搜索框（`.bar`） |
| `allowVisitorOverride` | bool | `true` / `false` | `true` | 是否允许访客本机调色板覆盖配色；`false` 时隐藏调色板入口 |

**规则**

- `theme == null`（旧数据）→ 渲染与后台读取都按上表默认值处理；`normalize` 时若为 null 则补全为默认主题（保存后存储明确，不产生空对象/空值）。
- 任何字段非法（颜色不合法、枚举越界、数字越界）→ **回落默认值或 clamp**，不抛 `NavValidationException`，避免旧配置无法保存。
- `NavValidator` 只做值域归一，不维护模板库；`NavConfig` 不新增 GVK。

### FR2 服务端渲染：`NavRender.themeCSS(settings)`（P0）

1. 签名改为 `themeCSS(NavConfig.Settings settings)`（保留 `themeCSS()` 委托默认值，兼容现有调用与测试）。
2. 输出的 **CSS 变量清单**：

| 类别 | 变量 | 来源 |
| --- | --- | --- |
| 颜色（现有 9 个） | `--accent-light` `--accent-dark` `--accent` `--accent-soft` `--g-light-a` `--g-light-b` `--g-dark-a` `--g-dark-b` `--bg-fallback` | `theme.light/dark`（与现输出格式逐字符一致） |
| 表面/文字 | `--surface` `--text` `--muted` `--line` `--tile` `--tile-bd` `--tile-shadow` `--letter` `--hover` `--panel-shadow` | 浅/深固定中性色；`card=solid` 时 `--tile` 用 `--surface`，`card=ghost` 时 `--tile:transparent`、`--tile-bd:transparent`、`--tile-shadow:none` |
| 形状/密度/布局 | `--panel-radius` `--panel-pad` `--card-radius` `--badge-radius` `--card-min-h` `--grid-gap` `--cols` `--page-max` | `radius` / `density` / `columns` / `maxWidth` |
| 背景 | `--bg-pattern` | `gradient`→`none`；`plain`→渐变层透明（只留 `--bg-fallback`）；`grid`→`repeating-linear-gradient(...)` 常量；`dots`→`radial-gradient(...)` 常量 |
| 字体 | `--font-body` | 4 组系统字体栈常量字符串 |
| 访客覆盖 | `--accent-soft` 等不因访客覆盖而变 |

3. **HTML 属性**（新占位符 `__NAV_THEME_ATTRS__`，输出到 `<html lang="zh-CN" data-theme="light" ...>`）：
   `data-motion="off"`（`motion=false` 时）、`data-search="off"`（`showSearch=false` 时）、`data-allow-override="false"`（`allowVisitorOverride=false` 时）、`data-default-mode="system|light|dark"`；全部为服务端常量拼接，无用户输入。
4. `nav.html` 的 CSS 改动点（最小集）：
   - `.topbar/.bar/.modes/main/footer` 的 `max-width:1120px` → `var(--page-max)`；
   - `section` 的 `border-radius:18px`、padding → `var(--panel-radius)`、`var(--panel-pad)`；
   - `.grid` 的 `grid-template-columns` → `repeat(var(--cols),minmax(0,1fr))`、`gap` → `var(--grid-gap)`；
   - `.card` 的 `min-height` → `var(--card-min-h)`、`border-radius` → `var(--card-radius)`、`background` → `var(--card-bg)`（新增，由 `card` 枚举决定）与 `border` → `var(--card-bd-width) var(--card-bd)`；hover 位移/阴影在 `data-motion="off"` 下禁用；
   - `.badge` 的 `border-radius` → `var(--badge-radius)`；
   - `body::before` 的 `background-image` 最前面加 `var(--bg-pattern),`；
   - `html[data-motion="off"] *, html[data-motion="off"] *::before, html[data-motion="off"] *::after{transition:none!important;animation:none!important}`；`html[data-motion="off"]{scroll-behavior:auto}`；
   - `[data-search="off"] .bar{display:none}`；
   - `[data-allow-override="false"] #paletteBtn{display:none}`。
5. `motion=false` 时，若访客系统开启 `prefers-reduced-motion`，现有媒体查询仍生效（两者取更严格者）。
6. 响应式断点（1040/820/680/620）保持不变，`--cols` 只在宽屏生效。

### FR3 访客端 JS：站点主题 + 本机覆盖（P0）

- 初始深浅：`root.dataset.theme = savedTheme || (defaultMode==='system' ? prefersDark : defaultMode)`；`savedTheme` 仍读 `nav-theme`。
- 初始配色：服务端已输出管理员主题；若 `allowVisitorOverride` 且 `readDevicePref()` 命中 → `applyColors(colorsOfPref(pref))` 覆盖 9 个颜色变量（现行逻辑不变）。
- `allowVisitorOverride=false`：`readDevicePref()` 直接返回 `null`；`writeDevicePref()` 不写；`#paletteBtn` 由 CSS 隐藏且 `#customModal` 不可打开；**不调用 `localStorage.removeItem(DEVICE_KEY)`**（站长重新打开开关后本机偏好原样恢复）。
- `#theme` 按钮、`storage` 事件跨标签页同步、`IN_FRAME` 保护（iframe 内不读写 `localStorage`）全部保持。
- 兼容旧键 `nav-palette-v2`（`readDevicePref` 现有分支不动）。
- 无 JS 时（禁用脚本）：服务端 CSS 已含管理员主题，页面仍正确显示（只是调色板不可用）；`data-theme` 默认 `light`，与现状一致。

### FR4 后台「主题」标签页（P0）

**布局**：`ThemeTab.vue`，两栏（≥1200px：左控件 44% / 右预览 56%；窄屏纵向堆叠），整体前缀 `.nav-page`。

1. **模板库**：卡片网格（约 12 套，含 `mist 晨雾蓝`、`mint 薄荷青`、`forest 森林绿`、`violet 藕荷紫`、`peach 暖桃橙`、`sand 暖沙米`、`berry 暮光粉`、`slate 石墨灰`、`paper 纸白极简`、`midnight 夜航深蓝`、`neon 霓虹赛博`、`wood 暖木阅读`）。每张缩略图用 CSS 画（迷你渐变背景 + 迷你卡片 + 主色圆点，含圆角/密度示意），不用图片资源。点击即把整套参数写入 `spec.settings.theme` 并 `markDirty()`（不落库）。
2. **DIY 控件组**：
   - 配色：浅色 3 个 / 深色 3 个 `input[type=color]` + `#rrggbb` 文本框（失焦校验），每色旁有「重置为模板值」小按钮；可直接开启（`<details>`）高级项（P1：`surface/text` 覆盖）。
   - 形状与布局：圆角 / 卡片样式 / 密度（分段按钮，带文字说明与迷你示意）；列数（自动 / 4 / 5 / 6）、最大宽度（960 / 1120 / 1280 / 1440）分段按钮。
   - 背景：4 个缩略选项（渐变 / 纯色 / 网格 / 点阵）。
   - 字体：4 个（默认无衬线 / 衬线 / 圆体 / 等宽），旁附示例文字。
   - 开关：动效、显示搜索框、允许访客在本机覆盖配色（附说明「关闭后前台隐藏调色板入口，访客已保存的本机配色会被忽略但不会被删除」）。
   - 底部：恢复默认主题（二次确认 `VModal`/`useDialog`，确认后只改本地草稿，仍需点保存）。
3. **实时预览**：内嵌 iframe（`${CONTEXT_PATH}/nav?t=...`），顶栏含「浅色 / 深色 / 跟随系统」预览开关与「刷新预览」按钮。任一控件变动 → 防抖 120ms → `postMessage({type:'nav-theme', settings})`，其中 `settings` 含 `theme`（纯对象深拷贝）与 `previewMode`。
4. **不新增保存路径**：改动只进本地 `spec`，沿用底部 `.nav-savebar`、`Ctrl+S`、`dirty` 离开守卫、`rev` 409 冲突弹窗。
5. **可访问性**：所有分段按钮为原生 `button` + `aria-pressed`；颜色输入有 `aria-label`；开关用 `role="switch"` 或原生 checkbox。
6. **对比度提示（软校验，不阻断）**：当 `accent` 与 `bgTop`、或深色 `accentDark` 与 `bgTopDark` 的 WCAG 相对亮度对比 < 3:1 时，在颜色组下方显示一行轻提示「主色与背景对比度较低，可能影响可读性」；不阻止保存。

### FR5 预览与「预览」标签页联动（P0）

- `PreviewTab.vue`：`liveSettings()` 增加 `theme: JSON.parse(JSON.stringify(s.theme))`（脱 Vue 代理）与 `previewMode`（`preview` 页默认 `system`）；`settingsKey()` 把 `theme` 的稳定序列化纳入比较；说明文案更新为「标题、页脚、Logo 与主题修改后会实时同步」。
- `nav.html`：`message` 监听改为 `applyLiveBrand(settings)` + `applyLiveTheme(settings.theme, settings.previewMode)`。
  - `applyLiveTheme` 在 iframe 内按与服务端相同的规则把 `theme` 写入 `root.style` 变量与 `root.dataset` 属性，并设 `root.dataset.theme = previewMode==='system' ? prefers : previewMode`；`theme` 为空时按默认处理。
  - 仅当 `e.origin === location.origin` 且 `e.data.type === 'nav-theme'` 时处理（现状保持）。
- 前台真实访问（非 iframe）不经过 `applyLiveTheme`，只消费服务端 CSS。

### FR6 导出与兼容（P0）

- `GET /export` 的 JSON 自动包含 `theme`（`spec` 直接序列化，无需改逻辑）；导出后重新导入（P1 的导入功能）时主题一并恢复。
- `GET /html` 导出的 `index.html` 内联已保存主题（走 `render.renderPage`），与 `/nav` 一致。
- 预置数据（11 分类 / 150 站点）与旧 `NavConfig` 对象反序列化不得因缺少 `theme` 报错（`@JsonInclude(NON_NULL)` + null 防御）。

### FR7 文档与上架材料（P0）

- `README.md`：功能表新增「主题 DIY」行；「取舍」补一条「主题只暴露白名单参数，不做自定义 CSS」；截图新增 `06-theme-diy.png`；隐私说明补一句「主题配置保存在站点 `NavConfig`，不新增第三方请求」。
- `docs/MANUAL-TEST.md`：新增第 10 节（主题 DIY 验证：模板套用、6 色修改、形状/布局/背景/字体/动效、访客覆盖开关、旧数据升级、导出、409、窄屏、`prefers-reduced-motion`、无障碍）。
- `deploy/store-assets/SUBMIT.md`：版本号 `1.2.0`、版本说明、审核说明段、截图表补 `06`、自查清单补主题项。
- `plugin.yaml`：`spec.version: "1.2.0"`；`description` 可补「可自定义主题外观」；不改 `requires` 与 `pluginDependencies`。

### FR8（P1，后续轮次）

1. 主题 JSON 导入/粘贴（粘贴 → 校验 → 应用为草稿）、复制主题 JSON。
2. 随机配色 / 按主色自动生成协调的浅深色板（HSL 派生）。
3. 字体上传或自定义字体栈（内联 woff2，需大小上限与格式校验，评估后再定）。
4. 多套主题方案保存与切换（需新模型或 `themes[]`；涉及命名、删除、默认项）。
5. 按导航模式（常规 / 站内）或按 `prefers-color-scheme` 差异化形状参数；深浅模式锁定（不允许访客切 `#theme`）。
6. 更多布局：列表式 / 紧凑行式 / 居中窄栏；卡片内图标形状（圆/方/隐藏）。
7. **AI 生成主题（已完成，`v1.3.0`，提前于 P1 交付）**：提示词 → AI 生成/调整 `theme` 参数 → 合并到草稿并实时预览。实现要点：
   - **接口**：`POST /console.api.eunsio.github.io/v1alpha1/ai-theme`，请求 `{prompt, current, history[]}`，响应 `{theme, changes[], warnings[], usage, finishReason}`；可用性复用 `GET /ai`；新增权限资源 `ai-theme: ["create"]`（资源级授权，不授 list/update/delete/patch），仍复用 AI Foundation 可选依赖与 `NavAiBridge` 错误映射。
   - **白名单与合并**：服务端 `NavAiThemeMapper` 只接受 12 个样式字段（`defaultMode/light/dark/radius/card/density/columns/maxWidth/background/font/motion/showSearch`），拒绝 `preset`/`allowVisitorOverride`，未知键与非法值一律忽略并计入 `warnings`；以 `normalizeTheme(current)` 为基线合并后 `diff` 出中文改动清单；无改动返回 422 `ai-no-change`，非对象返回 422 `ai-invalid-output`。
   - **对比度**：`contrastIssues` 命中（< 4.5:1）时自动让模型修正一次（温度 0.15），修正失败保留首次结果并附提示；3.0~4.5 给「略低」警告，< 3.0 给「偏低」警告。
   - **交互**：主题页左侧模板/控件下方新增 AI 对话面板（示例提示词、Enter 生成 / Shift+Enter 换行、生成中可取消、历史最近 8 条多轮追问、结果改动列表与「已应用到草稿」、一键撤销回到生成前并回退历史）；生成结果只写入本地草稿并 `markDirty()`，**不自动保存**，仍由底部「保存」落库；409 重载/放弃修改时清空 AI 会话；未装 AI Foundation → 降级为空态卡片不影响手工 DIY，未配置默认模型 → 警告条 + 跳转 AI Foundation 设置。
   - **测试**：Java `NavAiThemeMapperTest`(8) / `NavAiThemePromptsTest`(6) / `NavAiThemeServiceTest`(8) + `NavAiEndpointTest`(+3) + `RoleTemplateTest` 断言；UI `tests/theme-ai.test.ts`(7)；端到端 `theme-ai-e2e.mjs` 46/46（真实模型）与 RBAC 验证，详见 `docs/MANUAL-TEST.md` 第 11 节与 §11 验收清单。
8. 站点 `tint` 自动按主题色协调。

### FR9（P2，远期）

- 主题方案按节日/时段自动切换；
- 分享码/主题市场（需服务端模板审核，谨慎）；
- 高级模式自定义 CSS 变量（安全与审核成本高，暂不提供）。

---

## 6. 非功能需求

| 类别 | 要求 |
| --- | --- |
| **性能** | 主题只体现为 `<style>` 内约 30 行 CSS 变量与 3~5 个 HTML 属性，**零额外 HTTP 请求**、零图片资源；后台模板缩略图用纯 CSS；`postMessage` 用 120ms 防抖，避免颜色拖动时高频重排。 |
| **安全** | 不接受任何用户输入的 CSS/HTML/JS/`url()`/字体文件；颜色仅 `^#[0-9a-fA-F]{6}$`；枚举走白名单 `switch`；数值 `clamp` 到合法集合；`__NAV_THEME_ATTRS__` 只由服务端常量拼接；导出 HTML 与 `/nav` 同源同逻辑。 |
| **隐私** | 主题保存在站点自身 `NavConfig`，不新增第三方请求；不引入外部字体/CDN；访客本机配色仍只在 `localStorage`，不上报。 |
| **兼容** | `theme==null` 与 `v1.1.0` 逐像素一致；旧 `nav-device-theme` / `nav-palette-v2` / `nav-theme` 键继续有效；不改变 `requires: ">=2.27.0"`；不改变 AI 可选依赖行为。 |
| **可访问性** | 保留 `prefers-reduced-motion` 禁用动效；`motion=false` 时不依赖 hover 才能操作；所有控件键盘可达、有 `aria-label`/`aria-pressed`；提供对比度软提示；分段按钮选中态不仅靠颜色（加边框/粗体）。 |
| **一致性** | 后台预览、主题页预览、`/nav` 真实访问三处必须呈现同一结果；主题→变量映射规则见 §5 FR2 表格，Java 与 `nav.html` 各自实现但共用同一字段命名与默认值，由单测锁定。 |
| **可维护** | 改动集中在 `NavConfig.Theme`、`NavValidator.normalizeTheme`、`NavRender.themeCSS/themeAttrs`、`nav.html` 的主题 JS 与 CSS 变量、`ThemeTab.vue`、`utils/theme.ts`、`types/nav.ts`；不侵入站点/分组/AI 逻辑。 |
| **可测试** | Java：`NavThemeTest` 覆盖默认主题输出、各枚举分支变量、非法值回落、`theme==null` 兼容、属性占位符、`/export` 含主题；UI：`tests/theme.test.ts` 覆盖默认值、模板套用、`columns/maxWidth` 归一、非法颜色过滤、对比度计算、`settingsKey` 含主题。 |
| **审核** | 手工 DIY 无新权限、无新外部域、无新依赖；AI 生成主题（`v1.3.0`）新增资源级权限 `ai-theme: ["create"]`（仅 `create`），复用既有可选依赖 `ai-foundation >=1.4.0 & <2.0.0` 与默认模型配置，不新增外部域；已按 `#46` / 审核指南补充人工测试说明（MANUAL-TEST 第 11 节与 SUBMIT 的 v1.3.0 审核说明）与截图 `07-theme-ai.png`。 |

---

## 7. 方案对比与关键取舍

| 维度 | 方案 A（推荐） | 方案 B | 方案 C |
| --- | --- | --- | --- |
| **存储位置** | `Spec.Settings.theme` 嵌套对象 | 新建自定义模型 `NavTheme`（独立 GVK） | 写入 Halo 的插件 `ConfigMap`/设置表单 |
| **评价** | 随 `spec` 原子保存，天然复用 `rev` 乐观锁、409、`/export`、`/html`；无新 GVK | 需第二个模型与同步保存、两处 `rev`、导出要合并，**过度设计** | 与现有 `NavConfig` 割裂，导出不含，表单组件与 Chrome 页面不匹配 |
| **样式注入方式** | 服务端输出 CSS 变量 + 白名单属性（`data-*`） | 接受用户 CSS 文本片段直接拼进 `<style>` | 每套主题一份独立 CSS 文件按 id 加载 |
| **评价** | 无注入面、体积固定、易测试；表达能力已覆盖配色/形状/密度/布局/背景 | 灵活但等于开放 XSS/样式破坏，审核与安全风险高，**不采用** | 模板库静态写死、无法自定义，且新增请求；**不采用** |
| **访客偏好优先级** | 管理员主题为默认 + 访客本机配色可覆盖（可关闭） | 完全以管理员为准，移除调色板 | 访客优先级最高（现状即「只有访客」） |
| **评价** | 兼顾站长控制与访客偏好，且开关可关 | 破坏现有访客功能，且不解决「站长想让站点统一风格」的可选诉求 | 不满足本次「站长自定义」的核心目标 |
| **模板库归属** | 前端持有（后台 `theme.ts`、前台 `nav.html` 配色预设），服务端只校验 | 服务端硬编码 12 套模板并参与校验/回填 | 仅一套默认，无模板 |
| **评价** | 服务端零模板耦合，改模板只需改前端、无需重启/改 Java；默认值三处一致由单测守护 | 服务端 `switch` 12 套容易与前端漂移，校验反而更重 | 不符合「DIY 上手零成本」 |
| **后台入口** | 独立「主题」标签页 + 内嵌大预览 | 并入「配置」页新增卡片 | 独立路由页 `/console/nav/theme` |
| **评价** | DIY 项多、需要大预览；`VTabs` 已有 4 个，加 1 个成本低；共用保存条与守卫 | 配置页会更长，且预览与表单割裂 | 需新路由/权限/导航，超出插件页面惯例 |

---

## 8. 范围与分期

**P0（MVP，建议本轮实现）**
1. 模型与校验：`NavConfig.Theme`、`Settings.theme`、`NavValidator.normalizeTheme`（颜色/枚举/数字/布尔，非法回落默认，null 补全）。
2. 渲染：`NavRender.themeCSS(settings)` + `themeAttrs(settings)` + 新占位符 `__NAV_THEME_ATTRS__`；`nav.html` 的 CSS 变量化改造（`--page-max/--panel-radius/--panel-pad/--card-radius/--badge-radius/--card-min-h/--grid-gap/--cols/--card-bg/--card-bd/--bg-pattern/--font-body`）与 `data-motion/data-search/data-allow-override/data-default-mode` 规则。
3. 前台 JS：`defaultMode` 初始深浅、`allowVisitorOverride` 开关、`applyLiveTheme(theme, previewMode)`、`message` 监听扩展。
4. 后台：`types/nav.ts` 加 `NavTheme*`；`utils/theme.ts`（`THEME_PRESETS` 12 套、`defaultTheme()`、`normalizeTheme()`、`contrastRatio()`）；`ThemeTab.vue`（模板网格 + 控件组 + 内嵌预览 + 对比度提示 + 恢复默认二次确认）；`PreviewTab.vue` 同步 `theme`；`NavAdminView.vue` 新增 `VTabItem id="theme" label="主题"`。
5. 单测：Java `NavThemeTest`；UI `tests/theme.test.ts`；`NavRenderTest` 补充默认输出回归。
6. 本地验证：升级旧数据（`theme==null`）→ 逐像素对比；模板切换/6 色/形状/布局/背景/字体/动效 → 保存 → `/nav` 与导出 HTML 一致；深浅模式；`allowVisitorOverride` 开关；访客调色板仍可用；409；窄屏 390/768/1440；`prefers-reduced-motion`；停用/启用插件后主题保留。
7. 文档与素材：README、`docs/MANUAL-TEST.md` 第 10 节、`deploy/store-assets/SUBMIT.md`、`plugin.yaml` 版本 `1.2.0`、`gradle.properties`、截图 `06-theme-diy.png`（及重拍 `01` 若默认外观有变）、`docs/screenshots/` 同步。**默认主题输出不变，`01/02` 无需重拍**。
8. 版本与发布：`1.2.0`；完成实测后提交、推送、发 Release 并更新上架材料（若 `1.1.0` 尚未提交应用市场，建议合并为 `1.2.0` 一次提交）。

**P1**：FR8 第 1~8 项（导入/导出主题 JSON、随机配色、自定义字体栈、多套方案、按模式差异、更多布局、~~AI 生成主题~~（已提前于 `v1.3.0` 交付）、站点 tint 协调）。

**P2**：FR9（节日定时主题、主题市场、高级 CSS 变量）。

---

## 9. 风险与待确认

### 9.1 风险

| 编号 | 风险 | 应对 |
| --- | --- | --- |
| R1 | **三处渲染规则漂移**：服务端 `themeCSS`、`nav.html` 的 `applyLiveTheme`、后台预览若有一处漏改，会出现「预览好看、保存后走样」 | 映射规则集中写在 §5 FR2 表格；Java 与 JS 使用完全相同的字段名与枚举值；`NavThemeTest` 断言每个枚举分支的输出、`theme.test.ts` 断言后台默认/归一结果；本地验证必须做「预览 ↔ 保存后 `/nav`」逐项对照 |
| R2 | 旧数据或手改 YAML 的非法值导致渲染异常/400 | `normalizeTheme` 全部「回落默认」而非抛异常；`themeCSS`/`themeAttrs` 对 null/缺字段防御；`theme==null` 与默认主题输出等价（回归 `NavRenderTest`） |
| R3 | 配色对比度低导致可读性差（访客看不清站点名） | 后台对 `accent` vs 背景、以及深色 `--text` 与 `--surface` 给软提示；`--text/--surface/--muted/--line` 不开放给用户（仅 6 色可调），保证文字对比度基准稳定 |
| R4 | `allowVisitorOverride=false` 后老访客本机偏好残留 | 明确「忽略但不清除」，并在开关说明里写明；开关打开后立即恢复；`#customModal` 在关闭态无法打开 |
| R5 | `motion=false` 与 `prefers-reduced-motion` 交互 | 两者取更严格；`data-motion="off"` 只禁过渡/位移，不隐藏焦点态（`focus-visible` 仍可见） |
| R6 | 改 CSS 变量化（`--page-max` 等）时漏改媒体查询，导致窄屏「跳列」异常 | 断点规则不动；`columns` 仅在 >1040px 生效；本地按 390/768/1040/1440 四档实测；`maxWidth` 只改 `max-width` 不改 padding |
| R7 | 主题变更触发截图/文档/上架材料大面积更新 | 默认主题输出与 `v1.1.0` 完全一致（`01/02` 无需重拍），仅新增 `06-theme-diy.png`；若最终调整了默认外观则明确记入变更说明 |
| R8 | 版本节奏：`1.1.0` 尚未提交应用市场，`1.2.0` 又将来 | 待用户确认提交策略：推荐「等 `1.2.0` 完成，合并为一份提交（含 AI 创作 + 主题 DIY）」减少审核轮次；如先提交 `1.1.0` 则 `1.2.0` 单独提交 |
| R9 | 主题页表单过长、窄屏不可用 | 两栏布局 + 窄屏纵向；控件按「配色 / 形状布局 / 背景字体 / 开关」分组折叠；预览在窄屏置顶（`position:sticky`） |
| R10 | 12 套模板视觉未经过真实数据（11 分类 / 150 站点）验证 | 每套模板至少在本地用预置数据过一遍 `/nav` 截图检查；不合适的配色在实现时微调 |

### 9.2 已确认决策（Q1 / Q2 / Q3 / Q4 / Q5 / Q6 / Q7 / Q8 / Q9 均按「建议默认」确认）

| 编号 | 问题 | 建议默认 | 其他选项 |
| --- | --- | --- | --- |
| Q1 | 后台入口 | **独立「主题」标签页**（`站点 / 配置 / 主题 / 预览 / AI 创作`），带内嵌实时预览 | 并入「配置」页卡片；或独立子路由 |
| Q2 | 访客本机调色板的去留 | **站点主题为默认，访客本机配色仍可覆盖（默认允许）；新增开关可关闭并隐藏入口** | 直接移除访客调色板（不推荐，功能倒退） |
| Q3 | P0 覆盖的参数范围 | **全部包含**：6 色 + 圆角 + 卡片样式 + 密度 + 列数 + 最大宽度 + 背景纹理 + 字体族 + 动效 + 搜索框显隐 + 默认深浅模式 + 访客覆盖开关 | 仅配色 + 圆角 + 密度（更小但谈不上「DIY 主题」）；或先做配色 + 模板，形状放 P1 |
| Q4 | 是否允许自定义 CSS / 上传字体 | **P0 不做**（安全、审核与注入面）；P1 评估仅开放「自定义字体栈」 | P0 就做自定义 CSS（需沙箱/csp 论证，不建议） |
| Q5 | 是否 P0 接 AI 生成主题 | **P1**（先把主题模型与预览打磨稳；AI 创作标签页已负责内容生成）。**后续用户明确要求「输入提示词即生成导航样式（参考登录工坊）」，故在 `v1.3.0` 提前实现**（见 FR8 第 7 项与 §11） | P0 一起做（范围与测试量明显增大） |
| Q6 | 是否保存多套主题方案 | **P1**（P0 单一 `theme` + 模板库 + `/export` JSON 备份） | P0 就做多方案（要新模型/数组与切换 UI） |
| Q7 | 深色模式控制 | **`defaultMode` 只定首访默认，访客仍可点右上角切换（延续现状）**；「完全锁定」放 P1 | P0 加锁定开关 |
| Q8 | 主题页内预览的深浅预览开关 | **有**：`浅色 / 深色 / 跟随系统`，只影响预览 iframe，不写库 | 不加（只能看跟随系统的效果） |
| Q9 | 版本与上架节奏 | **升 `1.2.0`，实现实测后发 Release；若 `1.1.0` 尚未提交应用市场，合并为 `1.2.0` 一次提交** | 先提交 `1.1.0` 再单独提交 `1.2.0` |

---

## 10. P0 验收清单（已实现，逐项核对通过）

- [x] `theme==null` 的旧配置：`/nav` 渲染与 `v1.1.0` 默认外观一致；`NavRenderTest` 回归通过（实测 61/61 项，见 MANUAL-TEST 第 10 节）。
- [x] `NavValidator`：非法颜色/枚举/越界数值被回落或 clamp，保存不报 400；null 主题在保存后补全为默认。
- [x] 主题页：12 套模板点击即套用并进入「未保存」态；修改 6 色、圆角、卡片样式、密度、列数、最大宽度、背景、字体、动效、搜索框、`allowVisitorOverride`、`defaultMode` 均实时反映到预览。
- [x] 保存后 `/nav`、`/export` JSON、`/html` 导出与预览表现一致；`rev` 递增；409 冲突弹窗正常；「恢复默认主题」二次确认后仍需保存生效。
- [x] `allowVisitorOverride=true`：访客调色板 8 套 + 自定义 6 色仍可本机覆盖；`=false` 时调色板入口隐藏、`#customModal` 不可达、已有 `nav-device-theme` 被忽略但不清除，重新打开开关后恢复。
- [x] 访客深浅：`defaultMode` 生效；清空 `nav-theme` 后首次访问表现符合设定；访客手动切换仍可用并写入 `nav-theme`。
- [x] 背景 4 种、动效关闭、`prefers-reduced-motion` 三者叠加表现正确；焦点态在关闭动效后仍可见。
- [x] 响应式：390 / 768 / 1040 / 1440 四档下 `columns`、`maxWidth`、背景、卡片样式表现正常，无横向滚动。
- [x] 后台「预览」标签页也能实时反映未保存的 `theme`；`settingsKey` 变更时推送。
- [x] 安全：主题 JSON 注入 `</style><script>`、`url(javascript:...)`、非 hex 颜色均不生效（服务端不输出、前台不接收）；`__NAV_THEME_ATTRS__` 输出仅含白名单常量。
- [x] 测试：Java 新增 `NavThemeTest` 全过且基线 67 → 只增不减；UI `tests/theme.test.ts` 全过且基线 19 → 只增不减；`gradle clean build --offline` 成功。
- [x] 文档与素材：README / MANUAL-TEST 第 10 节 / SUBMIT / `plugin.yaml` `1.2.0` / `06-theme-diy.png` 截图（1414×900）同步；隐私说明无新增第三方请求。

---

## 11. AI 生成主题（v1.3.0）验收清单（已实现，逐项核对通过）

- [x] 入口与可用性：主题页左侧手工控件下方可见「AI 生成样式」卡片；`GET /ai` 就绪时显示「AI Foundation 已就绪」、4 条示例提示词、字数计数 `0 / 2000`、输入不足 2 字时禁用生成；未安装/停用 AI Foundation 时显示空态卡片（安装 / 重新检测按钮），手工模板与控件仍可用。
- [x] 提示词生成：点示例「深色科技」约 1~2 秒完成，展示「生成中…」与「取消」按钮；完成后结果区显示改动数标签、「已应用到草稿」、结束原因、提示词摘要、逐项中文改动列表与用量；首次示例生成 8 项改动（`defaultMode/light/dark/radius/card/background/font` 等）。
- [x] 实时预览：生成后右侧 iframe 立即变为深色点阵等宽无边框卡片（`data-default-mode=dark`、`data-bg=dots`、`font=mono`、`--panel-radius:0px`、`--card-bg:transparent`），**不自动保存**：`GET /state` 仍为 `rev=1, theme=null`，页面处于未保存（dirty）态。
- [x] 保存生效：点保存后 `rev 1→2`，`theme.preset=custom` 且落库 `defaultMode=dark/background=dots/font=mono/radius=none/card=ghost`；`/nav` 与 `/export` 与预览一致。
- [x] 多轮追问：第二轮「把圆角调大一点，最大宽度放宽到 1440」只返回 2 项改动（圆角 直角→大圆角、最大宽度 1120px→1440px），历史随请求携带，预览 `--panel-radius:26px`、`--page-max:1440px`。
- [x] 一键撤销：撤销第二轮后回到第一轮外观（`0px / 1120px`）、结果区清空、按钮回到「继续调整」、历史末尾一轮被弹出；保存后 `rev=3`。
- [x] 白名单与注入：模型返回未知键 / 非白名单字段（`preset`、`allowVisitorOverride`）一律忽略并计 `warnings`；注入描述（让 AI 输出 `</style><script>` / `url()` / 自定义 CSS）无改动时返回 422 `ai-no-change`，`/nav` 不出现任何注入；非法值回落原值。
- [x] 对比度自动修正：`contrastIssues` 命中（< 4.5:1）时以温度 0.15 让模型修正一次；修正成功采用修正结果，修正失败保留首次结果并追加提示与对比度警告；`3.0~4.5` 提示「略低」、`< 3.0` 提示「偏低」（`NavAiThemeServiceTest` 覆盖）。
- [x] 请求校验：提示词 < 2 字返回 400 `ai-prompt-invalid`、> 2000 字返回 400 `ai-prompt-too-long`、非法 JSON 返回 400 `ai-bad-request`、非对象模型输出 422 `ai-invalid-output`；历史仅保留最近 8 条且 role 仅 `user/assistant`、单条 ≤600 字。
- [x] 降级：未配置默认模型 → 结果区上方警告条 +「去 AI Foundation 配置」，输入与示例仍可用；停用 AI Foundation → `/ai` `available:false`，主题页 AI 卡片为空态，模板/手工 DIY 不受影响；重新启用后恢复「已就绪」。
- [x] 409 冲突：另一窗口保存导致 `rev` 变化后，本页保存弹冲突弹窗；选「重新加载」后 AI 会话与历史清空、面板仍就绪、`allowVisitorOverride` 等字段与最新已保存值一致、数据完整（11 分组 / 150 站点）。
- [x] RBAC：`ai-theme` 仅授 `create`；管理员与拥有 `plugin:plugin-nav:manage` 的测试账号可调 `GET /ai` 与 `POST /ai-theme`；无权限账号对两接口均 403；匿名请求被重定向到登录页。
- [x] 回归：主题 DIY `theme-e2e.mjs` 61/61 通过；访客 `/nav` 无 AI/注入痕迹、默认晨雾蓝（`--accent-light:#3b5bfd`）、调色板可见、卡片 ≥150；Java 单测 99 项、UI 单测 34 项全过；`gradle clean build --offline` 成功。
- [x] 文档与素材：`plugin.yaml` 描述更新、`README.md`（接口/权限/目录/隐私/验收记录）、`docs/MANUAL-TEST.md` 第 11 节、`deploy/store-assets/SUBMIT.md`（v1.3.0 审核说明、截图、自查清单）、截图 `07-theme-ai.png` 归档。
