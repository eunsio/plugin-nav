<script setup lang="ts">
/**
 * 站点徽标：优先显示图标，图标加载失败或未设置时显示首字。
 * 先显示首字，图标真正加载成功后再淡入，避免空白或破图；修改域名时等停手 500ms 再取 favicon。
 */
import { computed, onBeforeUnmount, ref, watch } from "vue";
import type { NavItem } from "@/types/nav";
import { FAVICON_SERVICE, badgeColors, iconSrcOf, letterOf } from "@/utils/nav";

const props = withDefaults(
  defineProps<{
    item: Pick<NavItem, "name" | "icon" | "iconHost" | "initial" | "tint" | "letterColor">;
    faviconEnabled?: boolean;
    size?: "sm" | "md" | "lg";
  }>(),
  { faviconEnabled: false, size: "md" }
);

const src = computed(() => iconSrcOf(props.item, props.faviconEnabled));
const letter = computed(() => letterOf(props.item));
const colors = computed(() => badgeColors(props.item));

const loadedSrc = ref("");
let timer: ReturnType<typeof setTimeout> | null = null;
let probe: HTMLImageElement | null = null;
let token = 0;

function loadIcon(target: string) {
  const current = ++token;
  if (probe) {
    probe.onload = null;
    probe.onerror = null;
    probe = null;
  }
  if (!target) {
    loadedSrc.value = "";
    return;
  }
  const img = new Image();
  probe = img;
  img.onload = () => {
    if (current !== token) return;
    loadedSrc.value = target;
  };
  img.onerror = () => {
    if (current !== token) return;
    loadedSrc.value = "";
  };
  img.src = target;
}

watch(
  src,
  (next) => {
    clearTimer();
    // 按域名取 favicon 时，域名输入会每敲一个字都触发：统一等停手 500ms 再请求。
    if (next && next.startsWith(FAVICON_SERVICE)) {
      timer = setTimeout(() => loadIcon(next), 500);
    } else {
      loadIcon(next);
    }
  },
  { immediate: true }
);

function clearTimer() {
  if (timer) {
    clearTimeout(timer);
    timer = null;
  }
}

onBeforeUnmount(() => {
  clearTimer();
  token += 1;
  if (probe) {
    probe.onload = null;
    probe.onerror = null;
    probe = null;
  }
});
</script>

<template>
  <span
    class="nav-badge"
    :class="[`nav-badge--${size}`, { 'is-tinted': !!colors.tint, 'is-loaded': !!loadedSrc }]"
    :style="{
      background: colors.tint || undefined,
      color: colors.letterColor || undefined,
      borderColor: colors.tint ? 'transparent' : undefined,
    }"
    aria-hidden="true"
  >
    <span class="nav-badge-letter">{{ letter }}</span>
    <img v-if="loadedSrc" class="nav-badge-img" :src="loadedSrc" alt="" />
  </span>
</template>

<style scoped>
.nav-badge {
  position: relative;
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  overflow: hidden;
  border: 1px solid var(--nav-border);
  border-radius: var(--nav-radius);
  background: var(--nav-bg-soft);
  color: #4d5663;
  line-height: 1;
}

.nav-badge--sm {
  width: 24px;
  height: 24px;
  font-size: 11px;
}

.nav-badge--md {
  width: 32px;
  height: 32px;
  font-size: 14px;
}

.nav-badge--lg {
  width: 44px;
  height: 44px;
  font-size: 18px;
}

.nav-badge-letter {
  font-weight: 600;
  transition: opacity 0.15s ease;
}

.nav-badge-img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  padding: 4px;
  box-sizing: border-box;
  object-fit: contain;
  background: #fff;
  opacity: 0;
  transition: opacity 0.2s ease;
}

.nav-badge.is-loaded .nav-badge-img {
  opacity: 1;
}

.nav-badge.is-loaded .nav-badge-letter {
  opacity: 0;
}
</style>
