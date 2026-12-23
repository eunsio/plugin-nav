<script setup lang="ts">
/**
 * 主题页：自定义导航页外观。
 * 左侧为模板库与参数控件（配色 / 形状与布局 / 背景与字体 / 开关），右侧内嵌实时预览。
 * 所有改动只写入本地 spec.settings.theme 并触发 dirty，沿用底部保存条落库；预览通过 postMessage 同步未保存的主题。
 */
import { computed, onBeforeUnmount, ref, watch } from "vue";
import { Dialog, VAlert, VButton, VCard, VSwitch } from "@halo-dev/components";
import type { NavSpec, NavTheme, NavThemeColors, NavThemePreviewMode } from "@/types/nav";
import {
  DEFAULT_THEME_PRESET,
  THEME_PRESETS,
  contrastWarning,
  defaultTheme,
  matchingPresetId,
  normalizeTheme,
  themeOfPreset,
} from "@/utils/theme";
import { CONTEXT_PATH } from "@/api/nav";
import NavIcon from "./NavIcon.vue";

const props = defineProps<{ spec: NavSpec }>();
const emit = defineEmits<{ (e: "dirty"): void }>();

// 返回 spec 上的真实主题对象（而非归一化副本）：所有 setter 直接改它，才能触发 watch 推送预览并随保存落库。
// 缺省时先物化为默认主题；脏数据在加载与保存时已由 normalizeTheme 归一。
const theme = computed<NavTheme>(() => {
  const s = props.spec.settings;
  if (!s.theme) s.theme = normalizeTheme(null);
  return s.theme;
});

/** 当前主题在视觉上匹配哪套模板（用于高亮模板卡片），都不匹配时为 custom。 */
const activePreset = computed(() => matchingPresetId(theme.value));
const warning = computed(() => contrastWarning(theme.value));
const customLight = computed(() => activePreset.value === "custom");

function markDirty() {
  emit("dirty");
}

/* ---------------- 模板库 ---------------- */

function applyPreset(presetId: string) {
  const p = THEME_PRESETS.find((x) => x.preset === presetId);
  if (!p) return;
  const next = themeOfPreset(p);
  // 保留访客覆盖开关：这是站点策略而非模板外观，套模板时不应被重置
  next.allowVisitorOverride = theme.value.allowVisitorOverride;
  props.spec.settings.theme = next;
  markDirty();
}

/* ---------------- 配色 ---------------- */

type ColorKey = keyof NavThemeColors;
type ModeKey = "light" | "dark";

function onColorInput(mode: ModeKey, key: ColorKey, event: Event) {
  const v = (event.target as HTMLInputElement).value.toLowerCase();
  theme.value[mode][key] = v;
  // 手动改色后不再属于任何模板
  theme.value.preset = "custom";
  markDirty();
}

function onHexInput(mode: ModeKey, key: ColorKey, event: Event) {
  const input = event.target as HTMLInputElement;
  const v = input.value.trim().toLowerCase();
  if (!/^#[0-9a-f]{6}$/.test(v)) {
    input.classList.add("is-invalid");
    return;
  }
  input.classList.remove("is-invalid");
  theme.value[mode][key] = v;
  theme.value.preset = "custom";
  markDirty();
}

function onHexBlur(mode: ModeKey, key: ColorKey, event: Event) {
  const input = event.target as HTMLInputElement;
  input.classList.remove("is-invalid");
  // 输入非法时回显当前生效值
  input.value = theme.value[mode][key];
}

/* ---------------- 形状与布局 ---------------- */

function setRadius(v: NavTheme["radius"]) {
  theme.value.radius = v;
  theme.value.preset = "custom";
  markDirty();
}
function setCard(v: NavTheme["card"]) {
  theme.value.card = v;
  theme.value.preset = "custom";
  markDirty();
}
function setDensity(v: NavTheme["density"]) {
  theme.value.density = v;
  theme.value.preset = "custom";
  markDirty();
}
function setColumns(v: NavTheme["columns"]) {
  theme.value.columns = v;
  theme.value.preset = "custom";
  markDirty();
}
function setMaxWidth(v: NavTheme["maxWidth"]) {
  theme.value.maxWidth = v;
  theme.value.preset = "custom";
  markDirty();
}

