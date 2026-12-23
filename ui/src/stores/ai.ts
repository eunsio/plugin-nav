/**
 * AI 创作页面级状态：
 * Halo Console 的 VTabs 会卸载非激活标签页的子组件，因此把状态放在模块级 reactive 对象里，
 * 切换标签再回来时提示词、草稿与生成状态都不丢失；生成中切走也不会中止请求。
 */
import { reactive } from "vue";
import type {
  NavAiDraftGroup,
  NavAiMode,
  NavAiResult,
  NavAiStatus,
} from "@/types/nav";
import {
  errorMessage,
  fetchAiStatus,
  generateAiDraft,
  isAiCancelled,
} from "@/api/nav";
import { toDraftGroups } from "@/utils/nav";

export const AI_PROMPT_MIN = 4;
export const AI_PROMPT_MAX = 2000;
export const AI_GROUP_MIN = 1;
export const AI_GROUP_MAX = 12;
export const AI_ITEMS_MIN = 1;
export const AI_ITEMS_MAX = 60;

/** AI FOUNDATION 在应用市场的页面（可选依赖的推荐应用 id）。 */
export const AI_FOUNDATION_STORE_URL = "https://www.halo.run/store/apps/app-acslk9nu";

export const AI_EXAMPLES: Array<{ label: string; prompt: string }> = [
  {
    label: "AI 工具",
    prompt: "整理常用 AI 工具网站，覆盖对话助手、AI 绘画、AI 编程、AI 搜索与办公提效，优先国内可直接访问的站点",
  },
  {
    label: "开发者",
    prompt: "整理开发者常用网站，覆盖代码托管、技术文档、包管理、云服务、调试工具与技术社区",
  },
  {
    label: "设计素材",
    prompt: "整理设计与创意常用网站，覆盖图片素材、配色工具、字体下载、图标库与设计灵感社区",
  },
  {
    label: "学习资讯",
    prompt: "整理学习与资讯网站，覆盖公开课、技术博客、问答社区、文档手册与科技新闻",
  },
];

export interface AiState {
  status: NavAiStatus | null;
  statusLoading: boolean;
  statusError: string;
  prompt: string;
  mode: NavAiMode;
  groupCount: number;
  itemsPerGroup: number;
  generating: boolean;
  error: string;
  cancelledNotice: boolean;
  draft: NavAiDraftGroup[];
  result: NavAiResult | null;
}

export const aiState = reactive<AiState>({
  status: null,
  statusLoading: false,
  statusError: "",
  prompt: "",
  mode: "append",
  groupCount: 6,
  itemsPerGroup: 8,
  generating: false,
  error: "",
  cancelledNotice: false,
  draft: [],
  result: null,
});

let controller: AbortController | null = null;
/** 每次生成递增，忽略已取消/过期的响应。 */
let runToken = 0;

function clampInt(value: unknown, min: number, max: number, fallback: number): number {
  const n = Number(value);
  if (!Number.isFinite(n)) return fallback;
  return Math.max(min, Math.min(max, Math.trunc(n)));
}

export function clampAiCounts() {
  aiState.groupCount = clampInt(aiState.groupCount, AI_GROUP_MIN, AI_GROUP_MAX, 6);
  aiState.itemsPerGroup = clampInt(aiState.itemsPerGroup, AI_ITEMS_MIN, AI_ITEMS_MAX, 8);
}

/** 查询 AI 可用性；已加载过且非强制刷新时直接返回缓存结果。 */
export async function loadAiStatus(force = false): Promise<void> {
  if (aiState.statusLoading) return;
  if (aiState.status && !force) return;
  aiState.statusLoading = true;
  aiState.statusError = "";
  try {
    aiState.status = await fetchAiStatus();
  } catch (error) {
    aiState.statusError = errorMessage(error);
    aiState.status = null;
  } finally {
    aiState.statusLoading = false;
  }
}

/** 取消正在进行的生成（保留上一次草稿）。 */
export function cancelAiGeneration() {
  runToken += 1;
  if (controller) {
    controller.abort();
    controller = null;
  }
  aiState.generating = false;
  aiState.cancelledNotice = true;
}

/**
 * 发起生成：成功才替换草稿；失败/取消不覆盖旧草稿。
 * @returns 是否成功得到新草稿
 */
export async function runAiGenerate(): Promise<boolean> {
  if (aiState.generating) return false;
  const prompt = aiState.prompt.trim();
  if (prompt.length < AI_PROMPT_MIN) {
    aiState.error = `请输入需要生成的导航内容描述（至少 ${AI_PROMPT_MIN} 个字）`;
    return false;
  }
  if (prompt.length > AI_PROMPT_MAX) {
    aiState.error = `描述过长（最多 ${AI_PROMPT_MAX} 字），请精简后重试`;
    return false;
  }
  clampAiCounts();
  const token = ++runToken;
  controller = new AbortController();
  aiState.generating = true;
  aiState.error = "";
  aiState.cancelledNotice = false;
  try {
    const result = await generateAiDraft(
      {
        prompt,
        mode: aiState.mode,
        groupCount: aiState.groupCount,
        itemsPerGroup: aiState.itemsPerGroup,
      },
      controller.signal
    );
    if (token !== runToken) return false;
    aiState.result = result;
    aiState.draft = toDraftGroups(result);
    return aiState.draft.length > 0;
  } catch (error) {
    if (token !== runToken) return false;
    if (controller?.signal.aborted || isAiCancelled(error)) {
      aiState.cancelledNotice = true;
      return false;
    }
    aiState.error = errorMessage(error);
    return false;
  } finally {
    if (token === runToken) {
      aiState.generating = false;
      controller = null;
    }
  }
}

/** 丢弃草稿（提示词与选项保留）。 */
export function clearAiDraft() {
  aiState.draft = [];
  aiState.result = null;
  aiState.error = "";
  aiState.cancelledNotice = false;
}

/** 页面重新加载配置（放弃修改/409 刷新）后清空 AI 草稿与应用痕迹。 */
export function resetAiSession() {
  cancelAiGeneration();
  aiState.cancelledNotice = false;
  clearAiDraft();
  aiState.status = null;
  aiState.statusError = "";
}
