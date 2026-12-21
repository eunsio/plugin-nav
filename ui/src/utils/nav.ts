/**
 * 与旧后台 web/admin.html 及前台 nav.html 保持一致的纯逻辑：
 * 首字/徽标、图标地址解析、搜索引擎校验、站内内容默认值、字段上限等。
 * 这些函数不依赖 DOM 或宿主，可直接在 Node 中做单元测试。
 */
import type {
  EngineErrors,
  NavEngine,
  NavGroup,
  NavItem,
  NavSettings,
  NavSiteContent,
  NavSpec,
} from "@/types/nav";

export const MAX_GROUPS = 30;
export const MAX_ITEMS_PER_GROUP = 60;
export const MAX_ENGINES = 20;
export const MAX_ENGINE_NAME = 20;
export const MAX_GROUP_NAME = 20;
export const MAX_ITEM_NAME = 40;
export const MAX_TITLE = 60;
export const MAX_FOOTER = 500;
export const MAX_IMAGE_BYTES = 200 * 1024;
export const MAX_SITE_TITLE = 20;
export const MAX_SITE_COUNT = 50;
export const FAVICON_SERVICE = "https://favicon.im/";
export const DEFAULT_LOGO_URL = "/nav/logo.png";

const HEX_COLOR_RE = /^#[0-9a-f]{6}$/i;
const IMAGE_DATA_RE = /^data:image\/(png|jpe?g|webp|gif);base64,/i;
export const ACCEPTED_IMAGE_TYPES = ["image/png", "image/jpeg", "image/webp", "image/gif"];

export const SITE_CONTENT_DEFAULTS: NavSiteContent = {
  enabled: true,
  postsEnabled: true,
  maxPosts: 12,
  postsTitle: "最新文章",
  pagesEnabled: true,
  maxPages: 12,
  pagesTitle: "独立页面",
  categoriesEnabled: true,
  maxCategories: 12,
  categoriesTitle: "内容分类",
  tagsEnabled: true,
  maxTags: 20,
  tagsTitle: "内容标签",
};

/** 生成 8 位十六进制 id，用于新分类、新站点、新引擎（后端会再次校验并补齐）。 */
export function newId(): string {
  const bytes = new Uint8Array(4);
  if (typeof crypto !== "undefined" && crypto.getRandomValues) {
    crypto.getRandomValues(bytes);
  } else {
    for (let i = 0; i < bytes.length; i += 1) {
      bytes[i] = Math.floor(Math.random() * 256);
    }
  }
  return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
}

/** 按 Unicode 码点计算长度，与后端 runeLength 一致（emoji 算 1 个字）。 */
export function runeLength(v: string): number {
  return [...String(v ?? "")].length;
}

/** 截取前 n 个码点。 */
export function firstRunes(v: string, n: number): string {
  return [...String(v ?? "")].slice(0, n).join("");
}

