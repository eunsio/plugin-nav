import assert from "node:assert/strict";
import test from "node:test";
import {
  THEME_PRESETS,
  contrastRatio,
  contrastWarning,
  defaultTheme,
  matchingPresetId,
  normalizeTheme,
  relativeLuminance,
  themeKey,
  themeOfPreset,
} from "../src/utils/theme.ts";
import { normalizeSpec, syncSpecInPlace } from "../src/utils/nav.ts";

test("模板库有 12 套且每套 id 唯一、颜色合法", () => {
  assert.equal(THEME_PRESETS.length, 12);
  const ids = new Set(THEME_PRESETS.map((p) => p.preset));
  assert.equal(ids.size, 12);
  for (const p of THEME_PRESETS) {
    assert.match(p.preset, /^[a-z0-9-]{1,32}$/);
    assert.match(p.light.accent, /^#[0-9a-f]{6}$/);
    assert.match(p.light.bgTop, /^#[0-9a-f]{6}$/);
    assert.match(p.light.bgBottom, /^#[0-9a-f]{6}$/);
    assert.match(p.dark.accent, /^#[0-9a-f]{6}$/);
    assert.match(p.dark.bgTop, /^#[0-9a-f]{6}$/);
    assert.match(p.dark.bgBottom, /^#[0-9a-f]{6}$/);
    assert.ok(p.name && p.desc);
  }
  assert.ok(ids.has("mist"));
  assert.ok(ids.has("paper"));
  assert.ok(ids.has("midnight"));
  assert.ok(ids.has("neon"));
  assert.ok(ids.has("wood"));
});

test("defaultTheme 返回默认晨雾蓝且每次都是新对象", () => {
  const a = defaultTheme();
  const b = defaultTheme();
  assert.equal(a.preset, "mist");
  assert.equal(a.light.accent, "#3b5bfd");
  assert.equal(a.radius, "md");
  assert.equal(a.card, "soft");
  assert.equal(a.density, "normal");
  assert.equal(a.columns, 0);
  assert.equal(a.maxWidth, 1120);
  assert.equal(a.background, "gradient");
  assert.equal(a.font, "system");
  assert.equal(a.motion, true);
  assert.equal(a.showSearch, true);
  assert.equal(a.allowVisitorOverride, true);
  a.light.accent = "#000000";
  assert.equal(b.light.accent, "#3b5bfd", "两次默认值不能共享引用");
});

test("themeOfPreset 只取主题字段，不带 name / desc", () => {
  const p = THEME_PRESETS.find((x) => x.preset === "neon")!;
  const t = themeOfPreset(p) as unknown as Record<string, unknown>;
  assert.equal(t.name, undefined);
  assert.equal(t.desc, undefined);
  assert.equal(t.preset, "neon");
  assert.equal(t.background, "dots");
  assert.equal(t.font, "mono");
  assert.equal(t.card, "ghost");
  assert.equal(t.radius, "none");
  assert.equal(t.defaultMode, "dark");
  // 与模板解耦：改套用后的对象不影响模板
  const applied = themeOfPreset(p);
  applied.light.accent = "#000000";
  assert.notEqual(p.light.accent, "#000000");
});

test("normalizeTheme 非法值回落，null 补默认，布尔只认 false", () => {
  assert.deepEqual(normalizeTheme(null), defaultTheme());
  assert.deepEqual(normalizeTheme(undefined), defaultTheme());

  const bad = normalizeTheme({
    preset: "Bad Preset!",
    defaultMode: "neon" as never,
    light: { accent: "red", bgTop: "#xyz", bgBottom: "" },
    dark: { accent: "url(javascript:alert(1))", bgTop: "#ABCDEF", bgBottom: "   " },
    radius: "huge" as never,
    card: "glass" as never,
    density: "tight" as never,
    columns: 99 as never,
    maxWidth: 5000 as never,
    background: "image" as never,
    font: "comic" as never,
    motion: false,
    showSearch: false,
    allowVisitorOverride: false,
  });
  assert.equal(bad.preset, "mist");
  assert.equal(bad.defaultMode, "system");
  assert.equal(bad.light.accent, "#3b5bfd");
  assert.equal(bad.light.bgTop, "#f8fbff");
  assert.equal(bad.light.bgBottom, "#e3e9f4");
  assert.equal(bad.dark.accent, "#8496ff");
  assert.equal(bad.dark.bgTop, "#abcdef", "合法颜色保留并转小写");
  assert.equal(bad.dark.bgBottom, "#0d1016");
  assert.equal(bad.radius, "md");
  assert.equal(bad.card, "soft");
  assert.equal(bad.density, "normal");
  assert.equal(bad.columns, 0);
  assert.equal(bad.maxWidth, 1120);
  assert.equal(bad.background, "gradient");
  assert.equal(bad.font, "system");
  assert.equal(bad.motion, false);
  assert.equal(bad.showSearch, false);
  assert.equal(bad.allowVisitorOverride, false);

  // 只给部分字段时其余补默认
  const partial = normalizeTheme({ radius: "lg" });
  assert.equal(partial.radius, "lg");
  assert.equal(partial.card, "soft");
  assert.equal(partial.light.accent, "#3b5bfd");
});

test("matchingPresetId 识别模板，改一项后变为 custom，preset 字段不参与匹配", () => {
  const p = THEME_PRESETS.find((x) => x.preset === "violet")!;
  const t = themeOfPreset(p);
  t.preset = "custom";
  assert.equal(matchingPresetId(t), "violet", "视觉上与模板一致即高亮该模板");
  t.density = "compact";
  assert.equal(matchingPresetId(t), "custom");
  assert.equal(matchingPresetId(defaultTheme()), "mist");

  // allowVisitorOverride 是站点策略，关闭后不应影响模板匹配
  const neon = themeOfPreset(THEME_PRESETS.find((x) => x.preset === "neon")!);
  assert.equal(matchingPresetId(neon), "neon");
  neon.allowVisitorOverride = false;
  assert.equal(matchingPresetId(neon), "neon", "关闭访客覆盖后仍匹配原模板");
});

test("对比度计算与软提示", () => {
  assert.ok(Math.abs(relativeLuminance("#ffffff") - 1) < 1e-6);
  assert.equal(relativeLuminance("#000000"), 0);
  assert.ok(Math.abs(contrastRatio("#000000", "#ffffff") - 21) < 1e-6);
  assert.equal(contrastRatio("bad", "#ffffff"), 21, "非法颜色返回无风险");
  assert.ok(contrastRatio("#777777", "#777777") < 1.1);

  // 默认主题：主色与浅色背景对比度充足，无提示
  assert.equal(contrastWarning(defaultTheme()), "");
  // 低对比：主色与背景几乎同色
  const low = defaultTheme();
  low.light = { accent: "#f8fbff", bgTop: "#f8fbff", bgBottom: "#f8fbff" };
  low.dark = { accent: "#101319", bgTop: "#101319", bgBottom: "#101319" };
  assert.match(contrastWarning(low), /都偏低/);

  const onlyDark = defaultTheme();
  onlyDark.dark = { accent: "#0d1016", bgTop: "#0d1016", bgBottom: "#0d1016" };
  assert.match(contrastWarning(onlyDark), /深色模式/);
  onlyDark.light = { accent: "#ffffff", bgTop: "#ffffff", bgBottom: "#ffffff" };
  onlyDark.dark = defaultTheme().dark;
  assert.match(contrastWarning(onlyDark), /浅色模式/);
});

test("themeKey 稳定且能感知任意字段变化", () => {
  const a = defaultTheme();
  const b = defaultTheme();
  assert.equal(themeKey(a), themeKey(b));
  b.motion = false;
  assert.notEqual(themeKey(a), themeKey(b));
  b.motion = true;
  b.columns = 6;
  assert.notEqual(themeKey(a), themeKey(b));
  assert.equal(themeKey(null), themeKey(defaultTheme()), "缺省与默认等价");
});

test("normalizeSpec 补齐 theme；syncSpecInPlace 同步归一后的主题", () => {
  const spec = normalizeSpec({} as never);
  assert.deepEqual(spec.settings.theme, defaultTheme());

  const legacy = normalizeSpec({ settings: { title: "旧站" } } as never);
  assert.equal(legacy.settings.theme?.preset, "mist");

  const custom = normalizeSpec({
    settings: { theme: { preset: "custom", radius: "lg", light: { accent: "#E11D48" }, allowVisitorOverride: false } },
  } as never);
  assert.equal(custom.settings.theme?.radius, "lg");
  assert.equal(custom.settings.theme?.light.accent, "#e11d48");
  assert.equal(custom.settings.theme?.light.bgTop, "#f8fbff");
  assert.equal(custom.settings.theme?.allowVisitorOverride, false);

  const target = normalizeSpec({} as never);
  target.settings.theme!.radius = "none";
  syncSpecInPlace(target, custom);
  assert.equal(target.settings.theme?.radius, "lg");
  assert.equal(target.settings.theme?.allowVisitorOverride, false);
  assert.notEqual(target.settings.theme, custom.settings.theme, "同步时复制主题对象");
});
