<script setup lang="ts">
/**
 * 网址导航后台（Halo Console 原生页面）：
 * 顶部 VPageHeader + 标签页（站点 / 配置 / 主题 / 预览 / AI 创作）+ 底部常驻保存条。
 * 所有修改先落在本地 spec 上，点「保存」或按 Ctrl/Cmd+S 才写入后端；离开页面前会提示未保存修改。
 */
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
import { onBeforeRouteLeave } from "vue-router";
import {
  Dialog,
  Toast,
  VAlert,
  VButton,
  VLoading,
  VPageHeader,
  VTabItem,
  VTabs,
} from "@halo-dev/components";
import type { NavSpec } from "@/types/nav";
import { formatTime, normalizeSpec, syncSpecInPlace, validateSpec } from "@/utils/nav";
import {
  CONTEXT_PATH,
  conflictStateOf,
  errorMessage,
  fetchState,
  saveState,
} from "@/api/nav";
import NavIcon from "@/components/NavIcon.vue";
import NavMenuIcon from "./NavMenuIcon.vue";
import { resetAiSession } from "@/stores/ai";
import { resetThemeAiSession } from "@/stores/themeAi";
import SitesTab from "@/components/SitesTab.vue";
import SettingsTab from "@/components/SettingsTab.vue";
import ThemeTab from "@/components/ThemeTab.vue";
import PreviewTab from "@/components/PreviewTab.vue";
import AiTab from "@/components/AiTab.vue";

const spec = ref<NavSpec | null>(null);
const loading = ref(true);
const loadError = ref("");
/** 每次加载递增，忽略更早发出的慢响应。 */
let loadToken = 0;

const dirty = ref(false);
const saving = ref(false);
const activeTab = ref("sites");
/** 全量替换配置（放弃修改 / 409 重新加载）后递增，强制重建标签页内容以丢弃旧的编辑状态。 */
const rekey = ref(0);

const groupCount = computed(() => spec.value?.groups.length ?? 0);
const itemCount = computed(
  () => spec.value?.groups.reduce((sum, g) => sum + g.items.length, 0) ?? 0
);
const updatedText = computed(() => formatTime(spec.value?.updatedAt ?? ""));

function markDirty() {
  dirty.value = true;
}

async function load() {
  const token = ++loadToken;
  loading.value = true;
  loadError.value = "";
  try {
    const next = await fetchState();
    if (token !== loadToken) return;
    spec.value = next;
    dirty.value = false;
  } catch (error) {
    if (token !== loadToken) return;
    loadError.value = errorMessage(error);
    Toast.error(loadError.value);
  } finally {
    if (token === loadToken) loading.value = false;
  }
}

onMounted(load);

/* ---------------- 保存 ---------------- */

async function save() {
  const current = spec.value;
  if (!current || saving.value) return;
  const invalid = validateSpec(current);
  if (invalid) {
    Toast.error(invalid);
    return;
  }
  saving.value = true;
  try {
    const res = await saveState(current);
    // 尽量保留当前对象与列表引用（展开/选中状态不丢），只同步后端规范化后的字段
    syncSpecInPlace(current, res.state);
    dirty.value = false;
    Toast.success("已保存");
  } catch (error) {
    const conflict = conflictStateOf(error);
    if (conflict) {
      Dialog.warning({
        title: "配置已更新",
        description: `${errorMessage(error)}，是否重新加载最新配置？`,
        confirmText: "重新加载",
        cancelText: "取消",
        onConfirm: () => {
          // 用后端最新配置整体替换；替换后强制刷新列表
          spec.value = normalizeSpec(conflict);
          dirty.value = false;
          rekey.value += 1;
          resetAiSession();
          resetThemeAiSession();
          Toast.success("已加载最新配置");
        },
      });
    } else {
      Toast.error(errorMessage(error));
    }
  } finally {
    saving.value = false;
  }
}