/** 后端 validUrl 的简化镜像：只允许 http(s)、无空白/控制字符/引号/尖括号。 */
export function validUrl(v: string): boolean {
  const raw = String(v ?? "").trim();
  if (!raw || raw.length > 2048) return false;
  if (/[\s\u0000-\u001f\u007f"'<>\\`]/.test(raw)) return false;
  if (!/^https?:\/\//i.test(raw)) return false;
  try {
    const u = new URL(raw);
    return !!u.hostname;
  } catch {
    return false;
  }
}

/** 搜索地址允许 %s 占位符，其它地址不允许。 */
export function validEngineURL(v: string, allowPlaceholder: boolean): boolean {
  const raw = String(v ?? "").trim();
  if (!raw) return false;
  if (!allowPlaceholder && raw.includes("%s")) return false;
  return validUrl(raw.replace(/%s/g, "test"));
}

/** 图片引用：http(s) 地址或 png/jpeg/webp/gif 的 base64 data URI（与后端一致，拒绝 SVG）。 */
export function validImageRef(v: string): boolean {
  const raw = String(v ?? "").trim();
  return validUrl(raw) || IMAGE_DATA_RE.test(raw);
}

export function isHexColor(v: string): boolean {
  return HEX_COLOR_RE.test(String(v ?? ""));
}

/** 把用户填写的域名整理成纯主机名，与后端 faviconHost 一致。 */
export function iconHostOf(raw: string): string {
  let h = String(raw ?? "").trim();
  if (!h) return "";
  const scheme = h.indexOf("://");
  if (scheme >= 0) h = h.slice(scheme + 3);
  if (h.startsWith("//")) h = h.slice(2);
  const cut = h.search(/[/?#]/);
  if (cut >= 0) h = h.slice(0, cut);
  return h.trim().replace(/\/+$/g, "");
}

/** 徽标首字：优先自定义首字，其次名称里第一个字母/数字，都没有时用「·」。 */
export function letterOf(item: Pick<NavItem, "initial" | "name">): string {
  const initial = String(item.initial ?? "").trim();
  if (initial) return [...initial][0].toUpperCase();
  for (const ch of String(item.name ?? "")) {
    if (/[\p{L}\p{N}]/u.test(ch)) return ch.toUpperCase();
  }
  return "·";
}

/** 站点徽标的图标地址：单独设置的图标始终生效；按域名取 favicon 仅在开关开启时使用。 */
export function iconSrcOf(
  item: Pick<NavItem, "icon" | "iconHost">,
  faviconEnabled: boolean
): string {
  const icon = String(item.icon ?? "").trim();
  if (icon) return icon;
  if (!faviconEnabled) return "";
  const host = iconHostOf(item.iconHost);
  return host ? `${FAVICON_SERVICE}${encodeURIComponent(host)}?size=64` : "";
}

/** 徽标底色（无底色时返回空串）与首字颜色（未设置时：有底色默认白色，否则空）。 */
export function badgeColors(item: Pick<NavItem, "tint" | "letterColor">): {
  tint: string;
  letterColor: string;
} {
  const tint = isHexColor(item.tint) ? item.tint : "";
  const letterColor = isHexColor(item.letterColor)
    ? item.letterColor
    : tint
      ? "#ffffff"
      : "";
  return { tint, letterColor };
}

/** 搜索引擎预览地址（与旧后台 engineFavicon 一致）。 */
export function engineFavicon(e: Pick<NavEngine, "icon" | "home" | "search">, faviconEnabled: boolean): string {
  const icon = String(e.icon ?? "").trim();
  if (icon) return icon;
  if (!faviconEnabled) return "";
  const raw = String(e.home || e.search || "").replace(/%s/g, "q");
  if (!raw) return "";
  try {
    const host = new URL(raw).hostname;
    return host ? `${FAVICON_SERVICE}${host}?size=64` : "";
  } catch {
    return "";
  }
}

export function isEngineOn(e: Pick<NavEngine, "enabled">): boolean {
  return e.enabled !== false;
}

/** 搜索引擎字段校验：返回 { 字段名: 错误文案 }，无错误时为空对象。 */
export function engineErrors(e: Pick<NavEngine, "name" | "search" | "home" | "icon">): EngineErrors {
  const errs: EngineErrors = {};
  if (!String(e.name ?? "").trim()) errs.name = "请填写搜索引擎名称";
  const s = String(e.search ?? "").trim();
  if (!s) errs.search = "请填写搜索地址，例如 https://www.bing.com/search?q=";
  else if (!validEngineURL(s, true)) errs.search = "搜索地址需为 http:// 或 https:// 开头的网址";
  if (String(e.home ?? "").trim() && !validEngineURL(e.home, false)) {
    errs.home = "主页地址需为 http:// 或 https:// 开头的网址";
  }
  const ic = String(e.icon ?? "").trim();
  if (ic && !validEngineURL(ic, false) && !IMAGE_DATA_RE.test(ic)) {
    errs.icon = "图标地址需为 http(s) 链接或以 data:image/png、jpeg、webp、gif 开头";
  }
  return errs;
}

export function firstEngineError(errs: EngineErrors): string {
  return errs.name || errs.search || errs.home || errs.icon || "";
}

/** 补齐站内内容导航缺省字段（旧配置没有 siteContent 时也安全）。 */
export function normalizeSiteContent(raw: Partial<NavSiteContent> | null | undefined): NavSiteContent {
  const src = raw ?? {};
  const bool = (v: unknown, fallback: boolean) => (v === false ? false : v === true ? true : fallback);
  const title = (v: unknown, fallback: string) => {
    const t = String(v ?? "").trim();
    return t ? t : fallback;
  };
  const count = (v: unknown, fallback: number) => {
    const n = Number(v);
    return Number.isFinite(n) && n > 0 ? Math.min(MAX_SITE_COUNT, Math.floor(n)) : fallback;
  };
  return {
    enabled: bool(src.enabled, SITE_CONTENT_DEFAULTS.enabled),
    postsEnabled: bool(src.postsEnabled, SITE_CONTENT_DEFAULTS.postsEnabled),
    maxPosts: count(src.maxPosts, SITE_CONTENT_DEFAULTS.maxPosts),
    postsTitle: title(src.postsTitle, SITE_CONTENT_DEFAULTS.postsTitle),
    pagesEnabled: bool(src.pagesEnabled, SITE_CONTENT_DEFAULTS.pagesEnabled),
    maxPages: count(src.maxPages, SITE_CONTENT_DEFAULTS.maxPages),
    pagesTitle: title(src.pagesTitle, SITE_CONTENT_DEFAULTS.pagesTitle),
    categoriesEnabled: bool(src.categoriesEnabled, SITE_CONTENT_DEFAULTS.categoriesEnabled),
    maxCategories: count(src.maxCategories, SITE_CONTENT_DEFAULTS.maxCategories),
    categoriesTitle: title(src.categoriesTitle, SITE_CONTENT_DEFAULTS.categoriesTitle),
    tagsEnabled: bool(src.tagsEnabled, SITE_CONTENT_DEFAULTS.tagsEnabled),
    maxTags: count(src.maxTags, SITE_CONTENT_DEFAULTS.maxTags),
    tagsTitle: title(src.tagsTitle, SITE_CONTENT_DEFAULTS.tagsTitle),
  };
}

/** 补齐整份配置缺省值，保证界面里每个字段都可读写。 */
export function normalizeSpec(raw: Partial<NavSpec> | null | undefined): NavSpec {
  const src = raw ?? {};
  const s = (src.settings ?? {}) as Partial<NavSettings>;
  const settings: NavSettings = {
    title: String(s.title ?? ""),
    footer: String(s.footer ?? ""),
    logo: String(s.logo ?? ""),
    showClock: s.showClock !== false,
    iconMode: "letter",
    faviconEnabled: s.faviconEnabled === true,
    engines: Array.isArray(s.engines)
      ? s.engines.map((e) => ({
          id: String(e.id || newId()),
          name: String(e.name ?? ""),
          search: String(e.search ?? ""),
          home: String(e.home ?? ""),
          icon: String(e.icon ?? ""),
          enabled: e.enabled !== false,
        }))
      : [],
    siteContent: normalizeSiteContent(s.siteContent),
  };
  const groups: NavGroup[] = Array.isArray(src.groups)
    ? src.groups.map((g) => ({
        id: String(g.id || newId()),
        name: String(g.name ?? ""),
        disabled: g.disabled === true,
        items: Array.isArray(g.items)
          ? g.items.map((it) => ({
              id: String(it.id || newId()),
              name: String(it.name ?? ""),
              url: String(it.url ?? ""),
              icon: String(it.icon ?? ""),
              iconHost: String(it.iconHost ?? ""),
              tint: String(it.tint ?? ""),
              letterColor: String(it.letterColor ?? ""),
              initial: String(it.initial ?? ""),
              disabled: it.disabled === true,
            }))
          : [],
      }))
    : [];
  return {
    settings,
    groups,
    updatedAt: String(src.updatedAt ?? ""),
    rev: Number(src.rev ?? 0),
  };
}

/** 分类下站点统计：总数与禁用数。 */
export function groupStats(group: Pick<NavGroup, "items">): { total: number; disabled: number } {
  const items = group.items ?? [];
  return { total: items.length, disabled: items.filter((it) => it.disabled).length };
}

/** 复制站点时生成的新名称：追加「 副本」，超过 40 字截断。 */
export function copyItemName(name: string): string {
  const base = String(name ?? "").trim() || "新站点";
  return firstRunes(`${base} 副本`, MAX_ITEM_NAME);
}

/** 校验待上传的图片文件：返回中文错误，通过时返回空串（与旧后台提示一致）。 */
export function checkImageFile(file: { type: string; size: number } | null | undefined): string {
  if (!file) return "";
  if (!ACCEPTED_IMAGE_TYPES.includes(String(file.type || "").toLowerCase())) {
    return "仅支持 PNG / JPEG / WebP / GIF 图片";
  }
  if (file.size > MAX_IMAGE_BYTES) {
    return "图片太大，请选择 200KB 以内的图片";
  }
  return "";
}

/** 站内内容分组条数输入：空串按 0（交给后端补默认值），其余夹到 1~50。 */
export function parseSiteCount(raw: string): number {
  const t = String(raw ?? "").trim();
  if (t === "") return 0;
  const n = Number.parseInt(t, 10);
  if (!Number.isFinite(n)) return 0;
  return Math.max(1, Math.min(MAX_SITE_COUNT, n));
}

/** 把后端返回的 ISO 时间显示成「YYYY-MM-DD HH:mm」，解析失败返回空串。 */
export function formatTime(iso: string): string {
  const raw = String(iso ?? "").trim();
  if (!raw) return "";
  const d = new Date(raw);
  if (Number.isNaN(d.getTime())) return "";
  const p = (n: number) => String(n).padStart(2, "0");
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`;
}

/** 把字符串中出现的链接拆出来，用于在后台页脚里渲染可点击链接（与前台一致）。 */
export interface FooterSegment {
  text: string;
  href?: string;
}

const FOOTER_LINK_RE =
  /https?:\/\/[^\s<>"']+|(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,}(?:\/[^\s<>"']*)?/gi;
/** 链接末尾允许剥离的标点（中英文）与粘连在后的中文标点之后的文字。 */
const FOOTER_TAIL_RE = /[.,;:!?)\]）】》」，。；：！？、'"]+$/;
/** 中文标点：出现在链接片段中间时，从这里截断，避免把「。或者」吞进链接；不误伤中文路径。 */
const FOOTER_CJK_PUNCT_RE = /[。，、；：！？）」』】》〉]/;

export function parseFooterLinks(text: string): FooterSegment[] {
  const src = String(text ?? "");
  const out: FooterSegment[] = [];
  let last = 0;
  FOOTER_LINK_RE.lastIndex = 0;
  let m: RegExpExecArray | null;
  while ((m = FOOTER_LINK_RE.exec(src))) {
    if (m.index > last) out.push({ text: src.slice(last, m.index) });
    let raw = m[0];
    let tail = "";
    // 链接后面如果粘连着以中文标点开头的内容（如「https://a.com。或者」），从该标点起剥离
    const pm = raw.match(FOOTER_CJK_PUNCT_RE);
    if (pm && pm.index !== undefined && pm.index > 0) {
      tail = raw.slice(pm.index);
      raw = raw.slice(0, pm.index);
    }
    const tm = raw.match(FOOTER_TAIL_RE);
    if (tm) {
      tail = tm[0] + tail;
      raw = raw.slice(0, raw.length - tm[0].length);
    }
    if (raw) {
      out.push({ text: raw, href: /^https?:\/\//i.test(raw) ? raw : `https://${raw}` });
    }
    if (tail) out.push({ text: tail });
    last = m.index + m[0].length;
  }
  if (last < src.length) out.push({ text: src.slice(last) });
  return out;
}

/**
 * 把保存后后端规范化过的配置原地同步到当前编辑对象：
 * 尽量保留站点与分类对象的引用，避免列表重建导致展开/选中状态丢失；结构变化（如 id 被重新生成）时整体替换。
 */
export function syncSpecInPlace(target: NavSpec, next: NavSpec): void {
  target.updatedAt = next.updatedAt;
  target.rev = next.rev;

  const s = target.settings;
  const ns = next.settings;
  s.title = ns.title;
  s.footer = ns.footer;
  s.logo = ns.logo;
  s.showClock = ns.showClock;
  s.iconMode = ns.iconMode;
  s.faviconEnabled = ns.faviconEnabled;
  s.engines = ns.engines.map((e) => ({ ...e }));
  Object.assign(s.siteContent, ns.siteContent);

  const sameShape =
    target.groups.length === next.groups.length &&
    target.groups.every(
      (g, i) =>
        g.id === next.groups[i].id &&
        g.items.length === next.groups[i].items.length &&
        g.items.every((it, j) => it.id === next.groups[i].items[j].id)
    );
  if (!sameShape) {
    target.groups = next.groups;
    return;
  }
  target.groups.forEach((g, i) => {
    const ng = next.groups[i];
    g.name = ng.name;
    g.disabled = ng.disabled;
    g.items.forEach((it, j) => {
      const ni = ng.items[j];
      it.name = ni.name;
      it.url = ni.url;
      it.icon = ni.icon;
      it.iconHost = ni.iconHost;
      it.tint = ni.tint;
      it.letterColor = ni.letterColor;
      it.initial = ni.initial;
      it.disabled = ni.disabled;
    });
  });
}

/** 保存前在前端做一层快速校验：返回中文错误，无错误返回空串。 */
export function validateSpec(spec: NavSpec): string {
  const s = spec.settings;
  if (spec.groups.length === 0) return "至少保留一个分类";
  if (spec.groups.length > MAX_GROUPS) return `分类不能超过 ${MAX_GROUPS} 个`;
  if (runeLength(String(s.title).trim()) > MAX_TITLE) return `页面标题过长（最多 ${MAX_TITLE} 字）`;
  if (runeLength(String(s.footer).trim()) > MAX_FOOTER) return `页脚文字过长（最多 ${MAX_FOOTER} 字）`;
  if (s.logo.trim() && !validImageRef(s.logo)) {
    return "网站 Logo 地址不合法（需为 http://、https:// 或 png/jpeg/webp/gif 的 data:image/ 地址）";
  }
  if (s.engines.length > MAX_ENGINES) return `搜索引擎不能超过 ${MAX_ENGINES} 个`;
  if (!s.engines.some(isEngineOn)) return "至少开启一个搜索引擎";
  for (const e of s.engines) {
    const errs = engineErrors(e);
    const first = firstEngineError(errs);
    if (first) return `搜索引擎「${e.name || "未命名"}」：${first}`;
  }
  for (const g of spec.groups) {
    const name = String(g.name ?? "").trim();
    if (!name) return "分类名称不能为空";
    if (runeLength(name) > MAX_GROUP_NAME) return `分类「${name}」名称过长（最多 ${MAX_GROUP_NAME} 字）`;
    if (g.items.length > MAX_ITEMS_PER_GROUP) {
      return `分类「${name}」站点过多（最多 ${MAX_ITEMS_PER_GROUP} 个）`;
    }
    for (const it of g.items) {
      const itemName = String(it.name ?? "").trim();
      if (!itemName) return `分类「${name}」中有站点缺少名称`;
      if (runeLength(itemName) > MAX_ITEM_NAME) return `站点「${itemName}」名称过长`;
      if (!validUrl(it.url)) {
        return `站点「${itemName}」的链接不合法（需以 http:// 或 https:// 开头）`;
      }
      if (String(it.icon ?? "").trim() && !validImageRef(it.icon)) {
        return `站点「${itemName}」的图标地址不合法（需为 http://、https:// 或 png/jpeg/webp/gif 的 data:image/ 地址）`;
      }
    }
  }
  const sc = s.siteContent;
  if (sc.enabled) {
    const titles: Array<[string, string]> = [
      [sc.postsTitle, "最新文章"],
      [sc.pagesTitle, "独立页面"],
      [sc.categoriesTitle, "内容分类"],
      [sc.tagsTitle, "内容标签"],
    ];
    for (const [t] of titles) {
      if (runeLength(t.trim()) > MAX_SITE_TITLE) {
        return `站内内容分组标题「${t.trim()}」过长（最多 ${MAX_SITE_TITLE} 字）`;
      }
    }
    for (const n of [sc.maxPosts, sc.maxPages, sc.maxCategories, sc.maxTags]) {
      // 0 表示留空，后端会按默认条数补齐（旧后台行为一致）
      if (!Number.isFinite(n) || n < 0 || n > MAX_SITE_COUNT) {
        return "站内内容分组最多显示条数需在 1~50 之间";
      }
    }
  }
  return "";
}
