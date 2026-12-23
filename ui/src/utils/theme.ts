/**
 * 主题外观的纯逻辑：模板库、默认值、归一化、对比度计算。
 * 与后端 NavValidator.normalizeTheme 保持同一套字段名与取值域，可直接在 Node 中单测。
 */
import type { NavTheme, NavThemeColors } from "@/types/nav";

export const THEME_PRESET_RE = /^[a-z0-9-]{1,32}$/;

export const THEME_RADII = ["none", "sm", "md", "lg"] as const;
export const THEME_CARDS = ["soft", "outline", "solid", "ghost"] as const;
export const THEME_DENSITIES = ["compact", "normal", "cozy"] as const;
export const THEME_COLUMNS = [0, 4, 5, 6] as const;
export const THEME_MAX_WIDTHS = [960, 1120, 1280, 1440] as const;
export const THEME_BACKGROUNDS = ["gradient", "plain", "grid", "dots"] as const;
export const THEME_FONTS = ["system", "serif", "round", "mono"] as const;
export const THEME_MODES = ["system", "light", "dark"] as const;

/** 主题模板：一套完整的颜色 + 形状 + 布局参数，点击即可整体套用。 */
export interface NavThemePreset extends NavTheme {
  name: string;
  desc: string;
}

function theme(
  id: string,
  name: string,
  desc: string,
  light: NavThemeColors,
  dark: NavThemeColors,
  rest: Partial<NavTheme> = {}
): NavThemePreset {
  return {
    name,
    desc,
    preset: id,
    defaultMode: "system",
    light,
    dark,
    radius: "md",
    card: "soft",
    density: "normal",
    columns: 0,
    maxWidth: 1120,
    background: "gradient",
    font: "system",
    motion: true,
    showSearch: true,
    allowVisitorOverride: true,
    ...rest,
  };
}

