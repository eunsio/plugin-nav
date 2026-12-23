import assert from "node:assert/strict";
import test from "node:test";
import {
  MAX_ITEM_NAME,
  SITE_CONTENT_DEFAULTS,
  badgeColors,
  checkImageFile,
  copyItemName,
  engineErrors,
  firstEngineError,
  formatTime,
  groupStats,
  iconHostOf,
  iconSrcOf,
  isEngineOn,
  letterOf,
  normalizeSiteContent,
  normalizeSpec,
  parseFooterLinks,
  parseSiteCount,
  syncSpecInPlace,
  validateSpec,
  validImageRef,
  validUrl,
} from "../src/utils/nav.ts";

test("letterOf 优先自定义首字，其次名称首字母/数字，最后圆点", () => {
  assert.equal(letterOf({ initial: "z", name: "GitHub" }), "Z");
  assert.equal(letterOf({ initial: "", name: "github" }), "G");
  assert.equal(letterOf({ initial: "", name: " 123 导航" }), "1");
  assert.equal(letterOf({ initial: "", name: "——" }), "·");
});

test("iconHostOf 从各种输入里抽出主机名", () => {
  assert.equal(iconHostOf("https://chat.deepseek.com/a/b?x=1"), "chat.deepseek.com");
  assert.equal(iconHostOf("chat.deepseek.com/"), "chat.deepseek.com");
  assert.equal(iconHostOf("  //Example.com#x  "), "Example.com");
  assert.equal(iconHostOf(""), "");
});

test("iconSrcOf 与 badgeColors 行为与旧后台一致", () => {
  assert.equal(iconSrcOf({ icon: "https://a.test/x.png", iconHost: "zzz.test" }, true), "https://a.test/x.png");
  assert.equal(iconSrcOf({ icon: "", iconHost: "github.com" }, false), "");
  assert.equal(iconSrcOf({ icon: "", iconHost: "github.com" }, true), "https://favicon.im/github.com?size=64");
  assert.deepEqual(badgeColors({ tint: "", letterColor: "" }), { tint: "", letterColor: "" });
  assert.deepEqual(badgeColors({ tint: "#112233", letterColor: "" }), { tint: "#112233", letterColor: "#ffffff" });
  assert.deepEqual(badgeColors({ tint: "bad", letterColor: "#abcdef" }), { tint: "", letterColor: "#abcdef" });
});

test("validUrl / validImageRef 拒绝危险与不支持的形式", () => {
  assert.equal(validUrl("https://example.com"), true);
  assert.equal(validUrl("http://localhost:8080/a"), true);
  assert.equal(validUrl("ftp://example.com"), false);
  assert.equal(validUrl("https://example.com/a b"), false);
  assert.equal(validUrl("https://example.com/\"x\""), false);
  assert.equal(validUrl("javascript:alert(1)"), false);
  assert.equal(validImageRef("data:image/png;base64,AAAA"), true);
  assert.equal(validImageRef("data:image/svg+xml;base64,AAAA"), false);
  assert.equal(validImageRef("https://example.com/logo.png"), true);
});

test("engineErrors 与 firstEngineError 文案与旧后台一致", () => {
  const ok = { name: "必应", search: "https://www.bing.com/search?q=", home: "", icon: "" };
  assert.deepEqual(engineErrors(ok), {});
  assert.equal(firstEngineError(engineErrors({ ...ok, name: " " })), "请填写搜索引擎名称");
  assert.equal(
    firstEngineError(engineErrors({ ...ok, search: "" })),
    "请填写搜索地址，例如 https://www.bing.com/search?q="
  );
  assert.equal(
    firstEngineError(engineErrors({ ...ok, search: "www.bing.com" })),
    "搜索地址需为 http:// 或 https:// 开头的网址"
  );
  assert.equal(
    firstEngineError(engineErrors({ ...ok, home: "https://a.test/%s" })),
    "主页地址需为 http:// 或 https:// 开头的网址"
  );
  assert.match(firstEngineError(engineErrors({ ...ok, icon: "data:image/svg+xml;base64,AA" })), /图标地址需为/);
  assert.equal(isEngineOn({ enabled: false }), false);
  assert.equal(isEngineOn({ enabled: true }), true);
});