/* ---------------- 背景与字体 ---------------- */

function setBackground(v: NavTheme["background"]) {
  theme.value.background = v;
  theme.value.preset = "custom";
  markDirty();
}
function setFont(v: NavTheme["font"]) {
  theme.value.font = v;
  theme.value.preset = "custom";
  markDirty();
}

/* ---------------- 开关 ---------------- */

function setDefaultMode(v: NavTheme["defaultMode"]) {
  theme.value.defaultMode = v;
  theme.value.preset = "custom";
  markDirty();
}
function setMotion(v: boolean) {
  theme.value.motion = v;
  theme.value.preset = "custom";
  markDirty();
}
function setShowSearch(v: boolean) {
  theme.value.showSearch = v;
  theme.value.preset = "custom";
  markDirty();
}
function setAllowOverride(v: boolean) {
  theme.value.allowVisitorOverride = v;
  markDirty();
}

/* ---------------- 恢复默认 ---------------- */

function resetDefault() {
  Dialog.warning({
    title: "恢复默认主题？",
    description: "将把配色、圆角、卡片样式、密度、列数与背景等恢复为默认的「晨雾蓝」；确认后还需点击底部「保存」才会生效。",
    confirmText: "恢复默认",
    cancelText: "取消",
    onConfirm: () => {
      const d = defaultTheme();
      d.allowVisitorOverride = theme.value.allowVisitorOverride;
      props.spec.settings.theme = d;
      markDirty();
    },
  });
}

/* ---------------- 实时预览 ---------------- */

const frame = ref<HTMLIFrameElement | null>(null);
const nonce = ref(Date.now());
const previewMode = ref<NavThemePreviewMode>("system");

function previewSettings() {
  const s = props.spec.settings;
  return {
    title: s.title,
    footer: s.footer,
    logo: s.logo,
    showClock: s.showClock,
    showModes: s.siteContent?.enabled !== false,
    theme: JSON.parse(JSON.stringify(normalizeTheme(s.theme))),
  };
}

function pushTheme() {
  const target = frame.value?.contentWindow;
  if (!target) return;
  const settings = previewSettings();
  target.postMessage({ type: "nav-theme", settings }, window.location.origin);
  if (previewMode.value === "light" || previewMode.value === "dark") {
    target.postMessage({ type: "nav-theme", settings, previewMode: previewMode.value }, window.location.origin);
  }
}

function refresh() {
  nonce.value = Date.now();
}

function setPreviewMode(mode: NavThemePreviewMode) {
  previewMode.value = mode;
  pushTheme();
}

let debounce: number | undefined;
function schedulePush() {
  window.clearTimeout(debounce);
  debounce = window.setTimeout(pushTheme, 120);
}

// 主题、标题、页脚、Logo、时钟、模式开关任一变化都推送到预览 iframe
watch(
  () => {
    const s = props.spec.settings;
    return [
      JSON.stringify(normalizeTheme(s.theme)),
      s.title,
      s.footer,
      s.logo,
      s.showClock,
      s.siteContent?.enabled,
    ].join("\u0000");
  },
  schedulePush
);

function onFrameLoad() {
  pushTheme();
  schedulePush();
  // iframe 内脚本在 load 之后还有一段初始化，补推一次确保主题生效
  window.setTimeout(pushTheme, 200);
}

onBeforeUnmount(() => {
  window.clearTimeout(debounce);
});
</script>

