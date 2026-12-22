<script setup lang="ts">
/**
 * 配置页：基本信息、网站 Logo、搜索引擎、站内内容导航、数据导出。
 * 表单控件对齐 Halo Console 设置页（36px 输入框、.nav-label 14px/500）。
 */
import { computed, nextTick, ref, watch } from "vue";
import { Dialog, Toast, VButton, VCard, VSwitch } from "@halo-dev/components";
import type { NavEngine, NavSettings, NavSpec, NavSiteContent } from "@/types/nav";
import {
  DEFAULT_LOGO_URL,
  MAX_ENGINES,
  MAX_ENGINE_NAME,
  MAX_SITE_COUNT,
  MAX_SITE_TITLE,
  checkImageFile,
  engineErrors,
  firstEngineError,
  isEngineOn,
  newId,
  parseSiteCount,
} from "@/utils/nav";
import { fileSizeKb, readImageData } from "@/utils/file";
import { exportHtml, exportJson, errorMessage } from "@/api/nav";
import NavIcon from "./NavIcon.vue";
import NavTriCheckbox from "./NavTriCheckbox.vue";
import EngineIcon from "./EngineIcon.vue";

const props = defineProps<{ spec: NavSpec }>();
const emit = defineEmits<{ (e: "dirty"): void }>();

const settings = computed(() => props.spec.settings);
const engines = computed(() => settings.value.engines);
const sc = computed(() => settings.value.siteContent);
const faviconEnabled = computed(() => settings.value.faviconEnabled);

function markDirty() {
  emit("dirty");
}

/* ---------------- 基本信息 ---------------- */

function onTitleInput(event: Event) {
  settings.value.title = (event.target as HTMLInputElement).value;
  markDirty();
}
function onFooterInput(event: Event) {
  settings.value.footer = (event.target as HTMLTextAreaElement).value;
  markDirty();
}
function onShowClock(v: boolean) {
  settings.value.showClock = v;
  markDirty();
}
function onFaviconEnabled(v: boolean) {
  settings.value.faviconEnabled = v;
  markDirty();
}

/* ---------------- 网站 Logo ---------------- */

const logoHint = ref("建议正方形 PNG / WebP，200KB 以内");
const logoPreview = computed(() => settings.value.logo.trim() || DEFAULT_LOGO_URL);

function onLogoInput(event: Event) {
  settings.value.logo = (event.target as HTMLInputElement).value.trim();
  logoHint.value = "建议正方形 PNG / WebP，200KB 以内";
  markDirty();
}

async function onLogoFile(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = "";
  if (!file) return;
  const err = checkImageFile(file);
  if (err) {
    Toast.error(err);
    return;
  }
  try {
    settings.value.logo = await readImageData(file);
    logoHint.value = `已上传 ${file.name}（${fileSizeKb(file.size)}KB），保存后生效`;
    markDirty();
    Toast.success("已设置 Logo，保存后生效");
  } catch (e) {
    Toast.error(e instanceof Error ? e.message : "图片读取失败");
  }
}

function resetLogo() {
  settings.value.logo = "";
  logoHint.value = "已恢复默认 Logo，保存后生效";
  markDirty();
}

/* ---------------- 搜索引擎 ---------------- */

const engineEditing = ref(false);
const engineListEl = ref<HTMLElement | null>(null);

const firstEnabledId = computed(() => engines.value.find((e) => isEngineOn(e))?.id ?? "");

function hasOtherEnabled(engine: NavEngine): boolean {
  return engines.value.some((e) => e !== engine && isEngineOn(e));
}

function toggleEngine(engine: NavEngine, on: boolean) {
  if (!on && !hasOtherEnabled(engine)) {
    Toast.error("至少开启一个搜索引擎");
    return;
  }
  engine.enabled = on;
  markDirty();
}

function toggleEngineEditing() {
  engineEditing.value = !engineEditing.value;
}

