/**
 * 访问插件在 Halo Console 暴露的自定义接口：
 * GET  /apis/console.api.eunsio.github.io/v1alpha1/state   读取配置
 * PUT  /apis/console.api.eunsio.github.io/v1alpha1/state   保存配置（带 rev 乐观锁）
 * GET  /apis/console.api.eunsio.github.io/v1alpha1/export  导出 JSON
 * GET  /apis/console.api.eunsio.github.io/v1alpha1/html    导出静态 HTML
 *
 * 所有请求带 mute: true：宿主 axios 拦截器会对每个非 mute 的错误弹自带 toast，
 * 而本插件接口错误体是 { error: "中文" }，不 mute 会与页面自己的提示重复。
 */
import { axiosInstance } from "@halo-dev/api-client";
import type {
  NavAiRequest,
  NavAiResult,
  NavAiStatus,
  NavAiThemeChange,
  NavAiThemeRequest,
  NavAiThemeResult,
  NavSpec,
} from "@/types/nav";
import { normalizeSpec } from "@/utils/nav";
import { normalizeTheme } from "@/utils/theme";

export const CONSOLE_API_BASE = "/apis/console.api.eunsio.github.io/v1alpha1";

/** Halo 站点可能部署在子路径下，从当前 Console 地址反推上下文路径。 */
export const CONTEXT_PATH = window.location.pathname.replace(/\/console\/.*$/, "");

export const PUBLIC_PAGE_URL = (base = CONTEXT_PATH) => `${base}/nav`;

/** `mute` 是宿主 axios 拦截器读取的私有选项，不在 axios 类型里。 */
const SILENT = { mute: true } as never;

export class NavApiError extends Error {
  status: number;
  data: Record<string, unknown>;

  constructor(message: string, status: number, data: Record<string, unknown>) {
    super(message);
    this.name = "NavApiError";
    this.status = status;
    this.data = data;
  }
}

function toApiError(error: unknown): NavApiError {
  const e = error as {
    message?: string;
    response?: { status?: number; data?: unknown };
  };
  const status = Number(e?.response?.status ?? 0);
  const data = (e?.response?.data ?? {}) as Record<string, unknown>;
  let message = typeof data.error === "string" ? data.error : "";
  if (!message) message = e?.message || "请求失败，请稍后重试";
  return new NavApiError(message, status, data);
}

export function errorMessage(error: unknown): string {
  if (error instanceof NavApiError) return error.message;
  if (error instanceof Error) return error.message || "请求失败，请稍后重试";
  if (typeof error === "object" && error !== null) {
    const candidate = error as {
      message?: string;
      response?: { data?: { error?: string; message?: string; detail?: string } };
    };
    return (
      candidate.response?.data?.error ||
      candidate.response?.data?.message ||
      candidate.response?.data?.detail ||
      candidate.message ||
      "请求失败，请稍后重试"
    );
  }
  return String(error) || "请求失败，请稍后重试";
}

/** 409 冲突时响应体里带有最新配置，供页面提示用户重新加载。 */
export function conflictStateOf(error: unknown): NavSpec | null {
  if (!(error instanceof NavApiError) || error.status !== 409) return null;
  const state = error.data?.state;
  return state && typeof state === "object" ? normalizeSpec(state as Partial<NavSpec>) : null;
}

export async function fetchState(): Promise<NavSpec> {
  try {
    const { data } = await axiosInstance.get(`${CONSOLE_API_BASE}/state`, SILENT);
    return normalizeSpec(data as Partial<NavSpec>);
  } catch (error) {
    throw toApiError(error);
  }
}

export interface SaveResult {
  ok: boolean;
  state: NavSpec;
}

export async function saveState(spec: NavSpec): Promise<SaveResult> {
  try {
    const { data } = await axiosInstance.put(
      `${CONSOLE_API_BASE}/state`,
      spec,
      SILENT
    );
    const body = (data ?? {}) as { ok?: boolean; state?: Partial<NavSpec> };
    return { ok: body.ok !== false, state: normalizeSpec(body.state ?? spec) };
  } catch (error) {
    throw toApiError(error);
  }
}

function triggerBlobDownload(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function filenameFromDisposition(header: string | undefined, fallback: string): string {
  if (!header) return fallback;
  const star = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(header);
  if (star?.[1]) {
    try {
      return decodeURIComponent(star[1]);
    } catch {
      /* 非法编码时用回退名称 */
    }
  }
  const plain = /filename\s*=\s*"?([^";]+)"?/i.exec(header);
  return plain?.[1] || fallback;
}

export async function exportJson(): Promise<void> {
  try {
    const res = await axiosInstance.get(`${CONSOLE_API_BASE}/export`, {
      ...(SILENT as object),
      responseType: "blob",
    });
    const headers = (res.headers ?? {}) as Record<string, string | undefined>;
    const filename = filenameFromDisposition(
      headers["content-disposition"],
      "nav-site.json"
    );
    triggerBlobDownload(res.data as Blob, filename);
  } catch (error) {
    throw toApiError(error);
  }
}

export interface HtmlExportResult {
  source: string;
  stale: boolean;
}

