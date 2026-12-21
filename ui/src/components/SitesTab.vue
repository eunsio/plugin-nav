<script setup lang="ts">
/**
 * 站点管理：
 * - 分类胶囊条 + 单分类聚焦编辑（名称、计数、启停、站点列表）
 * - 站点行内联编辑、拖拽排序（可跨分类，HTML5 DnD）、「更多设置」手风琴
 * - 分类 / 站点的批量选择与批量操作（复制、移动、禁用、启用、删除）
 */
import { computed, nextTick, ref, watch } from "vue";
import { Dialog, Toast, VButton, VCard, VEmpty, VEntity, VEntityContainer } from "@halo-dev/components";
import type { NavGroup, NavItem, NavSpec } from "@/types/nav";
import {
  MAX_GROUPS,
  MAX_ITEMS_PER_GROUP,
  checkImageFile,
  copyItemName,
  groupStats,
  newId,
} from "@/utils/nav";
import { fileSizeKb, readImageData } from "@/utils/file";
import NavBadge from "./NavBadge.vue";
import NavIcon from "./NavIcon.vue";
import NavTriCheckbox from "./NavTriCheckbox.vue";
import NavPickGroupModal from "./NavPickGroupModal.vue";

const props = defineProps<{ spec: NavSpec }>();
const emit = defineEmits<{ (e: "dirty"): void }>();

const rootEl = ref<HTMLElement | null>(null);

const groups = computed(() => props.spec.groups);
const faviconEnabled = computed(() => props.spec.settings.faviconEnabled);

/* ---------------- 当前分类 ---------------- */

const activeGroupId = ref<string>(groups.value[0]?.id ?? "");

const activeIndex = computed(() => groups.value.findIndex((g) => g.id === activeGroupId.value));
const activeGroup = computed<NavGroup | null>(() => groups.value[activeIndex.value] ?? null);

function ensureActive() {
  if (groups.value.some((g) => g.id === activeGroupId.value)) return;
  activeGroupId.value = groups.value[0]?.id ?? "";
}

function markDirty() {
  emit("dirty");
}

/* ---------------- 分类编辑模式（顶级模块） ---------------- */

const groupEditMode = ref(false);
const selectedGroupIds = ref<string[]>([]);

const selectedGroups = computed(() => groups.value.filter((g) => selectedGroupIds.value.includes(g.id)));
const allGroupsChecked = computed(
  () => groups.value.length > 0 && selectedGroups.value.length === groups.value.length
);
const someGroupsChecked = computed(
  () => selectedGroups.value.length > 0 && selectedGroups.value.length < groups.value.length
);

function toggleGroupChecked(id: string, checked: boolean) {
  if (checked) {
    if (!selectedGroupIds.value.includes(id)) selectedGroupIds.value = [...selectedGroupIds.value, id];
  } else {
    selectedGroupIds.value = selectedGroupIds.value.filter((x) => x !== id);
  }
}

function toggleAllGroups(checked: boolean) {
  selectedGroupIds.value = checked ? groups.value.map((g) => g.id) : [];
}

function toggleGroupEditMode() {
  groupEditMode.value = !groupEditMode.value;
  editMode.value = false;
  selectedItemIds.value = [];
  selectedGroupIds.value = [];
  advancedOpenId.value = null;
}

function exitGroupEditMode() {
  groupEditMode.value = false;
  selectedGroupIds.value = [];
}

/* ---------------- 站点批量编辑模式 ---------------- */

const editMode = ref(false);
const selectedItemIds = ref<string[]>([]);

const selectedItems = computed(() => {
  const g = activeGroup.value;
  if (!g) return [];
  return g.items.filter((it) => selectedItemIds.value.includes(it.id));
});

const allItemsChecked = computed(() => {
  const g = activeGroup.value;
  return !!g && g.items.length > 0 && selectedItems.value.length === g.items.length;
});
const someItemsChecked = computed(() => {
  const g = activeGroup.value;
  return !!g && selectedItems.value.length > 0 && selectedItems.value.length < g.items.length;
});