test("normalizeSiteContent 对缺省与越界值做回退", () => {
  assert.deepEqual(normalizeSiteContent(undefined), SITE_CONTENT_DEFAULTS);
  const n = normalizeSiteContent({ enabled: false, maxPosts: 999, postsTitle: " ", maxTags: 0 });
  assert.equal(n.enabled, false);
  assert.equal(n.maxPosts, 50);
  assert.equal(n.postsTitle, "最新文章");
  assert.equal(n.maxTags, 20);
  assert.equal(n.pagesEnabled, true);
});

test("normalizeSpec 补齐全部字段，iconMode 固定 letter", () => {
  const spec = normalizeSpec({
    settings: {
      title: "导航",
      showClock: false,
      iconMode: "icon",
      engines: [{ id: "", name: "A", search: "https://a.test/?q=", home: "", icon: "" } as never],
    } as never,
    groups: [{ id: "g1", name: "开发", items: [{ id: "i1", name: "X", url: "https://x.test" }] } as never],
  });
  assert.equal(spec.settings.iconMode, "letter");
  assert.equal(spec.settings.faviconEnabled, false);
  assert.equal(spec.settings.engines[0].enabled, true);
  assert.ok(spec.settings.engines[0].id.length > 0);
  assert.equal(spec.groups[0].disabled, false);
  assert.equal(spec.groups[0].items[0].disabled, false);
  assert.equal(spec.groups[0].items[0].icon, "");
  assert.deepEqual(spec.settings.siteContent, SITE_CONTENT_DEFAULTS);
  assert.equal(spec.rev, 0);
});

test("groupStats / copyItemName / parseSiteCount / formatTime", () => {
  assert.deepEqual(
    groupStats({ items: [{ disabled: true }, { disabled: false }, { disabled: true }] as never }),
    { total: 3, disabled: 2 }
  );
  assert.equal(copyItemName("GitHub"), "GitHub 副本");
  assert.equal(copyItemName(""), "新站点 副本");
  assert.equal([...copyItemName("x".repeat(60))].length, MAX_ITEM_NAME);
  assert.equal(parseSiteCount(""), 0);
  assert.equal(parseSiteCount("0"), 1);
  assert.equal(parseSiteCount("999"), 50);
  assert.equal(parseSiteCount("12"), 12);
  assert.equal(parseSiteCount("abc"), 0);
  assert.match(formatTime("2026-12-20T10:05:00Z"), /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$/);
  assert.equal(formatTime("not-a-date"), "");
  assert.equal(formatTime(""), "");
});

test("checkImageFile 校验类型与 200KB 上限", () => {
  assert.equal(checkImageFile(null), "");
  assert.equal(checkImageFile({ type: "image/png", size: 1024 }), "");
  assert.equal(checkImageFile({ type: "image/svg+xml", size: 10 }), "仅支持 PNG / JPEG / WebP / GIF 图片");
  assert.equal(checkImageFile({ type: "image/png", size: 300 * 1024 }), "图片太大，请选择 200KB 以内的图片");
});

test("parseFooterLinks 把文本里的网址变成链接并保留尾部标点", () => {
  const parts = parseFooterLinks("访问 https://example.com/x。或者 example.org/y");
  assert.equal(parts.find((p) => p.href === "https://example.com/x")?.text, "https://example.com/x");
  assert.equal(parts.find((p) => p.href === "https://example.org/y")?.text, "example.org/y");
  assert.ok(parts.some((p) => p.text === "。或者 " || p.text === "。或者"));
  const plain = parseFooterLinks("纯文本 没有链接");
  assert.equal(plain.map((p) => p.text).join(""), "纯文本 没有链接");
});

