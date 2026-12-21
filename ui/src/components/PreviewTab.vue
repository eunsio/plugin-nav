<script setup lang="ts">
/**
 * 预览页：iframe 加载已保存的导航页，并通过 postMessage 把当前编辑中的品牌设置
 * （标题、页脚、Logo）实时同步过去，改完不用保存也能看到效果。
 */
import { onBeforeUnmount, onMounted, ref, watch } from "vue";
import { VButton } from "@halo-dev/components";
import type { NavSpec } from "@/types/nav";
import { CONTEXT_PATH } from "@/api/nav";
import NavIcon from "./NavIcon.vue";

const props = defineProps<{ spec: NavSpec }>();

const frame = ref<HTMLIFrameElement | null>(null);
const nonce = ref(Date.now());

function refresh() {
  nonce.value = Date.now();
  pushTheme();
}

function pushTheme() {
  const target = frame.value?.contentWindow;
  if (!target) return;
  // settings 是 Vue 的响应式代理，postMessage 无法结构化克隆，必须先取出纯对象；
  // 只发送前台预览真正用到的四个字段，避免把整份引擎/站内内容配置也发过去。
  const s = props.spec.settings;
  target.postMessage(
    { type: "nav-theme", settings: { title: s.title, footer: s.footer, logo: s.logo, showClock: s.showClock } },
    window.location.origin
  );
}

let lastKey = "";

watch(
  () => [props.spec.settings.title, props.spec.settings.footer, props.spec.settings.logo, props.spec.settings.showClock].join("\u0000"),
  (key) => {
    if (key === lastKey) return;
    lastKey = key;
    pushTheme();
  }
);

onMounted(() => {
  const s = props.spec.settings;
  lastKey = [s.title, s.footer, s.logo, s.showClock].join("\u0000");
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
        预览使用的是已保存的数据，改完记得先保存；标题、页脚与 Logo 修改后会实时同步。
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