function toggleItemChecked(id: string, checked: boolean) {
  if (checked) {
    if (!selectedItemIds.value.includes(id)) selectedItemIds.value = [...selectedItemIds.value, id];
  } else {
    selectedItemIds.value = selectedItemIds.value.filter((x) => x !== id);
  }
}

function toggleAllItems(checked: boolean) {
  const g = activeGroup.value;
  if (!g) return;
  selectedItemIds.value = checked ? g.items.map((it) => it.id) : [];
}

function toggleEditMode() {
  if (groupEditMode.value) return;
  editMode.value = !editMode.value;
  selectedItemIds.value = [];
  advancedOpenId.value = null;
}

/* 切换分类：退出站点批量编辑并清空选择（与旧后台一致） */
function selectGroup(id: string) {
  if (groupEditMode.value || id === activeGroupId.value) return;
  activeGroupId.value = id;
  editMode.value = false;
  selectedItemIds.value = [];
  advancedOpenId.value = null;
}

/* 当前分类被删除 / 结构变化后，清理失效的选择与状态 */
watch(
  () => groups.value.map((g) => g.id).join(","),
  () => {
    ensureActive();
    const g = activeGroup.value;
    const exist = new Set((g?.items ?? []).map((it) => it.id));
    if (selectedItemIds.value.some((id) => !exist.has(id))) {
      selectedItemIds.value = selectedItemIds.value.filter((id) => exist.has(id));
    }
    if (advancedOpenId.value && !exist.has(advancedOpenId.value)) advancedOpenId.value = null;
    if (groups.value.length === 0) {
      groupEditMode.value = false;
      editMode.value = false;
    }
  }
);

/* ---------------- 分类操作 ---------------- */

function addGroup() {
  if (groups.value.length >= MAX_GROUPS) {
    Toast.error(`分类最多 ${MAX_GROUPS} 个`);
    return;
  }
  const ng: NavGroup = { id: newId(), name: "新分类", items: [], disabled: false };
  groups.value.push(ng);
  activeGroupId.value = ng.id;
  editMode.value = false;
  groupEditMode.value = false;
  selectedItemIds.value = [];
  selectedGroupIds.value = [];
  advancedOpenId.value = null;
  markDirty();
  nextTick(() => {
    const input = rootEl.value?.querySelector<HTMLInputElement>(".nav-group-name");
    input?.focus();
    input?.select();
  });
}

function moveGroup(delta: number) {
  const i = activeIndex.value;
  const j = i + delta;
  if (i < 0 || j < 0 || j >= groups.value.length) return;
  const list = groups.value;
  [list[i], list[j]] = [list[j], list[i]];
  markDirty();
}

async function deleteSelectedGroups() {
  const gs = selectedGroups.value;
  if (!gs.length) {
    Toast.error("请先选择分类");
    return;
  }
  const totalSites = gs.reduce((sum, g) => sum + g.items.length, 0);
  Dialog.warning({
    title: "删除分类",
    description: `确定删除选中的 ${gs.length} 个分类及其中的 ${totalSites} 个站点？`,
    confirmType: "danger",
    confirmText: "删除",
    cancelText: "取消",
    onConfirm: () => {
      const ids = new Set(gs.map((g) => g.id));
      props.spec.groups = groups.value.filter((g) => !ids.has(g.id));
      selectedGroupIds.value = [];
      if (!props.spec.groups.some((g) => g.id === activeGroupId.value)) {
        activeGroupId.value = props.spec.groups[0]?.id ?? "";
        selectedItemIds.value = [];
        advancedOpenId.value = null;
      }
      if (!props.spec.groups.length) {
        groupEditMode.value = false;
        editMode.value = false;
      }
      markDirty();
      Toast.success(`已删除 ${gs.length} 个分类，保存后生效`);
    },
  });
}

function setSelectedGroupsDisabled(on: boolean) {
  const gs = selectedGroups.value;
  if (!gs.length) {
    Toast.error("请先选择分类");
    return;
  }
  gs.forEach((g) => {
    g.disabled = !on;
  });
  Toast.success(`${on ? "已启用" : "已禁用"} ${gs.length} 个分类，保存后生效`);
  selectedGroupIds.value = [];
  markDirty();
}

