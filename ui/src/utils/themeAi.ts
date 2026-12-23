/**
 * AI 生成主题（主题页内）的纯逻辑：提示词校验、改动摘要、对话历史维护。
 * 这些函数不依赖 DOM、网络或 Vue 响应式，可直接在 Node 中做单元测试。
 */
import type { NavAiThemeChange, NavAiThemeTurn } from "@/types/nav";
import { firstRunes, runeLength } from "./nav.ts";

export const AI_THEME_PROMPT_MIN = 2;
export const AI_THEME_PROMPT_MAX = 2000;
/** 请求时最多携带最近 8 轮历史，与后端截断规则一致。 */
export const AI_THEME_HISTORY_MAX = 8;
/** 本地保留的历史上限：8 轮 × 每轮 user + assistant 两条。 */
export const AI_THEME_HISTORY_LOCAL_MAX = AI_THEME_HISTORY_MAX * 2;

export type PromptCheck =
  | { ok: true; prompt: string }
  | { ok: false; error: string };

/** 校验并修剪提示词：长度按 Unicode 码点计数（与后端 rune 计数一致）。 */
export function checkThemePrompt(raw: string): PromptCheck {
  const prompt = String(raw ?? "").trim();
  const runes = runeLength(prompt);
  if (runes < AI_THEME_PROMPT_MIN) {
    return {
      ok: false,
      error: `请输入你想要的导航样式描述（至少 ${AI_THEME_PROMPT_MIN} 个字）`,
    };
  }
  if (runes > AI_THEME_PROMPT_MAX) {
    return {
      ok: false,
      error: `描述过长（最多 ${AI_THEME_PROMPT_MAX} 字），请精简后重试`,
    };
  }
  return { ok: true, prompt };
}

/** 助手回复摘要：把改动清单压成一句中文，作为下一轮的对话历史。 */
export function changeSummary(changes: NavAiThemeChange[]): string {
  if (!changes || changes.length === 0) return "未改动任何样式";
  return changes.map((c) => `${c.label} ${c.from} → ${c.to}`).join("；");
}

/** 追加一轮对话（user + assistant）并截断到本地上限。 */
export function appendThemeAiHistory(
  history: NavAiThemeTurn[],
  prompt: string,
  changes: NavAiThemeChange[]
): NavAiThemeTurn[] {
  return [
    ...history,
    { role: "user" as const, content: prompt },
    { role: "assistant" as const, content: changeSummary(changes) },
  ].slice(-AI_THEME_HISTORY_LOCAL_MAX);
}

/** 请求时携带的最近历史（最多 8 条），不修改原数组。 */
export function historyForRequest(history: NavAiThemeTurn[]): NavAiThemeTurn[] {
  return (history ?? []).slice(-AI_THEME_HISTORY_MAX);
}

/** 移除历史末尾的一轮（user + assistant），用于撤销上一次 AI 调整。 */
export function dropLastThemeAiTurn(history: NavAiThemeTurn[]): NavAiThemeTurn[] {
  const next = [...(history ?? [])];
  if (next.length >= 2 && next[next.length - 1].role === "assistant") {
    next.pop();
    next.pop();
  }
  return next;
}

/** 提示词过长时用于展示的截断文本。 */
export function clipThemePrompt(raw: string, max = 60): string {
  const text = String(raw ?? "").trim();
  return runeLength(text) <= max ? text : firstRunes(text, max) + "…";
}
