<script setup lang="ts">
/**
 * 原生复选框封装：支持半选态（indeterminate 是 DOM 属性，不能靠 attribute 设置）。
 * 外观交给宿主的全局 input[type=checkbox] 样式，这里只补尺寸。
 */
import { ref, watch } from "vue";

const props = withDefaults(
  defineProps<{
    modelValue: boolean;
    indeterminate?: boolean;
    disabled?: boolean;
    ariaLabel?: string;
  }>(),
  { indeterminate: false, disabled: false }
);

const emit = defineEmits<{ (e: "update:modelValue", value: boolean): void }>();

const el = ref<HTMLInputElement | null>(null);

watch(
  [() => props.indeterminate, el],
  ([ind, node]) => {
    if (node) node.indeterminate = !!ind;
  },
  { immediate: true, flush: "post" }
);

function onChange(event: Event) {
  emit("update:modelValue", (event.target as HTMLInputElement).checked);
}
</script>

<template>
  <input
    ref="el"
    class="nav-checkbox"
    type="checkbox"
    :checked="modelValue"
    :disabled="disabled"
    :aria-label="ariaLabel"
    @change="onChange"
  />
</template>

<style scoped>
.nav-checkbox {
  width: 15px;
  height: 15px;
  margin: 0;
  flex: none;
  cursor: pointer;
}
</style>