/* ---------------- 站点操作 ---------------- */

const advancedOpenId = ref<string | null>(null);

function addItem() {
  const g = activeGroup.value;
  if (!g) return;
  if (g.items.length >= MAX_ITEMS_PER_GROUP) {
    Toast.error(`分类「${g.name || "未命名"}」站点最多 ${MAX_ITEMS_PER_GROUP} 个`);
    return;
  }
  const item: NavItem = {
    id: newId(),
    name: "新站点",
    url: "https://",
    icon: "",
    iconHost: "",
    tint: "",
    letterColor: "",
    initial: "",
    disabled: false,
  };
  g.items.push(item);
  markDirty();
  nextTick(() => {
    const input = rootEl.value?.querySelector<HTMLInputElement>(
      `tr.nav-row[data-iid="${item.id}"] .nav-input--name`
    );
    input?.focus();
    input?.select();
  });
}

function moveItem(group: NavGroup, index: number, delta: number) {
  const j = index + delta;
  if (j < 0 || j >= group.items.length) return;
  [group.items[index], group.items[j]] = [group.items[j], group.items[index]];
  markDirty();
}

function toggleAdvanced(id: string) {
  advancedOpenId.value = advancedOpenId.value === id ? null : id;
}

function removeItem(group: NavGroup, item: NavItem) {
  const name = item.name || "未命名";
  Dialog.warning({
    title: "删除站点",
    description: `确定删除站点「${name}」？`,
    confirmType: "danger",
    confirmText: "删除",
    cancelText: "取消",
    onConfirm: () => {
      group.items = group.items.filter((x) => x !== item);
      selectedItemIds.value = selectedItemIds.value.filter((x) => x !== item.id);
      if (advancedOpenId.value === item.id) advancedOpenId.value = null;
      markDirty();
      Toast.success(`已删除「${name}」，保存后生效`);
    },
  });
}

function resetAdvanced(item: NavItem) {
  item.icon = "";
  item.iconHost = "";
  item.initial = "";
  item.tint = "";
  item.letterColor = "";
  markDirty();
}

function onTintInput(event: Event, item: NavItem) {
  const value = (event.target as HTMLInputElement).value.toLowerCase();
  item.tint = value === "#ffffff" ? "" : value;
  markDirty();
}

function onLetterColorInput(event: Event, item: NavItem) {
  item.letterColor = (event.target as HTMLInputElement).value.toLowerCase();
  markDirty();
}

async function onItemIconFile(event: Event, item: NavItem) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;
  input.value = "";
  const err = checkImageFile(file);
  if (err) {
    Toast.error(err);
    return;
  }
  try {
    item.icon = await readImageData(file);
    markDirty();
    Toast.success("已设置图标，保存后生效");
  } catch (e) {
    Toast.error(e instanceof Error ? e.message : "图片读取失败");
  }
}

/* ---------------- 站点批量操作 ---------------- */

interface PickState {
  mode: "copy" | "move";
  title: string;
  message: string;
  defaultId: string;
  okText: string;
}

const pickState = ref<PickState | null>(null);

function setSelectedItemsDisabled(on: boolean) {
  const items = selectedItems.value;
  if (!items.length) {
    Toast.error("请先选择站点");
    return;
  }
  items.forEach((it) => {
    it.disabled = !on;
  });
  Toast.success(`${on ? "已启用" : "已禁用"} ${items.length} 个站点，保存后生效`);
  selectedItemIds.value = [];
  markDirty();
}

function deleteSelectedItems() {
  const g = activeGroup.value;
  const items = selectedItems.value;
  if (!g || !items.length) {
    Toast.error("请先选择站点");
    return;
  }
  Dialog.warning({
    title: "删除站点",
    description: `确定删除选中的 ${items.length} 个站点？`,
    confirmType: "danger",
    confirmText: "删除",
    cancelText: "取消",
    onConfirm: () => {
      const ids = new Set(items.map((it) => it.id));
      g.items = g.items.filter((it) => !ids.has(it.id));
      selectedItemIds.value = [];
      markDirty();
      Toast.success(`已删除 ${items.length} 个站点，保存后生效`);
    },
  });
}