function onEngineNameInput(engine: NavEngine, event: Event) {
  engine.name = (event.target as HTMLInputElement).value;
  markDirty();
}
function onEngineSearchInput(engine: NavEngine, event: Event) {
  engine.search = (event.target as HTMLInputElement).value;
  markDirty();
}
function onEngineHomeInput(engine: NavEngine, event: Event) {
  engine.home = (event.target as HTMLInputElement).value;
  markDirty();
}
function onEngineIconInput(engine: NavEngine, event: Event) {
  engine.icon = (event.target as HTMLInputElement).value;
  markDirty();
}

function moveEngine(index: number, delta: number) {
  const j = index + delta;
  if (j < 0 || j >= engines.value.length) return;
  const list = engines.value;
  [list[index], list[j]] = [list[j], list[index]];
  markDirty();
}

function removeEngine(engine: NavEngine) {
  const list = engines.value;
  if (list.length <= 1) {
    Toast.error("至少保留一个搜索引擎");
    return;
  }
  Dialog.warning({
    title: "删除搜索引擎",
    description: `确定删除搜索引擎「${engine.name || "未命名"}」？`,
    confirmType: "danger",
    confirmText: "删除",
    cancelText: "取消",
    onConfirm: () => {
      const idx = list.indexOf(engine);
      if (idx < 0) return;
      list.splice(idx, 1);
      // 删掉的是唯一开启的引擎时，自动开启剩下的第一个
      if (!list.some(isEngineOn)) list[0].enabled = true;
      markDirty();
    },
  });
}

function addEngine() {
  const list = engines.value;
  if (list.length >= MAX_ENGINES) {
    Toast.error(`搜索引擎最多 ${MAX_ENGINES} 个`);
    return;
  }
  const eng: NavEngine = {
    id: newId(),
    name: "新引擎",
    search: "",
    home: "",
    icon: "",
    enabled: true,
  };
  list.push(eng);
  engineEditing.value = true;
  markDirty();
  nextTick(() => {
    const row = engineListEl.value?.querySelector<HTMLElement>(`[data-eid="${eng.id}"]`);
    row?.scrollIntoView({ block: "nearest", behavior: "smooth" });
    const input = row?.querySelector<HTMLInputElement>(".nav-engine-name-input");
    input?.focus();
    input?.select();
  });
}

/* ---------------- 站内内容导航 ---------------- */

interface SiteRowDef {
  key: "posts" | "pages" | "categories" | "tags";
  enabledKey: keyof NavSiteContent;
  titleKey: keyof NavSiteContent;
  maxKey: keyof NavSiteContent;
  label: string;
}

const SITE_ROWS: SiteRowDef[] = [
  {
    key: "posts",
    enabledKey: "postsEnabled",
    titleKey: "postsTitle",
    maxKey: "maxPosts",
    label: "最新文章",
  },
  {
    key: "pages",
    enabledKey: "pagesEnabled",
    titleKey: "pagesTitle",
    maxKey: "maxPages",
    label: "独立页面",
  },
  {
    key: "categories",
    enabledKey: "categoriesEnabled",
    titleKey: "categoriesTitle",
    maxKey: "maxCategories",
    label: "内容分类",
  },
  {
    key: "tags",
    enabledKey: "tagsEnabled",
    titleKey: "tagsTitle",
    maxKey: "maxTags",
    label: "内容标签",
  },
];

const scEnabled = computed({
  get: () => sc.value.enabled,
  set: (v: boolean) => {
    sc.value.enabled = v;
    markDirty();
  },
});

function toggleScRow(def: SiteRowDef, v: boolean) {
  (sc.value[def.enabledKey] as boolean) = v;
  markDirty();
}

function onScTitle(def: SiteRowDef, event: Event) {
  (sc.value[def.titleKey] as string) = (event.target as HTMLInputElement).value;
  markDirty();
}

function onScMax(def: SiteRowDef, event: Event) {
  const input = event.target as HTMLInputElement;
  const parsed = parseSiteCount(input.value);
  (sc.value[def.maxKey] as number) = parsed;
  // 夹到 1~50 后回写，避免输入 0 / 999 时界面与实际值不一致；留空保持空串
  if (input.value.trim() !== "") {
    const clamped = String(Math.max(1, Math.min(MAX_SITE_COUNT, parsed || 1)));
    if (input.value !== clamped) input.value = clamped;
  }
  markDirty();
}