test("validateSpec 覆盖主要校验分支", () => {
  const base = normalizeSpec({
    settings: {
      title: "导航",
      engines: [{ id: "e1", name: "必应", search: "https://b.test/?q=", home: "", icon: "", enabled: true }],
    },
    groups: [{ id: "g1", name: "开发", items: [{ id: "i1", name: "GitHub", url: "https://github.com" }] }],
  });
  assert.equal(validateSpec(base), "");
  assert.equal(validateSpec({ ...base, groups: [] }), "至少保留一个分类");
  assert.equal(validateSpec({ ...base, settings: { ...base.settings, engines: [] } }), "至少开启一个搜索引擎");
  const badGroup = normalizeSpec({ ...base, groups: [{ id: "g1", name: " ", items: [] }] });
  assert.equal(validateSpec(badGroup), "分类名称不能为空");
  const badItem = normalizeSpec({ ...base, groups: [{ id: "g1", name: "开发", items: [{ id: "i1", name: "X", url: "x.test" }] }] });
  assert.match(validateSpec(badItem), /链接不合法/);
  // 直接构造越过上限的对象（normalizeSiteContent 会把 999 夹回 50，这里测校验本身）
  const scBad = { ...base, settings: { ...base.settings, siteContent: { ...base.settings.siteContent, maxPosts: 60 } } };
  assert.equal(validateSpec(scBad), "站内内容分组最多显示条数需在 1~50 之间");
  const scTitle = {
    ...base,
    settings: { ...base.settings, siteContent: { ...base.settings.siteContent, postsTitle: "x".repeat(21) } },
  };
  assert.match(validateSpec(scTitle), /过长（最多 20 字）/);
  const scOff = {
    ...base,
    settings: { ...base.settings, siteContent: { ...base.settings.siteContent, enabled: false, maxPosts: 60 } },
  };
  assert.equal(validateSpec(scOff), "");
  // 条数留空（0）交给后端补默认值，前端放行
  const scZero = {
    ...base,
    settings: { ...base.settings, siteContent: { ...base.settings.siteContent, maxPosts: 0 } },
  };
  assert.equal(validateSpec(scZero), "");
});

test("syncSpecInPlace 保留对象引用并同步后端规范化结果", () => {
  const current = normalizeSpec({
    settings: { title: " 导航 ", logo: "https://a.test/x.png", engines: [] },
    groups: [{ id: "g1", name: " 开发 ", items: [{ id: "i1", name: "X", url: "https://x.test" }] }],
  });
  const item = current.groups[0].items[0];
  const next = normalizeSpec({
    settings: { title: "导航", logo: "https://a.test/x.png", engines: [] },
    groups: [{ id: "g1", name: "开发", items: [{ id: "i1", name: "X", url: "https://x.test", disabled: false }] }],
  });
  next.rev = 7;
  next.updatedAt = "2026-12-21T00:00:00Z";
  syncSpecInPlace(current, next);
  assert.equal(current.groups[0].items[0], item);
  assert.equal(current.groups[0].items[0].url, "https://x.test");
  assert.equal(current.rev, 7);
  assert.equal(current.settings.title, "导航");

  // 结构变化（id 被后端重新生成）时整体替换
  const replaced = normalizeSpec({ ...next, groups: [{ id: "g2", name: "新", items: [] }] });
  syncSpecInPlace(current, replaced);
  assert.equal(current.groups[0].id, "g2");
});

/* ============ AI 创作：草稿转换与应用 ============ */

import { applyDraft, draftUrlKey, toDraftGroups } from "../src/utils/nav.ts";

function navGroup(id: string, name: string, items: Array<[string, string]> = []): any {
  return {
    id,
    name,
    disabled: false,
    items: items.map(([n, u], i) => ({
      id: `${id}-i${i}`,
      name: n,
      url: u,
      icon: "",
      iconHost: "",
      tint: "",
      letterColor: "",
      initial: "",
      disabled: false,
    })),
  };
}

function draftGroup(id: string, name: string, items: Array<[string, string, boolean?]>) {
  return {
    id,
    name,
    items: items.map(([n, u, sel], i) => ({
      id: `${id}-d${i}`,
      name: n,
      url: u,
      selected: sel !== false,
    })),
  };
}

test("toDraftGroups 补齐 id 并默认全选，忽略无效项", () => {
  const drafts = toDraftGroups({
    groups: [
      { name: " AI 工具 ", items: [{ name: "ChatGPT", url: "https://chatgpt.com" }] },
      { name: "开发", items: [{ name: "GitHub", url: "https://github.com" }, { name: "", url: "" }] },
    ],
  });
  assert.equal(drafts.length, 2);
  assert.equal(drafts[0].name, "AI 工具");
  assert.ok(drafts[0].id);
  assert.equal(drafts[0].items[0].selected, true);
  assert.equal(drafts[1].items.length, 2);
  assert.deepEqual(toDraftGroups({ groups: [] }), []);
});