/** 12 套主题模板：前 8 套与前台调色板的配色一致，后面 4 套是不同风格组合。 */
export const THEME_PRESETS: NavThemePreset[] = [
  theme(
    "mist",
    "晨雾蓝",
    "默认主题：清透蓝色，标准圆角与密度",
    { accent: "#3b5bfd", bgTop: "#f8fbff", bgBottom: "#e3e9f4" },
    { accent: "#8496ff", bgTop: "#101319", bgBottom: "#0d1016" }
  ),
  theme(
    "mint",
    "薄荷青",
    "清爽青绿，适合工具类导航",
    { accent: "#0d9488", bgTop: "#f5fdfc", bgBottom: "#dff0ef" },
    { accent: "#5fd6cb", bgTop: "#0d1514", bgBottom: "#091110" }
  ),
  theme(
    "forest",
    "森林绿",
    "沉稳绿意，描边卡片更轻盈",
    { accent: "#12925f", bgTop: "#f6fdf9", bgBottom: "#e0eee6" },
    { accent: "#66d9a5", bgTop: "#0e1512", bgBottom: "#0a100d" },
    { card: "outline" }
  ),
  theme(
    "violet",
    "藕荷紫",
    "大圆角宽松排布，适合内容聚合页",
    { accent: "#7c5cf5", bgTop: "#fbf9ff", bgBottom: "#eae4f7" },
    { accent: "#b3a0ff", bgTop: "#14111c", bgBottom: "#0e0b13" },
    { radius: "lg", density: "cozy" }
  ),
  theme(
    "peach",
    "暖桃橙",
    "暖色渐变配描边卡片",
    { accent: "#dd5f38", bgTop: "#fff9f5", bgBottom: "#f7e7dc" },
    { accent: "#ff9c78", bgTop: "#17120f", bgBottom: "#110d0b" },
    { card: "outline" }
  ),
  theme(
    "sand",
    "暖沙米",
    "米色纸感 + 衬线字体，阅读更舒适",
    { accent: "#b8730c", bgTop: "#fffdf6", bgBottom: "#f2ead8" },
    { accent: "#e6b25e", bgTop: "#16130e", bgBottom: "#100e0a" },
    { density: "cozy", font: "serif" }
  ),
  theme(
    "berry",
    "暮光粉",
    "柔和粉色，大圆角实底卡片",
    { accent: "#d9437c", bgTop: "#fff8fb", bgBottom: "#f7e3ed" },
    { accent: "#ff8fb5", bgTop: "#170f13", bgBottom: "#110a0d" },
    { radius: "lg", card: "solid" }
  ),
  theme(
    "slate",
    "石墨灰",
    "小圆角紧凑排布，6 列高密度",
    { accent: "#4b5563", bgTop: "#fbfbfc", bgBottom: "#e8eaf0" },
    { accent: "#9aa4b2", bgTop: "#121316", bgBottom: "#0b0c0e" },
    { radius: "sm", card: "outline", density: "compact", columns: 6, maxWidth: 1280 }
  ),
  theme(
    "paper",
    "纸白极简",
    "纯色无渐变、衬线正文、6 列紧凑",
    { accent: "#334155", bgTop: "#fdfdfc", bgBottom: "#f2f1ec" },
    { accent: "#cbd5e1", bgTop: "#141413", bgBottom: "#0c0c0b" },
    { radius: "sm", card: "outline", density: "compact", columns: 6, maxWidth: 1280, background: "plain", font: "serif" }
  ),
  theme(
    "midnight",
    "夜航深蓝",
    "深色优先：宽屏 4 列、大圆角实底卡片",
    { accent: "#0ea5e9", bgTop: "#f2f9ff", bgBottom: "#dbeafe" },
    { accent: "#7dd3fc", bgTop: "#0b1220", bgBottom: "#070b14" },
    { defaultMode: "dark", radius: "lg", card: "solid", columns: 4, maxWidth: 1280 }
  ),
  theme(
    "neon",
    "霓虹赛博",
    "点阵背景、等宽字体、无底卡片，深色优先",
    { accent: "#c026d3", bgTop: "#fdf4ff", bgBottom: "#f3e8ff" },
    { accent: "#e879f9", bgTop: "#0b0616", bgBottom: "#120a22" },
    { defaultMode: "dark", radius: "none", card: "ghost", background: "dots", font: "mono" }
  ),
  theme(
    "wood",
    "暖木阅读",
    "暖木色调 + 衬线 + 宽松密度，适合个人主页",
    { accent: "#a16207", bgTop: "#fdf8ef", bgBottom: "#f3e6d0" },
    { accent: "#d9a066", bgTop: "#191310", bgBottom: "#120d0a" },
    { density: "cozy", font: "serif", background: "plain" }
  ),
];

export const DEFAULT_THEME_PRESET = "mist";

/** 只取主题字段（不含模板的 name / desc）。 */
export function themeOfPreset(p: NavThemePreset): NavTheme {
  return {
    preset: p.preset,
    defaultMode: p.defaultMode,
    light: { ...p.light },
    dark: { ...p.dark },
    radius: p.radius,
    card: p.card,
    density: p.density,
    columns: p.columns,
    maxWidth: p.maxWidth,
    background: p.background,
    font: p.font,
    motion: p.motion,
    showSearch: p.showSearch,
    allowVisitorOverride: p.allowVisitorOverride,
  };
}

/** 返回一份全新的默认主题对象（避免共享引用）。 */
export function defaultTheme(): NavTheme {
  const p = THEME_PRESETS.find((x) => x.preset === DEFAULT_THEME_PRESET) || THEME_PRESETS[0];
  return themeOfPreset(p);
}

function normColor(v: unknown, fallback: string): string {
  const s = String(v ?? "").trim().toLowerCase();
  return /^#[0-9a-f]{6}$/.test(s) ? s : fallback;
}

function normColors(raw: Partial<NavThemeColors> | null | undefined, fallback: NavThemeColors): NavThemeColors {
  const src = raw ?? {};
  return {
    accent: normColor(src.accent, fallback.accent),
    bgTop: normColor(src.bgTop, fallback.bgTop),
    bgBottom: normColor(src.bgBottom, fallback.bgBottom),
  };
}

