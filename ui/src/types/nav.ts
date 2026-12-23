/**
 * 导航配置的数据结构，与后端 NavConfig.Spec 的 JSON 形态保持一致。
 */

export interface NavEngine {
  id: string;
  name: string;
  search: string;
  home: string;
  icon: string;
  enabled: boolean;
}

export interface NavItem {
  id: string;
  name: string;
  url: string;
  icon: string;
  iconHost: string;
  tint: string;
  letterColor: string;
  initial: string;
  disabled: boolean;
}

export interface NavGroup {
  id: string;
  name: string;
  items: NavItem[];
  disabled: boolean;
}

export interface NavSiteContent {
  enabled: boolean;
  postsEnabled: boolean;
  maxPosts: number;
  postsTitle: string;
  pagesEnabled: boolean;
  maxPages: number;
  pagesTitle: string;
  categoriesEnabled: boolean;
  maxCategories: number;
  categoriesTitle: string;
  tagsEnabled: boolean;
  maxTags: number;
  tagsTitle: string;
}

/** 主题配色：浅色或深色模式下的主色与背景渐变起止色。 */
export interface NavThemeColors {
  accent: string;
  bgTop: string;
  bgBottom: string;
}

/** 主题外观：与后端 NavConfig.Theme 一致；为空时按默认主题渲染。 */
export interface NavTheme {
  preset: string;
  defaultMode: "system" | "light" | "dark";
  light: NavThemeColors;
  dark: NavThemeColors;
  radius: "none" | "sm" | "md" | "lg";
  card: "soft" | "outline" | "solid" | "ghost";
  density: "compact" | "normal" | "cozy";
  columns: 0 | 4 | 5 | 6;
  maxWidth: 960 | 1120 | 1280 | 1440;
  background: "gradient" | "plain" | "grid" | "dots";
  font: "system" | "serif" | "round" | "mono";
  motion: boolean;
  showSearch: boolean;
  allowVisitorOverride: boolean;
}

/** 后台主题页的预览深浅模式（只影响预览 iframe，不写库）。 */
export type NavThemePreviewMode = "system" | "light" | "dark";

export interface NavSettings {
  title: string;
  footer: string;
  logo: string;
  showClock: boolean;
  iconMode: string;
  faviconEnabled: boolean;
  engines: NavEngine[];
  siteContent: NavSiteContent;
  theme?: NavTheme;
}

export interface NavSpec {
  settings: NavSettings;
  groups: NavGroup[];
  updatedAt: string;
  rev: number;
}

export type EngineErrors = Partial<Record<"name" | "search" | "home" | "icon", string>>;

/* ---------------- AI 创作 ---------------- */

/** GET /ai 返回的可用性状态。 */
export interface NavAiStatus {
  available: boolean;
  foundationEnabled: boolean;
  modelReady: boolean;
  reason: string;
}

/** AI 草稿的应用方式：追加 / 合并同名 / 替换全部。 */
export type NavAiMode = "append" | "merge" | "replace";

/** POST /ai 请求体。 */
export interface NavAiRequest {
  prompt: string;
  mode: NavAiMode;
  groupCount: number;
  itemsPerGroup: number;
}

/** 后端清洗后返回的站点（只含名称与链接）。 */
export interface NavAiItem {
  id?: string;
  name: string;
  url: string;
  disabled?: boolean;
}

/** 后端清洗后返回的分类。 */
export interface NavAiGroup {
  id?: string;
  name: string;
  items?: NavAiItem[];
  disabled?: boolean;
}

/** 被丢弃的站点及原因。 */
export interface NavAiDropped {
  name: string;
  url: string;
  reason: string;
}

/** POST /ai 响应。 */
export interface NavAiResult {
  groups: NavAiGroup[];
  stats: {
    groups: number;
    items: number;
    dropped: number;
    duplicates: number;
  };
  dropped: NavAiDropped[];
  warnings: string[];
  usage: { inputTokens: number; outputTokens: number };
  finishReason: string;
}

/** 后台内存里的草稿站点（带勾选状态）。 */
export interface NavAiDraftItem {
  id: string;
  name: string;
  url: string;
  selected: boolean;
}

/** 后台内存里的草稿分类。 */
export interface NavAiDraftGroup {
  id: string;
  name: string;
  items: NavAiDraftItem[];
}

/* ---------------- AI 生成主题 ---------------- */

/** 一轮 AI 主题对话：用户描述（user）或助手已应用的主题 JSON 摘要（assistant）。 */
export interface NavAiThemeTurn {
  role: "user" | "assistant";
  content: string;
}

/** POST /ai-theme 请求体：新的样式需求、当前主题（合并基准）与最近对话历史。 */
export interface NavAiThemeRequest {
  prompt: string;
  current: NavTheme;
  history: NavAiThemeTurn[];
}

/** 单项样式改动：字段路径、中文名、改动前后的展示文案。 */
export interface NavAiThemeChange {
  field: string;
  label: string;
  from: string;
  to: string;
}

/** POST /ai-theme 响应：合并清洗后的完整主题、改动清单、警告与用量。 */
export interface NavAiThemeResult {
  theme: NavTheme;
  changes: NavAiThemeChange[];
  warnings: string[];
  usage: { inputTokens: number; outputTokens: number };
  finishReason: string;
}
