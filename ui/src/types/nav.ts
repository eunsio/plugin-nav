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
