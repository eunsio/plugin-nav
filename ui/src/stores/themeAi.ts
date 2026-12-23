/**
 * AI 生成主题（主题页内）的页面级状态：
 * Halo Console 的 VTabs 会卸载非激活标签页的子组件，因此把提示词、对话历史、生成状态与撤销快照放在
 * 模块级 reactive 对象里；生成中切走不会中止请求，回到主题页时由组件把最新结果应用到本地草稿。
 */
import { reactive } from "vue";
import type {
  NavAiStatus,
  NavAiThemeChange,
  NavAiThemeResult,
  NavAiThemeTurn,
  NavTheme,
} from "@/types/nav";
import { errorMessage, fetchAiStatus, generateAiTheme, isAiCancelled } from "@/api/nav";
import { normalizeTheme } from "@/utils/theme";
import {
  AI_THEME_HISTORY_MAX,
  AI_THEME_PROMPT_MAX,
  AI_THEME_PROMPT_MIN,
  appendThemeAiHistory,
  changeSummary,
  checkThemePrompt,
  dropLastThemeAiTurn,
  historyForRequest,
} from "@/utils/themeAi.ts";

export { AI_THEME_HISTORY_MAX, AI_THEME_PROMPT_MAX, AI_THEME_PROMPT_MIN, changeSummary };

/** AI FOUNDATION 在应用市场的页面（可选依赖的推荐应用 id）。 */
export const AI_FOUNDATION_STORE_URL = "https://www.halo.run/store/apps/app-acslk9nu";

/** 主题页的示例提示词：点一下即可填入输入框。 */
export const AI_THEME_EXAMPLES: Array<{ label: string; prompt: string }> = [
  {
    label: "清爽浅色",
    prompt: "做成清爽的浅色风格：主色用湖蓝色，背景从浅蓝渐变到近白，大圆角，卡片用描边样式，页面稍微宽松一些",
  },
  {
    label: "深色科技",
    prompt: "深色模式优先：午夜蓝背景，主色用亮青色，点阵背景，等宽字体，卡片无底色、直角",
  },
  {
    label: "暖色阅读",
    prompt: "暖色纸张质感：米黄背景，主色用深棕色，衬线字体，宽松密度，纯色背景，适合阅读",
  },
  {
    label: "色调微调",
    prompt: "保持现在的布局不变，把浅色和深色的主色都再深一点，背景稍微暗一些，提高可读性",
  },
];

export interface ThemeAiUndo {
  before: NavTheme;
  changes: NavAiThemeChange[];
}

export interface ThemeAiState {
  status: NavAiStatus | null;
  statusLoading: boolean;
  statusError: string;
  prompt: string;
  generating: boolean;
  error: string;
  cancelledNotice: boolean;
  result: NavAiThemeResult | null;
  /** 每次成功生成递增；组件据此判断是否有尚未应用的新结果。 */
  revision: number;
  /** 最近一次已被应用到本地草稿的 revision。 */
  appliedRevision: number;
  /** 最近一次成功生成对应的用户描述（用于展示）。 */
  lastPrompt: string;
  /** 对话历史：每轮用户描述与助手改动摘要，用于多轮微调。 */
  history: NavAiThemeTurn[];
  /** 最近一次已应用改动之前的主题快照，用于一键撤销。 */
  undo: ThemeAiUndo | null;
}

export const themeAiState = reactive<ThemeAiState>({
  status: null,
  statusLoading: false,
  statusError: "",
  prompt: "",
  generating: false,
  error: "",
  cancelledNotice: false,
  result: null,
  revision: 0,
  appliedRevision: 0,
  lastPrompt: "",
  history: [],
  undo: null,
});

let controller: AbortController | null = null;
/** 每次生成递增，忽略已取消/过期的响应。 */
let runToken = 0;
/** 本次请求发起前的主题快照（成功时写入 undo）。 */
let pendingBefore: NavTheme | null = null;

export function cloneTheme(t: NavTheme | null | undefined): NavTheme {
  return normalizeTheme(JSON.parse(JSON.stringify(t ?? null)) as Partial<NavTheme>);
}

