<script setup lang="ts">
/**
 * 侧边栏菜单图标：云朵 + 纸飞机，与插件 Logo（src/main/resources/logo.png）同一造型。
 * 用内联 SVG 而不是外链图片，尺寸随字号缩放并自动继承 Console 的 currentColor。
 */
withDefaults(defineProps<{ size?: string | number }>(), { size: '1.2em' })
</script>

<template>
  <svg
    :width="size"
    :height="size"
    viewBox="0 0 64 64"
    fill="none"
    xmlns="http://www.w3.org/2000/svg"
    aria-hidden="true"
  >
    <!-- 云朵轮廓 -->
    <path
      d="M17.5 50.5h29.2a11.3 11.3 0 0 0 1.9-22.44A15.2 15.2 0 0 0 19.3 31.9a9.5 9.5 0 0 0-1.8 18.6Z"
      fill="none"
      stroke="currentColor"
      stroke-width="4.6"
      stroke-linecap="round"
      stroke-linejoin="round"
    />
    <!-- 纸飞机 -->
    <path
      d="M39.6 22.2 23.4 31.6l7.3 1.9 2 7.3 6.9-18.6Z"
      fill="currentColor"
    />
    <path d="M39.6 22.2 32.7 40.8l-2-7.3-7.3-1.9" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linejoin="round" />
  </svg>
</template>