function rowEnabled(def: SiteRowDef): boolean {
  return sc.value[def.enabledKey] !== false;
}
function rowTitle(def: SiteRowDef): string {
  return String(sc.value[def.titleKey] ?? "");
}
function rowMax(def: SiteRowDef): string {
  const n = Number(sc.value[def.maxKey]);
  return Number.isFinite(n) && n > 0 ? String(n) : "";
}

/* ---------------- 数据导出 ---------------- */

const exportingJson = ref(false);
const exportingHtml = ref(false);

async function onExportJson() {
  if (exportingJson.value) return;
  exportingJson.value = true;
  try {
    await exportJson();
    Toast.success("已导出当前已保存的配置 nav-site.json");
  } catch (error) {
    Toast.error(errorMessage(error));
  } finally {
    exportingJson.value = false;
  }
}

async function onExportHtml() {
  if (exportingHtml.value) return;
  exportingHtml.value = true;
  try {
    await exportHtml();
    Toast.success("已按当前已保存的数据生成并下载 index.html");
  } catch (error) {
    Toast.error(errorMessage(error));
  } finally {
    exportingHtml.value = false;
  }
}

// 引擎列表变化（删除/排序）时，若正在编辑的引擎不存在了自动收起编辑区的定位依赖
watch(
  () => engines.value.length,
  (n) => {
    if (n === 0) engineEditing.value = false;
  }
);
</script>

