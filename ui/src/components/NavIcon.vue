<script setup lang="ts">
/**
 * 插件自带的线性图标集：统一 24 视窗、currentColor 描边，尺寸随 parent 字号或 CSS 控制。
 * 不依赖宿主图标命名，避免不同 Halo 版本图标集合变化。
 */
import type { NavIconName } from "@/types/icons";

defineProps<{ name: NavIconName }>();

const STROKE: Record<string, string[]> = {
  up: ["m6 14 6-6 6 6"],
  down: ["m6 10 6 6 6-6"],
  trash: [
    "M4 7h16M9.5 7V4.8h5V7M6.5 7l.8 12.2h9.4L17.5 7M10 11v4.6M14 11v4.6",
  ],
  tune: ["M4 6h6M15 6h5M4 12h11M4 18h3M12 18h8"],
  plus: ["M12 5v14M5 12h14"],
  folderPlus: [
    "M3.5 7.5A2 2 0 0 1 5.5 5.5h3.2l2 2.2h7.8a2 2 0 0 1 2 2v7.8a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2Z",
    "M12 11v5m-2.5-2.5h5",
  ],
  edit: ["M4 20h4l10.5-10.5a2.1 2.1 0 0 0-3-3L5 17v3Z", "m13.5 7.5 3 3"],
  check: ["m5 12.5 4.5 4.5L19 7"],
  copy: [
    "M9 9h11v11H9z",
    "M15 9V6.2A2.2 2.2 0 0 0 12.8 4H6.2A2.2 2.2 0 0 0 4 6.2v6.6A2.2 2.2 0 0 0 6.2 15H9",
  ],
  move: [
    "M3.5 7.5A2 2 0 0 1 5.5 5.5h3.2l2 2.2h7.8a2 2 0 0 1 2 2v7.8a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2Z",
    "M9.5 13.5h5m0 0-2-2m2 2-2 2",
  ],
  upload: ["M12 16V5m0 0L8 9m4-4 4 4M5 19h14"],
  download: ["M12 4v11m0 0-4-4m4 4 4-4M5 19h14"],
  external: [
    "M14 4h6v6",
    "M20 4l-9 9",
    "M18 13v6a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h6",
  ],
  refresh: [
    "M20 11a8 8 0 0 0-14.5-4.5L4 8",
    "M4 4v4h4",
    "M4 13a8 8 0 0 0 14.5 4.5L20 16",
    "M20 20v-4h-4",
  ],
  save: [
    "M5 4h11l3 3v13H5z",
    "M8 4v5h7V4",
    "M8 20v-6h8v6",
  ],
  close: ["M6 6l12 12M18 6 6 18"],
  alert: ["M12 7v6.5M12 17h.01"],
  info: ["M12 11v6M12 7.5h.01"],
  image: [
    "M4 5h16v14H4z",
    "m4 15 4.5-4.5 3.5 3.5 2.5-2.5L20 17",
    "M9 9.5h.01",
  ],
  database: [
    "M12 4c4.4 0 8 1.3 8 3s-3.6 3-8 3-8-1.3-8-3 3.6-3 8-3Z",
    "M4 7v5c0 1.7 3.6 3 8 3s8-1.3 8-3V7",
    "M4 12v5c0 1.7 3.6 3 8 3s8-1.3 8-3v-5",
  ],
  // 四角星闪烁：AI 创作标识
  sparkles: [
    "M11 4.2 12.7 8.3 16.8 10 12.7 11.7 11 15.8 9.3 11.7 5.2 10 9.3 8.3Z",
    "M18 14.6l.9 2 2 .9-2 .9-.9 2-.9-2-2-.9 2-.9Z",
  ],
  stop: ["M7.5 7.5h9v9h-9z"],
};

const CIRCLES: Record<string, Array<[number, number, number]>> = {
  tune: [
    [12.5, 6, 2.2],
    [17.5, 12, 2.2],
    [9.5, 18, 2.2],
  ],
  alert: [[12, 12, 9]],
  info: [[12, 12, 9]],
};

const ICONS: Record<string, true> = {
  grip: true,
  up: true,
  down: true,
  trash: true,
  tune: true,
  plus: true,
  folderPlus: true,
  edit: true,
  check: true,
  copy: true,
  move: true,
  upload: true,
  download: true,
  external: true,
  refresh: true,
  save: true,
  close: true,
  alert: true,
  info: true,
  image: true,
  database: true,
  sparkles: true,
  stop: true,
};
</script>

<template>
  <svg
    class="nav-icon"
    viewBox="0 0 24 24"
    :width="16"
    :height="16"
    aria-hidden="true"
  >
    <template v-if="name === 'grip'">
      <g fill="currentColor">
        <circle cx="9" cy="6" r="1.7" />
        <circle cx="15" cy="6" r="1.7" />
        <circle cx="9" cy="12" r="1.7" />
        <circle cx="15" cy="12" r="1.7" />
        <circle cx="9" cy="18" r="1.7" />
        <circle cx="15" cy="18" r="1.7" />
      </g>
    </template>
    <template v-else>
      <g
        fill="none"
        stroke="currentColor"
        stroke-width="1.8"
        stroke-linecap="round"
        stroke-linejoin="round"
      >
        <path v-for="(d, i) in STROKE[name] || []" :key="i" :d="d" />
        <circle
          v-for="(c, i) in CIRCLES[name] || []"
          :key="`c-${i}`"
          :cx="c[0]"
          :cy="c[1]"
          :r="c[2]"
        />
      </g>
    </template>
  </svg>
</template>

<style scoped>
.nav-icon {
  display: inline-block;
  width: 1em;
  height: 1em;
  flex: none;
  vertical-align: -0.125em;
}
</style>