function openPick(mode: "copy" | "move") {
  const g = activeGroup.value;
  if (!g) return;
  const count = selectedItems.value.length;
  if (!count) {
    Toast.error("请先选择站点");
    return;
  }
  if (mode === "move" && groups.value.length <= 1) {
    Toast.error("只有一个分类，无法移动");
    return;
  }
  const defaultId = mode === "copy" ? g.id : groups.value.find((x) => x.id !== g.id)?.id || g.id;
  pickState.value = {
    mode,
    title: mode === "copy" ? "复制站点" : "移动站点",
    message:
      mode === "copy" ? `将选中的 ${count} 个站点复制到：` : `将选中的 ${count} 个站点移动到：`,
    defaultId,
    okText: mode === "copy" ? "复制" : "移动",
  };
}

function onPick(targetId: string) {
  const state = pickState.value;
  const g = activeGroup.value;
  pickState.value = null;
  if (!state || !g) return;
  const dst = groups.value.find((x) => x.id === targetId);
  if (!dst) return;
  const items = selectedItems.value;
  const dstName = dst.name || "未命名";
  if (state.mode === "copy") {
    items.forEach((it) => {
      dst.items.push({ ...it, id: newId(), name: copyItemName(it.name), disabled: false });
    });
    Toast.success(`已复制 ${items.length} 个站点到「${dstName}」`);
  } else {
    const ids = new Set(items.map((it) => it.id));
    const moving = g.items.filter((it) => ids.has(it.id));
    g.items = g.items.filter((it) => !ids.has(it.id));
    dst.items.push(...moving);
    Toast.success(`已移动 ${items.length} 个站点到「${dstName}」`);
  }
  selectedItemIds.value = [];
  advancedOpenId.value = null;
  markDirty();
}

/* ---------------- 拖拽排序（站点可跨分类拖动） ---------------- */

interface DragContext {
  gid: string;
  iid: string;
}
interface DropPosition {
  gid: string;
  iid: string | null;
  after: boolean;
}

const dragCtx = ref<DragContext | null>(null);
const dropPos = ref<DropPosition | null>(null);

function onHandleDragStart(event: DragEvent, gid: string, iid: string) {
  dragCtx.value = { gid, iid };
  dropPos.value = null;
  const handle = event.currentTarget as HTMLElement | null;
  const row = handle?.closest("tr");
  if (row && event.dataTransfer) {
    try {
      event.dataTransfer.setDragImage(row, 24, 18);
    } catch {
      /* 某些浏览器不支持自定义拖影 */
    }
    event.dataTransfer.effectAllowed = "move";
    event.dataTransfer.setData("text/plain", "item");
  }
}

function onDragOver(event: DragEvent) {
  if (!dragCtx.value) return;
  event.preventDefault();
  if (event.dataTransfer) event.dataTransfer.dropEffect = "move";
  const target = event.target;
  if (!(target instanceof Element)) {
    dropPos.value = null;
    return;
  }
  const box = target.closest<HTMLElement>(".nav-group");
  if (!box) {
    dropPos.value = null;
    return;
  }
  const gid = box.dataset.gid || "";
  const row = target.closest<HTMLElement>("tr.nav-row");
  if (row) {
    const iid = row.dataset.iid || "";
    if (iid === dragCtx.value.iid) {
      dropPos.value = null;
      return;
    }
    const rect = row.getBoundingClientRect();
    const after = event.clientY > rect.top + rect.height / 2;
    dropPos.value = { gid, iid, after };
  } else {
    // 落在分类头部或空白处：放到该分类末尾
    dropPos.value = { gid, iid: null, after: true };
  }
}

