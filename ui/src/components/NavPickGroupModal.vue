<script setup lang="ts">
/**
 * 选择目标分类弹窗（复制 / 移动站点共用）。
 */
import { ref, watch } from "vue";
import { Toast, VButton, VModal } from "@halo-dev/components";
import type { NavGroup } from "@/types/nav";

const props = defineProps<{
  title: string;
  message: string;
  groups: NavGroup[];
  activeGroupId: string;
  defaultId: string;
  okText: string;
}>();

const emit = defineEmits<{
  (e: "close"): void;
  (e: "pick", groupId: string): void;
}>();

const picked = ref(props.defaultId);
watch(
  () => props.defaultId,
  (v) => {
    picked.value = v;
  }
);

function confirm() {
  if (!picked.value) {
    Toast.error("请选择目标分类");
    return;
  }
  emit("pick", picked.value);
}
</script>

<template>
  <VModal :title="title" :width="460" @close="emit('close')">
    <div class="nav-pick-body">
      <p class="nav-pick-msg">{{ message }}</p>
      <div class="nav-pick-list" role="radiogroup" aria-label="目标分类">
        <label
          v-for="g in groups"
          :key="g.id"
          class="nav-pick-opt"
          :class="{ 'is-selected': picked === g.id }"
        >
          <input v-model="picked" type="radio" name="nav-pick-target" :value="g.id" />
          <span class="nav-pick-name">{{ g.name || "未命名" }}</span>
          <span v-if="g.id === activeGroupId" class="nav-tag nav-tag--muted">当前分类</span>
          <span class="nav-pick-count">{{ g.items.length }} 个站点</span>
        </label>
      </div>
    </div>
    <template #footer>
      <div class="nav-modal-footer">
        <VButton size="sm" @click="emit('close')">取消</VButton>
        <VButton size="sm" type="primary" @click="confirm">{{ okText }}</VButton>
      </div>
    </template>
  </VModal>
</template>
