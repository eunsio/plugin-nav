<script setup lang="ts">
/**
 * 预览页：iframe 加载已保存的导航页，并通过 postMessage 把当前编辑中的设置
 * （标题、页脚、Logo、时钟开关、站内内容导航开关、主题）实时同步过去，改完不用保存也能看到效果。
 */
import { onBeforeUnmount, onMounted, ref, watch } from "vue";
import { VButton } from "@halo-dev/components";
import type { NavSpec } from "@/types/nav";
import { CONTEXT_PATH } from "@/api/nav";
import { themeKey } from "@/utils/theme";
import NavIcon from "./NavIcon.vue";

const props = defineProps<{ spec: NavSpec }>();

const frame = ref<HTMLIFrameElement | null>(null);
const nonce = ref(Date.now());

function refresh() {
  nonce.value = Date.now();
  pushTheme();
}

function liveSettings() {
  const s = props.spec.settings;
  return {
    title: s.title,
    footer: s.footer,
    logo: s.logo,
    showClock: s.showClock,
    // 站内内容导航开关：关闭后预览里不显示「常规导航 / 站内导航」切换控件
    showModes: s.siteContent?.enabled !== false,
    // 当前编辑中的主题（含未保存改动），iframe 内按与前台相同的规则写成 CSS 变量
    theme: JSON.parse(JSON.stringify(s.theme ?? null)),
  };
}

function pushTheme() {
  const target = frame.value?.contentWindow;
  if (!target) return;
  // settings 是 Vue 的响应式代理，postMessage 无法结构化克隆，先取出纯对象再发送
  target.postMessage({ type: "nav-theme", settings: liveSettings() }, window.location.origin);
}

function settingsKey() {
  const s = liveSettings();
  return [s.title, s.footer, s.logo, s.showClock, s.showModes, themeKey(s.theme)].join("\u0000");
}

let lastKey = "";

watch(
  () => settingsKey(),
  (key) => {
    if (key === lastKey) return;
    lastKey = key;
    pushTheme();
  }
);

onMounted(() => {
  lastKey = settingsKey();
});

onBeforeUnmount(() => {
  lastKey = "";
});
</script>

<template>
  <div class="nav-preview">
    <div class="nav-preview-bar">
      <VButton size="sm" @click="refresh">
        <template #icon><NavIcon name="refresh" /></template>
        刷新预览
      </VButton>
      <span class="nav-hint">
        预览使用的是已保存的站点数据，改完记得先保存；标题、页脚、Logo、站内内容导航开关与主题修改后会实时同步。
      </span>
    </div>
    <iframe
      ref="frame"
      class="nav-preview-frame"
      :src="`${CONTEXT_PATH}/nav?t=${nonce}`"
      title="导航页预览"
      @load="pushTheme"
    ></iframe>
  </div>
</template>