function discardChanges() {
  spec.value = null;
  rekey.value += 1;
  resetAiSession();
  resetThemeAiSession();
  void load();
}

function openPublicPage() {
  window.open(`${CONTEXT_PATH}/nav`, "_blank", "noopener");
}

/* ---------------- 快捷键与离开守卫 ---------------- */

function onKeydown(event: KeyboardEvent) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "s") {
    event.preventDefault();
    if (spec.value) void save();
  }
}

function onBeforeUnload(event: BeforeUnloadEvent) {
  if (!dirty.value) return;
  event.preventDefault();
  event.returnValue = "";
}

onMounted(() => {
  window.addEventListener("keydown", onKeydown);
  window.addEventListener("beforeunload", onBeforeUnload);
});

onBeforeUnmount(() => {
  window.removeEventListener("keydown", onKeydown);
  window.removeEventListener("beforeunload", onBeforeUnload);
});

let leaveConfirmed = false;

onBeforeRouteLeave((_to, _from, next) => {
  if (leaveConfirmed || !dirty.value) {
    next();
    return;
  }
  Dialog.warning({
    title: "放弃未保存的修改？",
    description: "当前页面的修改尚未保存，离开页面后这些改动会丢失。",
    confirmType: "danger",
    confirmText: "离开页面",
    cancelText: "留在本页",
    onConfirm: () => {
      leaveConfirmed = true;
      next();
    },
    onCancel: () => {
      next(false);
    },
  });
});
</script>

<template>
  <VPageHeader title="网址导航">
    <template #icon>
      <NavMenuIcon :size="20" />
    </template>
    <template #actions>
      <VButton size="sm" @click="openPublicPage">
        <template #icon><NavIcon name="external" /></template>
        打开导航页
      </VButton>
    </template>
  </VPageHeader>

  <div class="nav-page">
    <VAlert
      v-if="loadError && !spec"
      type="error"
      title="读取导航配置失败"
      :description="loadError"
      :closable="false"
    >
      <template #actions>
        <VButton size="sm" @click="load">重试</VButton>
      </template>
    </VAlert>

    <div v-else-if="loading && !spec" class="nav-loading">
      <VLoading />
    </div>

    <template v-else-if="spec">
      <VTabs :active-id="activeTab" type="outline" @update:active-id="(v) => (activeTab = String(v))">
        <VTabItem id="sites" :label="`站点 ${itemCount}`">
          <SitesTab :key="`sites-${rekey}`" :spec="spec" @dirty="markDirty" />
        </VTabItem>
        <VTabItem id="config" label="配置">
          <SettingsTab :key="`config-${rekey}`" :spec="spec" @dirty="markDirty" />
        </VTabItem>
        <VTabItem id="theme" label="主题">
          <ThemeTab :key="`theme-${rekey}`" :spec="spec" @dirty="markDirty" />
        </VTabItem>
        <VTabItem id="preview" label="预览">
          <PreviewTab :spec="spec" />
        </VTabItem>
        <VTabItem id="ai" label="AI 创作">
          <AiTab :spec="spec" @dirty="markDirty" />
        </VTabItem>
      </VTabs>

      <div class="nav-savebar">
        <span v-if="dirty" class="nav-savebar-dot" aria-hidden="true"></span>
        <span class="nav-savebar-text">
          <template v-if="dirty">有未保存的修改</template>
          <template v-else>
            已保存{{ updatedText ? ` · ${updatedText}` : "" }} · {{ groupCount }} 个分类 / {{ itemCount }} 个站点
          </template>
        </span>
        <div class="nav-savebar-actions">
          <VButton size="sm" :disabled="!dirty || saving" @click="discardChanges">放弃修改</VButton>
          <VButton size="sm" type="primary" :loading="saving" :disabled="!dirty" @click="save">
            <template #icon><NavIcon name="save" /></template>
            保存
          </VButton>
        </div>
      </div>
    </template>
  </div>
</template>
