import assert from "node:assert/strict";
import test from "node:test";
import {
  AI_THEME_HISTORY_LOCAL_MAX,
  AI_THEME_HISTORY_MAX,
  AI_THEME_PROMPT_MAX,
  AI_THEME_PROMPT_MIN,
  appendThemeAiHistory,
  changeSummary,
  checkThemePrompt,
  clipThemePrompt,
  dropLastThemeAiTurn,
  historyForRequest,
} from "../src/utils/themeAi.ts";
import type { NavAiThemeChange, NavAiThemeTurn } from "../src/types/nav.ts";

const c = (label: string, from: string, to: string): NavAiThemeChange => ({
  field: label,
  label,
  from,
  to,
});

test("提示词常量与后端一致（2~2000 字，历史 8 轮 / 本地 16 条）", () => {
  assert.equal(AI_THEME_PROMPT_MIN, 2);
  assert.equal(AI_THEME_PROMPT_MAX, 2000);
  assert.equal(AI_THEME_HISTORY_MAX, 8);
  assert.equal(AI_THEME_HISTORY_LOCAL_MAX, 16);
});

test("checkThemePrompt：修剪空白、按码点计数、拒绝过短/过长/纯空白", () => {
  const ok = checkThemePrompt("  做成深色科技风  ");
  assert.equal(ok.ok, true);
  if (ok.ok) assert.equal(ok.prompt, "做成深色科技风");

  assert.equal(checkThemePrompt("").ok, false);
  assert.equal(checkThemePrompt("   ").ok, false);
  const short = checkThemePrompt("暗");
  assert.equal(short.ok, false);
  if (!short.ok) assert.ok(short.error.includes("至少 2 个字"));

  // 两个 emoji / 汉字各算 1 个码点，可通过最小值
  const emoji = checkThemePrompt("🌙✨");
  assert.equal(emoji.ok, true);

  // 边界：2000 个汉字通过，2001 个拒绝
  assert.equal(checkThemePrompt("雾".repeat(AI_THEME_PROMPT_MAX)).ok, true);
  const long = checkThemePrompt("雾".repeat(AI_THEME_PROMPT_MAX + 1));
  assert.equal(long.ok, false);
  if (!long.ok) assert.ok(long.error.includes("最多 2000 字"));
});

test("changeSummary：拼接 label from → to，空清单给出固定文案", () => {
  assert.equal(changeSummary([]), "未改动任何样式");
  assert.equal(
    changeSummary([c("圆角", "标准圆角", "大圆角"), c("最大宽度", "1120px", "1440px")]),
    "圆角 标准圆角 → 大圆角；最大宽度 1120px → 1440px"
  );
  assert.equal(changeSummary([c("背景", "渐变", "点阵")]), "背景 渐变 → 点阵");
});

test("appendThemeAiHistory：追加 user + assistant 两条并截断到 16 条", () => {
  let history: NavAiThemeTurn[] = [];
  history = appendThemeAiHistory(history, "深色科技风", [c("圆角", "标准圆角", "直角")]);
  assert.equal(history.length, 2);
  assert.deepEqual(history[0], { role: "user", content: "深色科技风" });
  assert.equal(history[1].role, "assistant");
  assert.equal(history[1].content, "圆角 标准圆角 → 直角");

  for (let i = 0; i < 12; i++) {
    history = appendThemeAiHistory(history, `第 ${i} 次调整`, [c("密度", "标准", "宽松")]);
  }
  assert.equal(history.length, AI_THEME_HISTORY_LOCAL_MAX);
  // 末尾始终是最新一轮
  assert.equal(history[history.length - 1].role, "assistant");
  assert.equal(history[history.length - 2].content, "第 11 次调整");
});

test("historyForRequest：只带最近 8 条且不修改原数组", () => {
  const history: NavAiThemeTurn[] = Array.from({ length: 20 }, (_, i) => ({
    role: i % 2 === 0 ? ("user" as const) : ("assistant" as const),
    content: `m${i}`,
  }));
  const sent = historyForRequest(history);
  assert.equal(sent.length, AI_THEME_HISTORY_MAX);
  assert.equal(sent[0].content, "m12");
  assert.equal(sent[7].content, "m19");
  assert.equal(history.length, 20);

  const small: NavAiThemeTurn[] = [{ role: "user", content: "a" }, { role: "assistant", content: "b" }];
  assert.deepEqual(historyForRequest(small), small);
  assert.notEqual(historyForRequest(small), small, "应返回新数组");
});

test("dropLastThemeAiTurn：移除末尾 user + assistant 一轮，边界安全", () => {
  const history: NavAiThemeTurn[] = [
    { role: "user", content: "u1" },
    { role: "assistant", content: "a1" },
    { role: "user", content: "u2" },
    { role: "assistant", content: "a2" },
  ];
  const dropped = dropLastThemeAiTurn(history);
  assert.equal(dropped.length, 2);
  assert.equal(dropped[1].content, "a1");
  assert.equal(history.length, 4, "不修改原数组");

  assert.deepEqual(dropLastThemeAiTurn([]), []);
  assert.deepEqual(dropLastThemeAiTurn([{ role: "user", content: "only" }]), [{ role: "user", content: "only" }]);
  // 末尾不是 assistant 时不弹出（避免误删不成对的历史）
  const odd: NavAiThemeTurn[] = [
    { role: "user", content: "u1" },
    { role: "assistant", content: "a1" },
    { role: "user", content: "u2" },
  ];
  assert.equal(dropLastThemeAiTurn(odd).length, 3);
});

test("clipThemePrompt：超过上限按码点截断并追加省略号，空值安全", () => {
  assert.equal(clipThemePrompt("短描述"), "短描述");
  assert.equal(clipThemePrompt(""), "");
  assert.equal(clipThemePrompt(null as unknown as string), "");
  const long = "雾".repeat(80);
  const clipped = clipThemePrompt(long, 60);
  assert.equal([...clipped].length, 61);
  assert.ok(clipped.endsWith("…"));
  assert.equal(clipThemePrompt("🌙✨", 1), "🌙…");
});
