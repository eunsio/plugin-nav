<script setup lang="ts">
/**
 * 搜索引擎小图标：有图标地址（或开启自动获取图标）时显示图片，加载失败或为空时回退为「⌕」。
 */
import { computed, ref, watch } from "vue";
import type { NavEngine } from "@/types/nav";
import { engineFavicon } from "@/utils/nav";

const props = withDefaults(
  defineProps<{
    engine: Pick<NavEngine, "icon" | "home" | "search">;
    faviconEnabled?: boolean;
  }>(),
  { faviconEnabled: false }
);

const failed = ref(false);
const src = computed(() => engineFavicon(props.engine, props.faviconEnabled));

watch(src, () => {
  failed.value = false;
});
</script>

<template>
  <img
    v-if="src && !failed"
    class="nav-engine-img"
    :src="src"
    alt=""
    @error="failed = true"
  />
  <span v-else class="nav-engine-glyph" aria-hidden="true">⌕</span>
</template>