export async function exportHtml(): Promise<HtmlExportResult> {
  try {
    const res = await axiosInstance.get(`${CONSOLE_API_BASE}/html`, {
      ...(SILENT as object),
      responseType: "blob",
    });
    const headers = (res.headers ?? {}) as Record<string, string | undefined>;
    const filename = filenameFromDisposition(
      headers["content-disposition"],
      "index.html"
    );
    triggerBlobDownload(res.data as Blob, filename);
    return {
      source: headers["x-html-source"] ?? "generated",
      stale: headers["x-html-stale"] === "1",
    };
  } catch (error) {
    throw toApiError(error);
  }
}

/* ---------------- AI 创作 ---------------- */

/** 生成可能耗时 5~60 秒，单独放宽超时，避免宿主 axios 默认超时提前中断。 */
const AI_GENERATE_TIMEOUT = 180_000;

/** AI 请求是否由前端主动取消（AbortController 或 axios CanceledError）。 */
export function isAiCancelled(error: unknown): boolean {
  const e = error as {
    code?: string;
    name?: string;
    message?: string;
    __CANCEL__?: boolean;
    status?: number;
  };
  if (!e) return false;
  if (e.status === 499) return true;
  if (e.code === "ERR_CANCELED" || e.__CANCEL__) return true;
  if (e.name === "CanceledError" || e.name === "AbortError") return true;
  return /canceled|cancelled/i.test(String(e.message ?? ""));
}

/** GET /ai：查询 AI 创作是否可用（不触发模型调用/计费）。 */
export async function fetchAiStatus(): Promise<NavAiStatus> {
  try {
    const { data } = await axiosInstance.get(`${CONSOLE_API_BASE}/ai`, SILENT);
    const body = (data ?? {}) as Partial<NavAiStatus>;
    return {
      available: body.available === true,
      foundationEnabled: body.foundationEnabled === true,
      modelReady: body.modelReady === true,
      reason: typeof body.reason === "string" ? body.reason : "",
    };
  } catch (error) {
    throw toApiError(error);
  }
}

/** POST /ai：按提示词生成导航草稿（分类 + 站点）。失败抛 NavApiError（中文提示）。 */
export async function generateAiDraft(
  input: NavAiRequest,
  signal?: AbortSignal
): Promise<NavAiResult> {
  try {
    const res = await axiosInstance.post(`${CONSOLE_API_BASE}/ai`, input, {
      ...(SILENT as object),
      timeout: AI_GENERATE_TIMEOUT,
      signal,
    });
    const body = (res.data ?? {}) as Partial<NavAiResult>;
    return {
      groups: Array.isArray(body.groups) ? body.groups : [],
      stats: {
        groups: Number(body.stats?.groups ?? 0),
        items: Number(body.stats?.items ?? 0),
        dropped: Number(body.stats?.dropped ?? 0),
        duplicates: Number(body.stats?.duplicates ?? 0),
      },
      dropped: Array.isArray(body.dropped) ? body.dropped : [],
      warnings: Array.isArray(body.warnings) ? body.warnings.map(String) : [],
      usage: {
        inputTokens: Number(body.usage?.inputTokens ?? 0),
        outputTokens: Number(body.usage?.outputTokens ?? 0),
      },
      finishReason: String(body.finishReason ?? ""),
    };
  } catch (error) {
    // 取消由调用方根据 AbortSignal 判断（AbortController.abort() 后 signal.aborted 为 true），
    // 这里只保留服务端返回的 499（客户端已断开）错误，便于区分。
    const apiError = toApiError(error);
    if (isAiCancelled(apiError)) throw apiError;
    throw apiError;
  }
}

/* ---------------- AI 生成主题 ---------------- */

/** 主题生成最多调用模型两次（对比度不足时自动修正一次），放宽超时避免宿主 axios 提前中断。 */
const AI_THEME_TIMEOUT = 180_000;

/** POST /ai-theme：按提示词生成/修改主题样式。失败抛 NavApiError（中文提示）。 */
export async function generateAiTheme(
  input: NavAiThemeRequest,
  signal?: AbortSignal
): Promise<NavAiThemeResult> {
  try {
    const res = await axiosInstance.post(`${CONSOLE_API_BASE}/ai-theme`, input, {
      ...(SILENT as object),
      timeout: AI_THEME_TIMEOUT,
      signal,
    });
    const body = (res.data ?? {}) as Partial<NavAiThemeResult>;
    const changes: NavAiThemeChange[] = Array.isArray(body.changes)
      ? body.changes.map((c) => ({
          field: String(c?.field ?? ""),
          label: String(c?.label ?? ""),
          from: String(c?.from ?? ""),
          to: String(c?.to ?? ""),
        }))
      : [];
    return {
      theme: normalizeTheme(body.theme ?? null),
      changes,
      warnings: Array.isArray(body.warnings) ? body.warnings.map(String) : [],
      usage: {
        inputTokens: Number(body.usage?.inputTokens ?? 0),
        outputTokens: Number(body.usage?.outputTokens ?? 0),
      },
      finishReason: String(body.finishReason ?? ""),
    };
  } catch (error) {
    throw toApiError(error);
  }
}