function onDrop(event: DragEvent) {
  if (!dragCtx.value) return;
  event.preventDefault();
  const ctx = dragCtx.value;
  const pos = dropPos.value;
  endDrag();
  if (!pos) return;
  const src = groups.value.find((g) => g.id === ctx.gid);
  const dst = groups.value.find((g) => g.id === pos.gid);
  if (!src || !dst) return;
  const from = src.items.findIndex((it) => it.id === ctx.iid);
  if (from < 0) return;
  const [item] = src.items.splice(from, 1);
  if (pos.iid == null) {
    dst.items.push(item);
  } else {
    const to = dst.items.findIndex((it) => it.id === pos.iid);
    if (to < 0) dst.items.push(item);
    else dst.items.splice(to + (pos.after ? 1 : 0), 0, item);
  }
  if (advancedOpenId.value) advancedOpenId.value = null;
  markDirty();
}

function endDrag() {
  dragCtx.value = null;
  dropPos.value = null;
}

function rowDropClass(gid: string, iid: string): Record<string, boolean> {
  const pos = dropPos.value;
  return {
    "nav-drop-before": !!pos && pos.iid === iid && !pos.after,
    "nav-drop-after": !!pos && pos.iid === iid && pos.after,
    "nav-dragging": dragCtx.value?.iid === iid && dragCtx.value?.gid === gid,
  };
}