<template>
  <div class="nav-cards">
    <!-- 基本信息 -->
    <VCard title="基本信息">
      <div class="nav-grid">
        <label class="nav-field">
          <span class="nav-label">页面标题</span>
          <input
            class="nav-input"
            type="text"
            :value="settings.title"
            :maxlength="60"
            placeholder="导航"
            aria-label="页面标题"
            @input="onTitleInput"
          />
        </label>
        <label class="nav-field">
          <span class="nav-label">页脚文字</span>
          <input
            class="nav-input"
            type="text"
            :value="settings.footer"
            :maxlength="500"
            placeholder="留空则不显示页脚"
            aria-label="页脚文字"
            @input="onFooterInput"
          />
        </label>
      </div>
      <div class="nav-divider"></div>
      <div class="nav-switch-row">
        <div class="nav-switch-text">
          <span class="nav-switch-title">显示时间与日期</span>
          <span class="nav-hint">在导航页顶部显示当前时间与日期。</span>
        </div>
        <VSwitch
          :model-value="settings.showClock"
          aria-label="显示时间与日期"
          @update:model-value="onShowClock"
        />
      </div>
      <div class="nav-switch-row">
        <div class="nav-switch-text">
          <span class="nav-switch-title">自动获取站点图标（第三方服务 favicon.im）</span>
          <span class="nav-hint">
            开启后，未单独设置图标的站点会按域名向第三方服务 favicon.im 请求图标，访客打开导航页时其 IP
            与所访问的域名会发送给该服务；默认关闭，仅显示首字或你自行设置的图标。
          </span>
        </div>
        <VSwitch
          :model-value="settings.faviconEnabled"
          aria-label="自动获取站点图标"
          @update:model-value="onFaviconEnabled"
        />
      </div>
    </VCard>

    <!-- 网站 Logo -->
    <VCard title="网站 Logo">
      <div class="nav-logo-row">
        <div class="nav-logo-thumb">
          <img :src="logoPreview" alt="Logo 预览" />
        </div>
        <div class="nav-logo-fields">
          <input
            class="nav-input"
            type="text"
            :value="settings.logo"
            placeholder="图片地址（https://…）或上传本地图片，留空使用默认 Logo"
            aria-label="网站 Logo 地址"
            spellcheck="false"
            @input="onLogoInput"
          />
          <div class="nav-logo-actions">
            <label class="nav-file-btn">
              <VButton size="sm" tabindex="-1">
                <template #icon><NavIcon name="upload" /></template>
                上传图片
              </VButton>
              <input
                type="file"
                accept="image/png,image/jpeg,image/webp,image/gif"
                aria-label="上传 Logo 图片"
                @change="onLogoFile"
              />
            </label>
            <VButton size="sm" @click="resetLogo">恢复默认</VButton>
            <span class="nav-hint">{{ logoHint }}</span>
          </div>
        </div>
      </div>
    </VCard>

    <!-- 搜索引擎 -->
    <VCard title="搜索引擎">
      <template #actions>
        <VButton
          size="sm"
          :type="engineEditing ? 'primary' : 'default'"
          @click="toggleEngineEditing"
        >
          {{ engineEditing ? "完成" : "编辑" }}
        </VButton>
      </template>
      <p class="nav-card-desc">
        前台搜索框可切换的搜索引擎；点击下方标签可快速开关，第一个开启的会作为默认引擎。
      </p>
      <div v-if="engines.length" class="nav-chips" role="group" aria-label="搜索引擎开关">
        <button
          v-for="e in engines"
          :key="e.id"
          type="button"
          class="nav-chip"
          :class="{ 'is-on': isEngineOn(e) }"
          :title="isEngineOn(e) ? '已开启，点击关闭' : '未开启，点击开启'"
          :aria-pressed="isEngineOn(e)"
          @click="toggleEngine(e, !isEngineOn(e))"
        >
          <span class="nav-chip-ic"><EngineIcon :engine="e" :favicon-enabled="faviconEnabled" /></span>
          <span>{{ e.name || "未命名" }}</span>
        </button>
      </div>
      <div v-else class="nav-adv-empty">还没有搜索引擎，点右上角「编辑」添加</div>

      <div v-if="engineEditing" ref="engineListEl" class="nav-engine-list">
        <div
          v-for="(e, i) in engines"
          :key="e.id"
          class="nav-engine"
          :class="{ 'is-invalid': !!firstEngineError(engineErrors(e)) }"
          :data-eid="e.id"
        >
          <div class="nav-engine-head">
            <span class="nav-engine-ic"><EngineIcon :engine="e" :favicon-enabled="faviconEnabled" /></span>
            <span class="nav-engine-name">{{ e.name || "未命名" }}</span>
            <span v-if="e.id === firstEnabledId" class="nav-tag nav-tag--def">默认</span>
            <span v-if="!isEngineOn(e)" class="nav-tag nav-tag--off">未开启</span>
            <span class="nav-spacer"></span>
            <button
              type="button"
              class="nav-iconbtn"
              title="上移"
              aria-label="上移"
              :disabled="i === 0"
              @click="moveEngine(i, -1)"
            >
              <NavIcon name="up" />
            </button>
            <button
              type="button"
              class="nav-iconbtn"
              title="下移"
              aria-label="下移"
              :disabled="i === engines.length - 1"
              @click="moveEngine(i, 1)"
            >
              <NavIcon name="down" />
            </button>
            <button
              type="button"
              class="nav-iconbtn is-danger"
              title="删除"
              aria-label="删除"
              @click="removeEngine(e)"
            >
              <NavIcon name="trash" />
            </button>
          </div>
          <div class="nav-engine-fields">
            <label class="nav-engine-field">
              <span>名称</span>
              <input
                class="nav-input nav-engine-name-input"
                :class="{ 'is-invalid': !!engineErrors(e).name }"
                type="text"
                :value="e.name"
                :maxlength="MAX_ENGINE_NAME"
                placeholder="例如：必应"
                aria-label="搜索引擎名称"
                @input="onEngineNameInput(e, $event)"
              />
            </label>
            <label class="nav-engine-field">
              <span>搜索地址</span>
              <input
                class="nav-input"
                :class="{ 'is-invalid': !!engineErrors(e).search }"
                type="text"
                :value="e.search"
                placeholder="https://www.example.com/search?q="
                spellcheck="false"
                title="查询前缀，也可用 %s 作为关键词占位"
                aria-label="搜索地址"
                @input="onEngineSearchInput(e, $event)"
              />
            </label>
            <label class="nav-engine-field">
              <span>主页地址<em>可选</em></span>
              <input
                class="nav-input"
                :class="{ 'is-invalid': !!engineErrors(e).home }"
                type="text"
                :value="e.home"
                placeholder="留空取搜索地址域名"
                spellcheck="false"
                aria-label="主页地址"
                @input="onEngineHomeInput(e, $event)"
              />
            </label>
            <label class="nav-engine-field">
              <span>图标地址<em>可选</em></span>
              <input
                class="nav-input"
                :class="{ 'is-invalid': !!engineErrors(e).icon }"
                type="text"
                :value="e.icon"
                placeholder="留空自动取站点图标"
                spellcheck="false"
                aria-label="图标地址"
                @input="onEngineIconInput(e, $event)"
              />
            </label>
            <p v-if="firstEngineError(engineErrors(e))" class="nav-engine-msg">
              {{ firstEngineError(engineErrors(e)) }}
            </p>
          </div>
        </div>
        <div class="nav-add-line">
          <VButton size="sm" type="primary" @click="addEngine">
            <template #icon><NavIcon name="plus" /></template>
            添加搜索引擎
          </VButton>
          <span class="nav-hint">最多 {{ MAX_ENGINES }} 个；搜索地址可用 %s 作为关键词占位，留空时自动拼接关键词。</span>
        </div>
      </div>
    </VCard>

    <!-- 站内内容导航 -->
    <VCard title="站内内容导航">
      <div class="nav-switch-row">
        <div class="nav-switch-text">
          <span class="nav-switch-title">把本站已发布的文章、页面、分类与标签聚合为导航分组</span>
          <span class="nav-hint">
            只读取本站已发布且公开的内容，显示在前台导航页的「站内导航」模式中：访客可在页面顶部切换「常规导航 / 站内导航」，无需手动维护链接，新增文章或新建分类后刷新导航页即可看到。
          </span>
        </div>
        <VSwitch v-model="scEnabled" aria-label="启用站内内容导航" />
      </div>
      <div class="nav-sc-rows" :class="{ 'is-off': !sc.enabled }">
        <div v-for="row in SITE_ROWS" :key="row.key" class="nav-sc-row">
          <label class="nav-sc-toggle">
            <NavTriCheckbox
              :model-value="rowEnabled(row)"
              :disabled="!sc.enabled"
              :aria-label="`显示「${row.label}」分组`"
              @update:model-value="(v) => toggleScRow(row, v)"
            />
            {{ row.label }}
          </label>
          <label class="nav-sc-cell">
            <span>分组标题</span>
            <input
              class="nav-input"
              type="text"
              :value="rowTitle(row)"
              :maxlength="MAX_SITE_TITLE"
              :disabled="!sc.enabled"
              placeholder="留空使用默认标题"
              :aria-label="`${row.label}分组标题`"
              @input="onScTitle(row, $event)"
            />
          </label>
          <label class="nav-sc-cell">
            <span>最多显示</span>
            <input
              class="nav-input nav-input--num"
              type="number"
              min="1"
              :max="MAX_SITE_COUNT"
              :value="rowMax(row)"
              :disabled="!sc.enabled"
              :aria-label="`${row.label}最多显示条数`"
              @input="onScMax(row, $event)"
            />
          </label>
        </div>
      </div>
    </VCard>

    <!-- 数据 -->
    <VCard title="数据">
      <div class="nav-data-row">
        <VButton size="sm" :loading="exportingJson" @click="onExportJson">
          <template #icon><NavIcon name="download" /></template>
          导出 JSON
        </VButton>
        <VButton size="sm" :loading="exportingHtml" @click="onExportHtml">
          <template #icon><NavIcon name="download" /></template>
          导出 HTML
        </VButton>
      </div>
      <p class="nav-card-desc nav-data-tip">
        数据保存在 Halo 自定义模型 NavConfig 中，保存后自动持久化；导出 HTML 会按当前已保存的数据生成静态页。
      </p>
    </VCard>
  </div>
</template>