function oneOf<T extends string | number>(v: unknown, allowed: readonly T[], fallback: T): T {
  return (allowed as readonly unknown[]).includes(v) ? (v as T) : fallback;
}

/** 归一化主题：缺省/非法字段回落默认值，与后端 NavValidator.normalizeTheme 规则一致，永不抛错。 */
export function normalizeTheme(raw: Partial<NavTheme> | null | undefined): NavTheme {
  const d = defaultTheme();
  const src = raw ?? {};
  const preset = String(src.preset ?? "").trim().toLowerCase();
  return {
    preset: THEME_PRESET_RE.test(preset) ? preset : d.preset,
    defaultMode: oneOf(src.defaultMode, THEME_MODES, d.defaultMode),
    light: normColors(src.light, d.light),
    dark: normColors(src.dark, d.dark),
    radius: oneOf(src.radius, THEME_RADII, d.radius),
    card: oneOf(src.card, THEME_CARDS, d.card),
    density: oneOf(src.density, THEME_DENSITIES, d.density),
    columns: oneOf(Number(src.columns), THEME_COLUMNS, d.columns),
    maxWidth: oneOf(Number(src.maxWidth), THEME_MAX_WIDTHS, d.maxWidth),
    background: oneOf(src.background, THEME_BACKGROUNDS, d.background),
    font: oneOf(src.font, THEME_FONTS, d.font),
    motion: src.motion !== false,
    showSearch: src.showSearch !== false,
    allowVisitorOverride: src.allowVisitorOverride !== false,
  };
}

/** 当前主题在视觉上匹配哪套模板；都不匹配时返回 "custom"。
 *  allowVisitorOverride 属于站点策略而非外观，不参与匹配（关闭访客覆盖后模板高亮仍保持）。 */
export function matchingPresetId(t: NavTheme): string {
  const pick = (x: NavTheme) =>
    JSON.stringify([
      x.defaultMode,
      x.light,
      x.dark,
      x.radius,
      x.card,
      x.density,
      x.columns,
      x.maxWidth,
      x.background,
      x.font,
      x.motion,
      x.showSearch,
    ]);
  const cur = pick(t);
  return THEME_PRESETS.find((p) => pick(p) === cur)?.preset ?? "custom";
}

function channel(v: number): number {
  const s = v / 255;
  return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
}

/** WCAG 相对亮度。 */
export function relativeLuminance(hex: string): number {
  const m = /^#([0-9a-f]{6})$/i.exec(String(hex ?? "").trim());
  if (!m) return 0;
  const n = parseInt(m[1], 16);
  const r = (n >> 16) & 255;
  const g = (n >> 8) & 255;
  const b = n & 255;
  return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b);
}

/** 两个颜色的 WCAG 对比度（1~21）；输入非法时返回 21（视为无风险）。 */
export function contrastRatio(a: string, b: string): number {
  if (!/^#[0-9a-f]{6}$/i.test(a) || !/^#[0-9a-f]{6}$/i.test(b)) return 21;
  const la = relativeLuminance(a);
  const lb = relativeLuminance(b);
  const hi = Math.max(la, lb);
  const lo = Math.min(la, lb);
  return (hi + 0.05) / (lo + 0.05);
}

/** 主色与背景的对比度软提示：低于 3:1 时返回提示文案，否则返回空串。 */
export function contrastWarning(t: NavTheme): string {
  const lightRatio = contrastRatio(t.light.accent, t.light.bgTop);
  const darkRatio = contrastRatio(t.dark.accent, t.dark.bgTop);
  if (lightRatio < 3 && darkRatio < 3) {
    return "浅色与深色模式下主色和背景的对比度都偏低，链接与强调文字可能不易辨认。";
  }
  if (lightRatio < 3) return "浅色模式下主色与背景的对比度偏低，链接与强调文字可能不易辨认。";
  if (darkRatio < 3) return "深色模式下主色与背景的对比度偏低，链接与强调文字可能不易辨认。";
  return "";
}

/** 主题稳定序列化（用于预览 iframe 的变更比较与推送）。 */
export function themeKey(t: NavTheme | null | undefined): string {
  return JSON.stringify(normalizeTheme(t));
}
