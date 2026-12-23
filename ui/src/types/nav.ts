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

export interface NavSettings {
  title: string;
  footer: string;
  logo: string;
  showClock: boolean;
  iconMode: string;
  faviconEnabled: boolean;
  engines: NavEngine[];
  siteContent: NavSiteContent;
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