test("applyDraft append：同名分类改名「原名 2」并新增", () => {
  const groups = [navGroup("g1", "开发", [["GitHub", "https://github.com"]])];
  const draft = [draftGroup("d1", "开发", [["GitLab", "https://gitlab.com"]]), draftGroup("d2", "AI 工具", [["ChatGPT", "https://chatgpt.com"]])];
  const res = applyDraft(groups, draft, "append");
  assert.equal(res.groups.length, 3);
  assert.equal(res.groups[0].name, "开发");
  assert.equal(res.groups[0].items.length, 1);
  assert.equal(res.groups[1].name, "开发 2");
  assert.equal(res.groups[2].name, "AI 工具");
  assert.equal(res.summary.addedGroups, 2);
  assert.equal(res.summary.addedItems, 2);
  assert.deepEqual(res.summary.renamedGroups, ["开发 2"]);
  // 不修改入参
  assert.equal(groups.length, 1);
});

test("applyDraft merge：合并同名分类并跳过重复 URL，不存在则新增", () => {
  const groups = [navGroup("g1", "AI 工具", [["ChatGPT", "https://chatgpt.com/"]])];
  const draft = [
    draftGroup("d1", "ai 工具", [
      ["ChatGPT 旧", "https://www.chatgpt.com/#x", true],
      ["Claude", "https://claude.ai", true],
      ["未勾选", "https://skipped.example", false],
    ]),
    draftGroup("d2", "影音", [["Bilibili", "https://bilibili.com", true]]),
  ];
  const res = applyDraft(groups, draft, "merge");
  assert.equal(res.groups.length, 2);
  assert.equal(res.groups[0].name, "AI 工具");
  assert.deepEqual(res.groups[0].items.map((it) => it.name), ["ChatGPT", "Claude"]);
  assert.equal(res.groups[1].name, "影音");
  assert.equal(res.summary.mergedGroups, 1);
  assert.equal(res.summary.addedGroups, 1);
  assert.equal(res.summary.skippedDuplicates, 1);
  assert.equal(res.summary.addedItems, 2);
  assert.deepEqual(res.summary.renamedGroups, []);
});

test("applyDraft merge：分类站点达到 60 上限后不再追加", () => {
  const existingItems: Array<[string, string]> = [];
  for (let i = 0; i < 60; i += 1) existingItems.push([`站点${i}`, `https://example.com/${i}`]);
  const groups = [navGroup("g1", "大分类", existingItems)];
  const draft = [draftGroup("d1", "大分类", [["新站点", "https://new.example"], ["同站", "https://example.com/1"]])];
  const res = applyDraft(groups, draft, "merge");
  assert.equal(res.groups[0].items.length, 60);
  assert.equal(res.summary.addedItems, 0);
  assert.equal(res.summary.skippedDuplicates, 1);
});

test("applyDraft replace：只写入已勾选的分类与站点", () => {
  const groups = [navGroup("g1", "旧分类", [["旧站", "https://old.example"]])];
  const draft = [
    draftGroup("d1", "新分类", [["站点A", "https://a.example", true], ["站点B", "https://b.example", false]]),
    draftGroup("d2", "全不选", [["站点C", "https://c.example", false]]),
  ];
  const res = applyDraft(groups, draft, "replace");
  assert.equal(res.groups.length, 1);
  assert.equal(res.groups[0].name, "新分类");
  assert.deepEqual(res.groups[0].items.map((it) => it.name), ["站点A"]);
  assert.equal(res.groups[0].items[0].icon, "");
  assert.equal(res.summary.addedGroups, 1);
  assert.equal(res.summary.addedItems, 1);
});

test("applyDraft 过滤未勾选与非法 URL 的站点", () => {
  const groups: any[] = [];
  const draft = [
    draftGroup("d1", "分类", [
      ["好站", "https://good.example", true],
      ["坏链", "javascript:alert(1)", true],
      ["没选", "https://no.example", false],
    ]),
  ];
  const res = applyDraft(groups, draft, "append");
  assert.equal(res.groups.length, 1);
  assert.deepEqual(res.groups[0].items.map((it) => it.name), ["好站"]);
  assert.equal(res.groups[0].items[0].hasOwnProperty("selected"), false);
});

test("draftUrlKey 归一化协议、www、大小写、片段与末尾斜杠", () => {
  assert.equal(draftUrlKey("https://www.Example.com/Path/#top"), draftUrlKey("http://example.com/Path"));
  assert.notEqual(draftUrlKey("https://example.com/a"), draftUrlKey("https://example.com/b"));
});