/** 查询 AI 可用性；已加载过且非强制刷新时直接返回缓存结果。 */
export async function loadThemeAiStatus(force = false): Promise<void> {
  if (themeAiState.statusLoading) return;
  if (themeAiState.status && !force) return;
  themeAiState.statusLoading = true;
  themeAiState.statusError = "";
  try {
    themeAiState.status = await fetchAiStatus();
  } catch (error) {
    themeAiState.statusError = errorMessage(error);
    themeAiState.status = null;
  } finally {
    themeAiState.statusLoading = false;
  }
}

/** 取消正在进行的生成（保留上一次结果与历史）。 */
export function cancelThemeAi() {
  runToken += 1;
  if (controller) {
    controller.abort();
    controller = null;
  }
  themeAiState.generating = false;
  themeAiState.cancelledNotice = true;
}

/**
 * 发起主题生成：以 current 为合并基准，最多请求最近 8 条历史。
 * 成功后递增 revision 并把改动摘要写进历史；应用与撤销由主题页组件完成。
 */
export async function runThemeAi(current: NavTheme): Promise<boolean> {
  if (themeAiState.generating) return false;
  const checked = checkThemePrompt(themeAiState.prompt);
  if (!checked.ok) {
    themeAiState.error = checked.error;
    return false;
  }
  const prompt = checked.prompt;
  const token = ++runToken;
  controller = new AbortController();
  pendingBefore = cloneTheme(current);
  themeAiState.generating = true;
  themeAiState.error = "";
  themeAiState.cancelledNotice = false;
  try {
    const result = await generateAiTheme(
      {
        prompt,
        current: cloneTheme(current),
        history: historyForRequest(themeAiState.history),
      },
      controller.signal
    );
    if (token !== runToken) return false;
    themeAiState.result = result;
    themeAiState.lastPrompt = prompt;
    themeAiState.undo = { before: pendingBefore ?? cloneTheme(current), changes: result.changes };
    themeAiState.history = appendThemeAiHistory(themeAiState.history, prompt, result.changes);
    themeAiState.revision += 1;
    return true;
  } catch (error) {
    if (token !== runToken) return false;
    if (controller?.signal.aborted || isAiCancelled(error)) {
      themeAiState.cancelledNotice = true;
      return false;
    }
    themeAiState.error = errorMessage(error);
    return false;
  } finally {
    if (token === runToken) {
      themeAiState.generating = false;
      controller = null;
      pendingBefore = null;
    }
  }
}

/** 标记最新结果已应用到本地草稿。 */
export function markThemeAiApplied() {
  themeAiState.appliedRevision = themeAiState.revision;
}

/**
 * 撤销最近一次 AI 应用：返回改动前的主题快照（深拷贝），并把这轮对话从历史中移除。
 * 没有可撤销的应用时返回 null。
 */
export function undoThemeAi(): NavTheme | null {
  const undo = themeAiState.undo;
  if (!undo) return null;
  const before = cloneTheme(undo.before);
  // 移除历史末尾本轮 user + assistant 两条
  themeAiState.history = dropLastThemeAiTurn(themeAiState.history);
  themeAiState.undo = null;
  themeAiState.result = null;
  themeAiState.error = "";
  themeAiState.cancelledNotice = false;
  markThemeAiApplied();
  return before;
}

/** 清空错误/取消提示（重新输入时调用）。 */
export function clearThemeAiNotice() {
  themeAiState.error = "";
  themeAiState.cancelledNotice = false;
}

/** 页面重新加载配置（放弃修改/409 刷新）后清空 AI 主题对话、结果与撤销快照。 */
export function resetThemeAiSession() {
  cancelThemeAi();
  themeAiState.cancelledNotice = false;
  themeAiState.error = "";
  themeAiState.result = null;
  themeAiState.undo = null;
  themeAiState.history = [];
  themeAiState.lastPrompt = "";
  themeAiState.appliedRevision = themeAiState.revision;
  themeAiState.status = null;
  themeAiState.statusError = "";
}
