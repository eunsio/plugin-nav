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
import type { NavSpec } from "@/types/nav";
import { normalizeSpec } from "@/utils/nav";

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