<template>
  <div class="nav-theme">
    <div class="nav-theme-fields">
      <!-- 模板库 -->
      <VCard title="主题模板">
        <p class="nav-card-desc">选一套模板即可整体切换配色、形状与布局，套用后仍可在下方逐项微调。</p>
        <div class="nav-theme-presets" role="radiogroup" aria-label="主题模板">
          <button
            v-for="p in THEME_PRESETS"
            :key="p.preset"
            type="button"
            class="nav-theme-preset"
            :class="{ 'is-on': activePreset === p.preset }"
            role="radio"
            :aria-checked="activePreset === p.preset"
            :title="p.desc"
            @click="applyPreset(p.preset)"
          >
            <span class="nav-theme-thumb" :style="{ background: `linear-gradient(160deg, ${p.light.bgTop}, ${p.light.bgBottom})` }">
              <span class="nav-theme-thumb-bar" :style="{ background: p.light.accent }"></span>
              <span class="nav-theme-thumb-cards">
                <i v-for="n in 4" :key="n" :style="{ background: p.card === 'solid' ? p.light.accent : p.light.bgTop, borderColor: p.light.accent }"></i>
              </span>
            </span>
            <span class="nav-theme-preset-name">{{ p.name }}</span>
            <span class="nav-theme-preset-desc">{{ p.desc }}</span>
          </button>
        </div>
        <div class="nav-theme-customrow">
          <span class="nav-hint">
            <template v-if="customLight">当前为自定义主题（与任何模板都不完全一致）。</template>
            <template v-else>当前匹配模板「{{ THEME_PRESETS.find((p) => p.preset === activePreset)?.name }}」，改任意一项会变为自定义。</template>
          </span>
          <VButton size="sm" @click="resetDefault">
            <template #icon><NavIcon name="refresh" /></template>
            恢复默认主题
          </VButton>
        </div>
      </VCard>

      <!-- 配色 -->
      <VCard title="配色">
        <p class="nav-card-desc">浅色与深色模式各配一组颜色；主色用于按钮、链接、图标与选中态，背景为页面渐变的起始与结束色。</p>
        <div class="nav-theme-colorgroup">
          <span class="nav-theme-grp">浅色模式</span>
          <div class="nav-theme-colorlist">
            <label v-for="c in [{ key: 'accent', label: '主色' }, { key: 'bgTop', label: '背景上' }, { key: 'bgBottom', label: '背景下' }]" :key="c.key" class="nav-theme-color">
              <span class="nav-theme-color-label">{{ c.label }}</span>
              <span class="nav-theme-color-ctl">
                <input
                  class="nav-theme-swatch"
                  type="color"
                  :value="theme.light[c.key as ColorKey]"
                  :aria-label="`浅色${c.label}`"
                  @input="onColorInput('light', c.key as ColorKey, $event)"
                />
                <input
                  class="nav-theme-hex"
                  type="text"
                  :value="theme.light[c.key as ColorKey]"
                  maxlength="7"
                  spellcheck="false"
                  :aria-label="`浅色${c.label}十六进制`"
                  @change="onHexInput('light', c.key as ColorKey, $event)"
                  @blur="onHexBlur('light', c.key as ColorKey, $event)"
                />
              </span>
            </label>
          </div>
        </div>
        <div class="nav-theme-colorgroup">
          <span class="nav-theme-grp">深色模式</span>
          <div class="nav-theme-colorlist">
            <label v-for="c in [{ key: 'accent', label: '主色' }, { key: 'bgTop', label: '背景上' }, { key: 'bgBottom', label: '背景下' }]" :key="c.key" class="nav-theme-color">
              <span class="nav-theme-color-label">{{ c.label }}</span>
              <span class="nav-theme-color-ctl">
                <input
                  class="nav-theme-swatch"
                  type="color"
                  :value="theme.dark[c.key as ColorKey]"
                  :aria-label="`深色${c.label}`"
                  @input="onColorInput('dark', c.key as ColorKey, $event)"
                />
                <input
                  class="nav-theme-hex"
                  type="text"
                  :value="theme.dark[c.key as ColorKey]"
                  maxlength="7"
                  spellcheck="false"
                  :aria-label="`深色${c.label}十六进制`"
                  @change="onHexInput('dark', c.key as ColorKey, $event)"
                  @blur="onHexBlur('dark', c.key as ColorKey, $event)"
                />
              </span>
            </label>
          </div>
        </div>
        <VAlert v-if="warning" type="warning" :description="warning" :closable="false" class="nav-theme-warn" />
      </VCard>

      <!-- 形状与布局 -->
      <VCard title="形状与布局">
        <div class="nav-theme-row">
          <span class="nav-theme-rowtitle">圆角</span>
          <div class="nav-theme-seg" role="group" aria-label="圆角">
            <button
              v-for="r in [{ id: 'none', label: '直角' }, { id: 'sm', label: '小' }, { id: 'md', label: '标准' }, { id: 'lg', label: '大' }]"
              :key="r.id"
              type="button"
              class="nav-theme-segbtn"
              :class="{ 'is-on': theme.radius === r.id }"
              :aria-pressed="theme.radius === r.id"
              @click="setRadius(r.id as NavTheme['radius'])"
            >
              {{ r.label }}
            </button>
          </div>
        </div>
        <div class="nav-theme-row">
          <span class="nav-theme-rowtitle">卡片样式</span>
          <div class="nav-theme-seg" role="group" aria-label="卡片样式">
            <button
              v-for="c in [{ id: 'soft', label: '柔和' }, { id: 'outline', label: '描边' }, { id: 'solid', label: '实底' }, { id: 'ghost', label: '无底' }]"
              :key="c.id"
              type="button"
              class="nav-theme-segbtn"
              :class="{ 'is-on': theme.card === c.id }"
              :aria-pressed="theme.card === c.id"
              @click="setCard(c.id as NavTheme['card'])"
            >
              {{ c.label }}
            </button>
          </div>
        </div>
        <div class="nav-theme-row">
          <span class="nav-theme-rowtitle">密度</span>
          <div class="nav-theme-seg" role="group" aria-label="密度">
            <button
              v-for="d in [{ id: 'compact', label: '紧凑' }, { id: 'normal', label: '标准' }, { id: 'cozy', label: '宽松' }]"
              :key="d.id"
              type="button"
              class="nav-theme-segbtn"
              :class="{ 'is-on': theme.density === d.id }"
              :aria-pressed="theme.density === d.id"
              @click="setDensity(d.id as NavTheme['density'])"
            >
              {{ d.label }}
            </button>
          </div>
        </div>
        <div class="nav-theme-row">
          <span class="nav-theme-rowtitle">宽屏列数</span>
          <div class="nav-theme-seg" role="group" aria-label="宽屏列数">
            <button
              v-for="c in [{ id: 0, label: '自动' }, { id: 4, label: '4 列' }, { id: 5, label: '5 列' }, { id: 6, label: '6 列' }]"
              :key="c.id"
              type="button"
              class="nav-theme-segbtn"
              :class="{ 'is-on': theme.columns === c.id }"
              :aria-pressed="theme.columns === c.id"
              @click="setColumns(c.id as NavTheme['columns'])"
            >
              {{ c.label }}
            </button>
          </div>
        </div>
        <div class="nav-theme-row">
          <span class="nav-theme-rowtitle">最大宽度</span>
          <div class="nav-theme-seg" role="group" aria-label="最大宽度">
            <button
              v-for="w in [{ id: 960, label: '窄 960' }, { id: 1120, label: '标准 1120' }, { id: 1280, label: '宽 1280' }, { id: 1440, label: '超宽 1440' }]"
              :key="w.id"
              type="button"
              class="nav-theme-segbtn"
              :class="{ 'is-on': theme.maxWidth === w.id }"
              :aria-pressed="theme.maxWidth === w.id"
              @click="setMaxWidth(w.id as NavTheme['maxWidth'])"
            >
              {{ w.label }}
            </button>
          </div>
        </div>
        <p class="nav-hint">列数只在宽屏生效，窄屏仍按屏幕宽度自动降列（4/3/2 列）。</p>
      </VCard>

      <!-- 背景与字体 -->
      <VCard title="背景与字体">
        <div class="nav-theme-row">
          <span class="nav-theme-rowtitle">背景</span>
          <div class="nav-theme-seg" role="group" aria-label="背景">
            <button
              v-for="b in [{ id: 'gradient', label: '渐变' }, { id: 'plain', label: '纯色' }, { id: 'grid', label: '网格' }, { id: 'dots', label: '点阵' }]"
              :key="b.id"
              type="button"
              class="nav-theme-segbtn"
              :class="{ 'is-on': theme.background === b.id }"
              :aria-pressed="theme.background === b.id"
              @click="setBackground(b.id as NavTheme['background'])"
            >
              {{ b.label }}
            </button>
          </div>
        </div>
        <div class="nav-theme-row">
          <span class="nav-theme-rowtitle">字体</span>
          <div class="nav-theme-seg" role="group" aria-label="字体">
            <button
              v-for="f in [{ id: 'system', label: '默认' }, { id: 'serif', label: '衬线' }, { id: 'round', label: '圆体' }, { id: 'mono', label: '等宽' }]"
              :key="f.id"
              type="button"
              class="nav-theme-segbtn"
              :class="{ 'is-on': theme.font === f.id }"
              :aria-pressed="theme.font === f.id"
              @click="setFont(f.id as NavTheme['font'])"
            >
              {{ f.label }}
            </button>
          </div>
        </div>
        <p class="nav-hint">字体只使用系统自带字体栈，不加载外部字体文件。</p>
      </VCard>

      <!-- 开关 -->
      <VCard title="模式与开关">
        <div class="nav-theme-row">
          <span class="nav-theme-rowtitle">默认深浅</span>
          <div class="nav-theme-seg" role="group" aria-label="默认深浅模式">
            <button
              v-for="m in [{ id: 'system', label: '跟随系统' }, { id: 'light', label: '浅色' }, { id: 'dark', label: '深色' }]"
              :key="m.id"
              type="button"
              class="nav-theme-segbtn"
              :class="{ 'is-on': theme.defaultMode === m.id }"
              :aria-pressed="theme.defaultMode === m.id"
              @click="setDefaultMode(m.id as NavTheme['defaultMode'])"
            >
              {{ m.label }}
            </button>
          </div>
        </div>
        <p class="nav-hint nav-theme-rowhint">访客首次打开时的深浅模式；访客仍可用右上角按钮手动切换。</p>
        <div class="nav-switch-row">
          <div class="nav-switch-text">
            <span class="nav-switch-title">启用动效</span>
            <span class="nav-hint">关闭后卡片 hover 位移、淡入与过渡动画全部停用；系统开启「减少动态效果」时同样会停用。</span>
          </div>
          <VSwitch :model-value="theme.motion" aria-label="启用动效" @update:model-value="setMotion" />
        </div>
        <div class="nav-switch-row">
          <div class="nav-switch-text">
            <span class="nav-switch-title">显示搜索框</span>
            <span class="nav-hint">关闭后导航页不显示顶部搜索栏（搜索引擎配置仍会保留）。</span>
          </div>
          <VSwitch :model-value="theme.showSearch" aria-label="显示搜索框" @update:model-value="setShowSearch" />
        </div>
        <div class="nav-switch-row">
          <div class="nav-switch-text">
            <span class="nav-switch-title">允许访客在本机覆盖配色</span>
            <span class="nav-hint">
              开启时访客可用右上角调色板选择预设或自定义配色（只存在访客本机浏览器，不影响其他设备）；关闭后调色板入口隐藏，访客已保存的本机配色会被忽略但不会删除，重新开启后原样恢复。
            </span>
          </div>
          <VSwitch :model-value="theme.allowVisitorOverride" aria-label="允许访客在本机覆盖配色" @update:model-value="setAllowOverride" />
        </div>
      </VCard>
    </div>

    <!-- 实时预览 -->
    <div class="nav-theme-preview">
      <VCard title="实时预览" :body-class="['nav-theme-preview-body']">
        <template #actions>
          <div class="nav-theme-previewctl">
            <div class="nav-theme-seg nav-theme-seg--sm" role="group" aria-label="预览深浅模式">
              <button
                v-for="m in [{ id: 'system', label: '跟随系统' }, { id: 'light', label: '浅色' }, { id: 'dark', label: '深色' }]"
                :key="m.id"
                type="button"
                class="nav-theme-segbtn"
                :class="{ 'is-on': previewMode === m.id }"
                :aria-pressed="previewMode === m.id"
                @click="setPreviewMode(m.id as NavThemePreviewMode)"
              >
                {{ m.label }}
              </button>
            </div>
            <VButton size="sm" @click="refresh">
              <template #icon><NavIcon name="refresh" /></template>
              刷新预览
            </VButton>
          </div>
        </template>
        <p class="nav-hint nav-theme-preview-tip">
          预览实时反映当前编辑（含未保存）的标题、页脚、Logo、时钟、模式开关与主题；预览里的站点数据来自已保存的配置。
        </p>
        <iframe
          ref="frame"
          class="nav-theme-frame"
          :src="`${CONTEXT_PATH}/nav?t=${nonce}`"
          title="主题实时预览"
          @load="onFrameLoad"
        ></iframe>
      </VCard>
    </div>
  </div>
</template>