/* 颜色下拉/输入框默认值 */
function tintValue(item: NavItem): string {
  return /^#[0-9a-f]{6}$/i.test(item.tint || "") ? item.tint : "#ffffff";
}
function letterColorValue(item: NavItem): string {
  if (/^#[0-9a-f]{6}$/i.test(item.letterColor || "")) return item.letterColor;
  return item.tint ? "#ffffff" : "#4d5663";
}
</script>

<template>
  <div
    ref="rootEl"
    class="nav-sites"
    @dragover="onDragOver"
    @drop="onDrop"
    @dragend="endDrag"
  >
    <!-- 分类胶囊条 -->
    <div class="nav-catbar">
      <div class="nav-pills" role="tablist" aria-label="站点分类">
        <template v-if="!groupEditMode">
          <button
            v-for="g in groups"
            :key="g.id"
            type="button"
            class="nav-pill"
            :class="{ 'is-active': g.id === activeGroupId, 'is-off': g.disabled }"
            role="tab"
            :aria-selected="g.id === activeGroupId"
            :title="g.name || '未命名'"
            @click="selectGroup(g.id)"
          >
            <span class="nav-pill-name">{{ g.name || "未命名" }}</span>
            <span v-if="g.disabled" class="nav-pill-off">已禁用</span>
            <span class="nav-pill-count">{{ g.items.length }}</span>
          </button>
        </template>
        <template v-else>
          <label
            v-for="g in groups"
            :key="g.id"
            class="nav-pill nav-pill--sel"
            :class="{ 'is-active': selectedGroupIds.includes(g.id), 'is-off': g.disabled }"
          >
            <NavTriCheckbox
              :model-value="selectedGroupIds.includes(g.id)"
              :aria-label="`选择分类「${g.name || '未命名'}」`"
              @update:model-value="(v) => toggleGroupChecked(g.id, v)"
            />
            <span class="nav-pill-name">{{ g.name || "未命名" }}</span>
            <span class="nav-pill-count">{{ g.items.length }}</span>
          </label>
        </template>
        <span v-if="!groups.length" class="nav-hint">还没有分类，点右侧「新建分类」开始</span>
      </div>
      <div class="nav-catbar-actions">
        <VButton size="sm" @click="addGroup">
          <template #icon><NavIcon name="folderPlus" /></template>
          新建分类
        </VButton>
        <VButton
          size="sm"
          :type="groupEditMode ? 'primary' : 'default'"
          :title="groupEditMode ? '完成分类编辑' : '编辑分类（顶级模块）：多选后批量删除'"
          @click="toggleGroupEditMode"
        >
          <template #icon><NavIcon :name="groupEditMode ? 'check' : 'edit'" /></template>
          {{ groupEditMode ? "完成" : "编辑" }}
        </VButton>
      </div>
    </div>

    <!-- 分类批量操作条 -->
    <div v-if="groupEditMode" class="nav-batchbar nav-batchbar--top">
      <label class="nav-check">
        <NavTriCheckbox
          :model-value="allGroupsChecked"
          :indeterminate="someGroupsChecked"
          aria-label="全选分类"
          @update:model-value="toggleAllGroups"
        />
        全选分类
      </label>
      <span class="nav-batch-count">已选 {{ selectedGroups.length }} 项</span>
      <div class="nav-batchbar-acts">
        <VButton
          size="sm"
          :disabled="!selectedGroups.length"
          title="禁用选中的分类（前台不显示）"
          @click="setSelectedGroupsDisabled(false)"
        >
          禁用
        </VButton>
        <VButton
          size="sm"
          :disabled="!selectedGroups.length"
          title="启用选中的分类"
          @click="setSelectedGroupsDisabled(true)"
        >
          启用
        </VButton>
        <VButton
          size="sm"
          type="danger"
          :disabled="!selectedGroups.length"
          title="删除选中的分类及其全部站点"
          @click="deleteSelectedGroups"
        >
          删除
        </VButton>
      </div>
    </div>

    <VCard v-if="!activeGroup" :body-class="['!p-0']">
      <VEmpty
        title="还没有分类"
        message="导航页按分类展示站点，先新建一个分类再添加站点。"
      >
        <template #actions>
          <VButton size="sm" type="primary" @click="addGroup">
            <template #icon><NavIcon name="folderPlus" /></template>
            新建分类
          </VButton>
        </template>
      </VEmpty>
    </VCard>

    <!-- 当前分类 -->
    <div
      v-else
      class="nav-group"
      :class="{ 'is-group-edit': groupEditMode }"
      :data-gid="activeGroup.id"
    >
      <VCard :body-class="['!p-0']">
        <div class="nav-group-head">
          <span class="nav-group-dot" aria-hidden="true"></span>
          <input
            v-model="activeGroup.name"
            class="nav-group-name"
            type="text"
            maxlength="20"
            aria-label="分类名称"
            placeholder="分类名称"
            @input="markDirty"
          />
          <span
            class="nav-group-meta"
            title="该分类下的站点数与禁用数"
          >
            {{ activeGroup.items.length }} 个站点{{ groupStats(activeGroup).disabled ? ` · ${groupStats(activeGroup).disabled} 禁用` : "" }}
          </span>
          <span v-if="activeGroup.disabled" class="nav-tag nav-tag--off" title="禁用后前台不显示该分类">已禁用</span>
          <div v-if="!groupEditMode" class="nav-group-actions">
            <button
              type="button"
              class="nav-iconbtn"
              title="上移分类"
              aria-label="上移分类"
              :disabled="activeIndex <= 0"
              @click="moveGroup(-1)"
            >
              <NavIcon name="up" />
            </button>
            <button
              type="button"
              class="nav-iconbtn"
              title="下移分类"
              aria-label="下移分类"
              :disabled="activeIndex >= groups.length - 1"
              @click="moveGroup(1)"
            >
              <NavIcon name="down" />
            </button>
            <VButton size="sm" type="primary" title="新增站点" @click="addItem">
              <template #icon><NavIcon name="plus" /></template>
              新增站点
            </VButton>
            <VButton
              size="sm"
              :type="editMode ? 'primary' : 'default'"
              :title="editMode ? '完成站点批量编辑' : '批量编辑当前分类的站点'"
              @click="toggleEditMode"
            >
              <template #icon><NavIcon :name="editMode ? 'check' : 'edit'" /></template>
              {{ editMode ? "完成" : "编辑" }}
            </VButton>
          </div>
        </div>

        <!-- 站点批量操作条 -->
        <div v-if="editMode && activeGroup.items.length" class="nav-batchbar">
          <label class="nav-check">
            <NavTriCheckbox
              :model-value="allItemsChecked"
              :indeterminate="someItemsChecked"
              aria-label="全选"
              @update:model-value="toggleAllItems"
            />
            全选
          </label>
          <span class="nav-batch-count">已选 {{ selectedItems.length }} 项</span>
          <div class="nav-batchbar-acts">
            <VButton
              size="sm"
              :disabled="!selectedItems.length"
              title="复制选中的站点到指定分类"
              @click="openPick('copy')"
            >
              复制
            </VButton>
            <VButton
              size="sm"
              :disabled="!selectedItems.length"
              title="移动选中的站点到指定分类"
              @click="openPick('move')"
            >
              移动
            </VButton>
            <VButton
              size="sm"
              :disabled="!selectedItems.length"
              title="禁用选中的站点（前台不显示）"
              @click="setSelectedItemsDisabled(false)"
            >
              禁用
            </VButton>
            <VButton
              size="sm"
              :disabled="!selectedItems.length"
              title="启用选中的站点"
              @click="setSelectedItemsDisabled(true)"
            >
              启用
            </VButton>
            <VButton
              size="sm"
              type="danger"
              :disabled="!selectedItems.length"
              title="删除选中的站点"
              @click="deleteSelectedItems"
            >
              删除
            </VButton>
          </div>
        </div>

        <VEmpty
          v-if="!activeGroup.items.length"
          title="还没有站点"
          :message="`点右上角「新增站点」给「${activeGroup.name || '未命名'}」添加第一个站点。`"
        >
          <template #actions>
            <VButton v-if="!groupEditMode" size="sm" type="primary" @click="addItem">
              <template #icon><NavIcon name="plus" /></template>
              新增站点
            </VButton>
          </template>
        </VEmpty>

        <VEntityContainer v-else>
          <template v-for="(it, index) in activeGroup.items" :key="it.id">
            <VEntity
              class="nav-row"
              :class="[rowDropClass(activeGroup.id, it.id), { 'is-disabled': it.disabled }]"
              :is-selected="editMode && selectedItemIds.includes(it.id)"
              :data-gid="activeGroup.id"
              :data-iid="it.id"
            >
              <template v-if="editMode" #checkbox>
                <NavTriCheckbox
                  :model-value="selectedItemIds.includes(it.id)"
                  :aria-label="`选择站点「${it.name || '未命名'}」`"
                  @update:model-value="(v) => toggleItemChecked(it.id, v)"
                />
              </template>
              <template #start>
                <button
                  v-if="!editMode"
                  type="button"
                  class="nav-drag-handle"
                  draggable="true"
                  title="按住拖动排序"
                  aria-label="按住拖动排序"
                  @dragstart="onHandleDragStart($event, activeGroup.id, it.id)"
                >
                  <NavIcon name="grip" />
                </button>
                <NavBadge :item="it" :favicon-enabled="faviconEnabled" />
                <div class="nav-row-inputs">
                  <input
                    v-model="it.name"
                    class="nav-input nav-input--name"
                    type="text"
                    maxlength="40"
                    placeholder="名称"
                    aria-label="站点名称"
                    @input="markDirty"
                  />
                  <input
                    v-model="it.url"
                    class="nav-input nav-input--url"
                    type="text"
                    placeholder="https://"
                    aria-label="站点链接"
                    spellcheck="false"
                    @input="markDirty"
                  />
                  <span
                    v-if="it.disabled"
                    class="nav-tag nav-tag--off"
                    title="禁用后前台不显示"
                  >已禁用</span>
                </div>
              </template>
              <template v-if="!editMode" #end>
                <div class="nav-row-actions">
                  <button
                    type="button"
                    class="nav-iconbtn"
                    :class="{ 'is-on': advancedOpenId === it.id }"
                    title="更多设置"
                    aria-label="更多设置"
                    :aria-expanded="advancedOpenId === it.id"
                    @click="toggleAdvanced(it.id)"
                  >
                    <NavIcon name="tune" />
                  </button>
                  <button
                    type="button"
                    class="nav-iconbtn"
                    title="上移"
                    aria-label="上移"
                    :disabled="index === 0"
                    @click="moveItem(activeGroup, index, -1)"
                  >
                    <NavIcon name="up" />
                  </button>
                  <button
                    type="button"
                    class="nav-iconbtn"
                    title="下移"
                    aria-label="下移"
                    :disabled="index === activeGroup.items.length - 1"
                    @click="moveItem(activeGroup, index, 1)"
                  >
                    <NavIcon name="down" />
                  </button>
                  <button
                    type="button"
                    class="nav-iconbtn is-danger"
                    title="删除站点"
                    aria-label="删除站点"
                    @click="removeItem(activeGroup, it)"
                  >
                    <NavIcon name="trash" />
                  </button>
                </div>
              </template>
            </VEntity>

            <!-- 更多设置（手风琴：同时只展开一个站点） -->
            <tr v-if="advancedOpenId === it.id" class="nav-adv-row">
              <td colspan="2">
                <div class="nav-adv">
                  <div class="nav-adv-head">
                    <span class="nav-adv-title">更多设置</span>
                    <span class="nav-adv-tip">图标 / 首字 / 首字颜色 / 徽标底色，留空图标地址时显示首字</span>
                    <VButton
                      size="xs"
                      title="清空图标地址、取图标域名、自定义首字、首字颜色和徽标底色"
                      @click="resetAdvanced(it)"
                    >
                      恢复默认
                    </VButton>
                  </div>
                  <div class="nav-adv-grid">
                    <div class="nav-adv-field nav-adv-field--full">
                      <span>图标地址</span>
                      <div class="nav-adv-inline">
                        <input
                          v-model="it.icon"
                          class="nav-input"
                          type="text"
                          placeholder="https://... 或 data:image/...，留空显示首字"
                          spellcheck="false"
                          aria-label="图标地址"
                          @input="markDirty"
                        />
                        <label class="nav-file-btn" title="从本地选择图片，自动转成内联图标">
                          <VButton size="sm" tabindex="-1">
                            <template #icon><NavIcon name="upload" /></template>
                            上传图片
                          </VButton>
                          <input
                            type="file"
                            accept="image/png,image/jpeg,image/webp,image/gif"
                            aria-label="上传图标图片"
                            @change="onItemIconFile($event, it)"
                          />
                        </label>
                      </div>
                    </div>
                    <label class="nav-adv-field">
                      <span>取图标域名</span>
                      <input
                        v-model="it.iconHost"
                        class="nav-input"
                        type="text"
                        placeholder="例：chat.deepseek.com（需开启自动获取图标）"
                        spellcheck="false"
                        @input="markDirty"
                      />
                    </label>
                    <label class="nav-adv-field">
                      <span>自定义首字</span>
                      <input
                        v-model="it.initial"
                        class="nav-input"
                        type="text"
                        maxlength="2"
                        placeholder="留空自动取名称首字"
                        @input="markDirty"
                      />
                    </label>
                    <div class="nav-adv-field">
                      <span>徽标底色</span>
                      <div class="nav-adv-inline">
                        <input
                          class="nav-input nav-input--color"
                          type="color"
                          :value="tintValue(it)"
                          aria-label="徽标底色"
                          @input="onTintInput($event, it)"
                        />
                        <VButton size="xs" title="恢复无底色" @click="(it.tint = ''), markDirty()">用默认</VButton>
                      </div>
                    </div>
                    <div class="nav-adv-field">
                      <span>首字颜色</span>
                      <div class="nav-adv-inline">
                        <input
                          class="nav-input nav-input--color"
                          type="color"
                          :value="letterColorValue(it)"
                          aria-label="首字颜色"
                          @input="onLetterColorInput($event, it)"
                        />
                        <VButton
                          size="xs"
                          title="恢复默认首字颜色"
                          @click="(it.letterColor = ''), markDirty()"
                        >
                          用默认
                        </VButton>
                      </div>
                    </div>
                  </div>
                </div>
              </td>
            </tr>
          </template>
        </VEntityContainer>
      </VCard>
    </div>

    <p v-if="!groupEditMode" class="nav-hint nav-sites-tip">
      按住站点左侧的圆点可拖动排序，也能直接拖到其它分类；所有改动在顶部「保存」后生效。
    </p>
    <p v-else class="nav-hint nav-sites-tip">
      勾选要处理的分类型，可批量禁用、启用或删除；退出编辑后点击胶囊切换分类。
    </p>

    <NavPickGroupModal
      v-if="pickState && activeGroup"
      :title="pickState.title"
      :message="pickState.message"
      :groups="groups"
      :active-group-id="activeGroupId"
      :default-id="pickState.defaultId"
      :ok-text="pickState.okText"
      @close="pickState = null"
      @pick="onPick"
    />
  </div>
</template>
