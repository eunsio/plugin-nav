<script setup lang="ts">
/**
 * AI 创作标签页：输入提示词，调用 AI Foundation 的默认语言模型生成「分类 + 站点」草稿，
 * 勾选后按「追加 / 合并同名 / 替换全部」应用到本地站点草稿，再走底部「保存」生效。
 * 组件在标签切换时会卸载，状态放在 stores/ai.ts 的页面级 reactive 中，切走再回来不丢失。
 */
import { computed, onMounted } from "vue";
import { Dialog, Toast, VAlert, VButton, VCard, VEmpty, VLoading } from "@halo-dev/components";
import type { NavAiMode, NavSpec } from "@/types/nav";
import {
  AI_EXAMPLES,
  AI_FOUNDATION_STORE_URL,
  AI_GROUP_MAX,
  AI_GROUP_MIN,
  AI_ITEMS_MAX,
  AI_ITEMS_MIN,
  AI_PROMPT_MAX,
  AI_PROMPT_MIN,
  aiState,
  cancelAiGeneration,
  clampAiCounts,
  clearAiDraft,
  loadAiStatus,
  runAiGenerate,
} from "@/stores/ai";
import { applyDraft, runeLength } from "@/utils/nav";
import { CONTEXT_PATH } from "@/api/nav";
import NavIcon from "./NavIcon.vue";
import NavTriCheckbox from "./NavTriCheckbox.vue";

const props = defineProps<{ spec: NavSpec }>();
const emit = defineEmits<{ (e: "dirty"): void }>();

onMounted(() => {
  void loadAiStatus();
});

/* ---------------- 可用性 ---------------- */

const status = computed(() => aiState.status);
const foundationOff = computed(
  () => !aiState.statusLoading && !!status.value && !status.value.foundationEnabled
);
const modelMissing = computed(
  () =>
    !aiState.statusLoading &&
    !!status.value &&
    status.value.foundationEnabled &&
    !status.value.modelReady
);
const statusBroken = computed(() => !aiState.statusLoading && !status.value && !!aiState.statusError);
/** 未安装/未启用 AI Foundation 时禁用输入与生成；模型未配置时仅警告但仍允许尝试。 */
const inputDisabled = computed(() => aiState.generating || foundationOff.value || statusBroken.value);

function openFoundationStore() {
  window.open(AI_FOUNDATION_STORE_URL, "_blank", "noopener");
}

function openFoundationSettings() {
  window.open(`${CONTEXT_PATH}/console/settings?tab=plugin:ai-foundation`, "_blank", "noopener");
}

function refreshStatus() {
  aiState.status = null;
  void loadAiStatus(true);
}

/* ---------------- 提示词与选项 ---------------- */

const promptLength = computed(() => runeLength(aiState.prompt));
const promptOver = computed(() => promptLength.value > AI_PROMPT_MAX);
const canGenerate = computed(
  () =>
    !aiState.generating &&
    !foundationOff.value &&
    !statusBroken.value &&
    aiState.prompt.trim().length >= AI_PROMPT_MIN
);

function onPromptInput(event: Event) {
  aiState.prompt = (event.target as HTMLTextAreaElement).value;
}

function useExample(prompt: string) {
  if (aiState.generating) return;
  aiState.prompt = prompt;
}

function onGroupCountInput(event: Event) {
  const raw = Number.parseInt((event.target as HTMLInputElement).value, 10);
  aiState.groupCount = Number.isFinite(raw) ? raw : 6;
  clampAiCounts();
}

function onItemsInput(event: Event) {
  const raw = Number.parseInt((event.target as HTMLInputElement).value, 10);
  aiState.itemsPerGroup = Number.isFinite(raw) ? raw : 8;
  clampAiCounts();
}

const MODES: Array<{ value: NavAiMode; label: string; hint: string }> = [
  { value: "append", label: "追加到现有导航", hint: "草稿分类作为新分类追加；同名分类自动改名为「原名 2」" },
  { value: "merge", label: "合并同名分类", hint: "与现有同名分类合并，URL 相同的站点会跳过" },
  { value: "replace", label: "替换全部分类", hint: "用草稿分类整体替换现有分类，应用前会二次确认" },
];

const currentModeHint = computed(() => MODES.find((m) => m.value === aiState.mode)?.hint ?? "");

/* ---------------- 生成 ---------------- */

async function generate() {
  if (!canGenerate.value) return;
  if (promptOver.value) {
    Toast.error(`描述过长（最多 ${AI_PROMPT_MAX} 字），请精简后重试`);
    return;
  }
  const ok = await runAiGenerate();
  if (ok) {
    Toast.success(`已生成 ${aiState.draft.length} 个分类，请勾选后应用到站点`);
  } else if (!aiState.error && !aiState.cancelledNotice) {
    Toast.error("未生成可用的导航数据，请调整描述后重试");
  }
}

function cancel() {
  cancelAiGeneration();
}

function clearDraft() {
  Dialog.warning({
    title: "清空草稿",
    description: "确定清空当前 AI 草稿？提示词与选项会保留。",
    confirmText: "清空",
    cancelText: "取消",
    onConfirm: () => {
      clearAiDraft();
      Toast.success("已清空草稿");
    },
  });
}

/* ---------------- 草稿勾选与删除 ---------------- */

const selectedGroups = computed(() => aiState.draft.filter((g) => g.items.some((it) => it.selected)));
const totalItems = computed(() => aiState.draft.reduce((sum, g) => sum + g.items.length, 0));
const selectedItems = computed(() =>
  aiState.draft.reduce((sum, g) => sum + g.items.filter((it) => it.selected).length, 0)
);
const allSelected = computed(() => totalItems.value > 0 && selectedItems.value === totalItems.value);
const someSelected = computed(() => selectedItems.value > 0 && selectedItems.value < totalItems.value);

function groupChecked(group: (typeof aiState.draft)[number]): boolean {
  return group.items.length > 0 && group.items.every((it) => it.selected);
}

function groupIndeterminate(group: (typeof aiState.draft)[number]): boolean {
  const n = group.items.filter((it) => it.selected).length;
  return n > 0 && n < group.items.length;
}

function toggleGroup(group: (typeof aiState.draft)[number], checked: boolean) {
  group.items.forEach((it) => {
    it.selected = checked;
  });
}

function toggleAll(checked: boolean) {
  aiState.draft.forEach((g) => g.items.forEach((it) => (it.selected = checked)));
}

function removeDraftItem(group: (typeof aiState.draft)[number], index: number) {
  group.items.splice(index, 1);
  if (group.items.length === 0) {
    const gi = aiState.draft.indexOf(group);
    if (gi >= 0) aiState.draft.splice(gi, 1);
  }
}

function removeDraftGroup(group: (typeof aiState.draft)[number]) {
  const gi = aiState.draft.indexOf(group);
  if (gi >= 0) aiState.draft.splice(gi, 1);
}

/* ---------------- 应用到站点 ---------------- */

function apply() {
  if (aiState.generating || aiState.draft.length === 0) return;
  if (selectedItems.value === 0) {
    Toast.error("请先勾选要应用的站点");
    return;
  }
  // 草稿中存在非法 URL 或未勾选的项由 applyDraft 自动跳过，避免把坏数据写入站点草稿
  const runApply = () => {
    const result = applyDraft(props.spec.groups, aiState.draft, aiState.mode);
    if (!result.groups.length && aiState.mode === "replace") {
      Toast.error("没有可应用的站点，请先勾选站点");
      return;
    }
    props.spec.groups = result.groups;
    emit("dirty");
    const parts: string[] = [];
    if (result.summary.addedGroups) parts.push(`新增 ${result.summary.addedGroups} 个分类`);
    if (result.summary.mergedGroups) parts.push(`合并 ${result.summary.mergedGroups} 个同名分类`);
    if (result.summary.addedItems) parts.push(`写入 ${result.summary.addedItems} 个站点`);
    if (result.summary.skippedDuplicates) parts.push(`跳过重复站点 ${result.summary.skippedDuplicates} 个`);
    if (result.summary.renamedGroups.length) {
      parts.push(`同名分类已改名为「${result.summary.renamedGroups.join("、")}」`);
    }
    Toast.success(`已应用到草稿（${parts.join("，") || "无变化"}），请点击保存生效`);
  };

  if (aiState.mode === "replace") {
    const oldGroups = props.spec.groups.length;
    const oldItems = props.spec.groups.reduce((sum, g) => sum + g.items.length, 0);
    const newGroups = selectedGroups.value.length;
    const newItems = selectedItems.value;
    Dialog.warning({
      title: "替换全部分类",
      description: `将用草稿中已勾选的 ${newGroups} 个分类 / ${newItems} 个站点替换现有的 ${oldGroups} 个分类 / ${oldItems} 个站点。应用后尚未保存，仍可点「放弃修改」恢复。`,
      confirmType: "danger",
      confirmText: "替换",
      cancelText: "取消",
      onConfirm: runApply,
    });
    return;
  }
  runApply();
}

/* ---------------- 展示辅助 ---------------- */

const WARNING_TEXT: Record<string, string> = {
  "structured-output-prompt-guidance": "当前模型对结构化输出的原生支持有限，结果已通过本地结构校验与清洗",
  "structured-output-strict-fallback": "当前模型不支持严格模式，已降级为普通结构化输出并通过本地校验",
};

function warningText(code: string): string {
  return WARNING_TEXT[code] ?? code;
}

const droppedOpen = computed(() => (aiState.result?.dropped?.length ?? 0) > 0 && aiState.result!.dropped.length <= 20);
const usageText = computed(() => {
  const u = aiState.result?.usage;
  if (!u || (u.inputTokens === 0 && u.outputTokens === 0)) return "";
  return `本次用量：输入 ${u.inputTokens} / 输出 ${u.outputTokens} tokens`;
});
</script>

<template>
  <div class="nav-cards nav-ai">
    <!-- 可用性状态：未安装 / 未启用 / 检测失败 -->
    <VCard v-if="aiState.statusLoading && !status" title="AI 创作">
      <div class="nav-loading"><VLoading /></div>
    </VCard>

    <VCard v-else-if="foundationOff || statusBroken" title="AI 创作">
      <VEmpty
        :title="foundationOff ? 'AI 创作暂不可用' : '无法检测 AI 创作状态'"
        :message="
          foundationOff
            ? status?.reason || '未安装或未启用 AI Foundation，请先在应用市场安装并启用「AI Foundation」'
            : aiState.statusError || '请求失败，请稍后重试'
        "
      >
        <template #actions>
          <div class="nav-ai-empty-acts">
            <VButton v-if="foundationOff" size="sm" type="primary" @click="openFoundationStore">
              <template #icon><NavIcon name="external" /></template>
              去应用市场安装 AI Foundation
            </VButton>
            <VButton size="sm" @click="refreshStatus">
              <template #icon><NavIcon name="refresh" /></template>
              重新检测
            </VButton>
          </div>
        </template>
      </VEmpty>
      <p class="nav-card-desc nav-ai-empty-note">
        AI 创作是可选功能，依赖官方插件「AI Foundation」；未安装时不影响导航的其他功能。输入提示词后由 AI
        生成分类与站点草稿，需管理员确认应用并保存后才会生效。
      </p>
    </VCard>

    <template v-else>
      <!-- 提示词与选项 -->
      <VCard title="AI 创作">
        <template #actions>
          <span v-if="status?.available" class="nav-tag nav-tag--def">AI Foundation 已就绪</span>
          <span v-else-if="modelMissing" class="nav-tag nav-tag--off">未配置默认模型</span>
          <VButton size="sm" title="重新检测 AI 可用性" @click="refreshStatus">
            <template #icon><NavIcon name="refresh" /></template>
            检测
          </VButton>
        </template>

        <VAlert
          v-if="modelMissing"
          type="warning"
          title="AI Foundation 尚未配置默认语言模型"
          :description="status?.reason || '前往 AI Foundation 设置配置默认语言模型后再生成，否则会提示未配置。'"
          :closable="false"
          class="nav-ai-alert"
        >
          <template #actions>
            <VButton size="sm" @click="openFoundationSettings">去 AI Foundation 配置</VButton>
          </template>
        </VAlert>

        <p class="nav-card-desc">
          描述你想要的导航内容，AI 会生成「分类 + 站点」草稿；生成结果仅作为草稿，勾选并点击「应用到站点」后仍需在底部「保存」才会生效。
        </p>

        <label class="nav-field">
          <span class="nav-label">
            需求描述
            <em>{{ promptLength }} / {{ AI_PROMPT_MAX }}</em>
          </span>
          <textarea
            class="nav-textarea nav-ai-prompt"
            :class="{ 'is-invalid': promptOver }"
            :value="aiState.prompt"
            :disabled="inputDisabled"
            :maxlength="AI_PROMPT_MAX"
            rows="5"
            placeholder="例如：整理一批常用的 AI 工具网站，覆盖对话助手、AI 绘画、AI 编程与办公提效，每个分类 8 个左右"
            aria-label="需求描述"
            @input="onPromptInput"
          ></textarea>
        </label>

        <div class="nav-ai-examples">
          <span class="nav-hint nav-hint--strong">示例：</span>
          <button
            v-for="ex in AI_EXAMPLES"
            :key="ex.label"
            type="button"
            class="nav-chip"
            :class="{ 'is-on': aiState.prompt === ex.prompt }"
            :disabled="inputDisabled"
            :title="ex.prompt"
            @click="useExample(ex.prompt)"
          >
            <span class="nav-chip-ic"><NavIcon name="sparkles" /></span>
            <span>{{ ex.label }}</span>
          </button>
        </div>

        <div class="nav-divider"></div>

        <div class="nav-ai-options">
          <div class="nav-field">
            <span class="nav-label">应用方式</span>
            <div class="nav-ai-modes" role="radiogroup" aria-label="应用方式">
              <label v-for="m in MODES" :key="m.value" class="nav-ai-mode">
                <input
                  type="radio"
                  name="nav-ai-mode"
                  :value="m.value"
                  :checked="aiState.mode === m.value"
                  :disabled="aiState.generating"
                  @change="aiState.mode = m.value"
                />
                <span>{{ m.label }}</span>
              </label>
            </div>
            <span class="nav-hint">{{ currentModeHint }}</span>
          </div>
          <div class="nav-field nav-ai-count">
            <label class="nav-field">
              <span class="nav-label">分类数量 <em>1~{{ AI_GROUP_MAX }}</em></span>
              <input
                class="nav-input nav-input--num"
                type="number"
                :min="AI_GROUP_MIN"
                :max="AI_GROUP_MAX"
                :value="aiState.groupCount"
                :disabled="inputDisabled"
                aria-label="分类数量"
                @change="onGroupCountInput"
              />
            </label>
          </div>
          <div class="nav-field nav-ai-count">
            <label class="nav-field">
              <span class="nav-label">每分类站点数 <em>1~{{ AI_ITEMS_MAX }}</em></span>
              <input
                class="nav-input nav-input--num"
                type="number"
                :min="AI_ITEMS_MIN"
                :max="AI_ITEMS_MAX"
                :value="aiState.itemsPerGroup"
                :disabled="inputDisabled"
                aria-label="每分类站点数"
                @change="onItemsInput"
              />
            </label>
          </div>
        </div>

        <div class="nav-action-line nav-ai-actions">
          <VButton
            size="sm"
            type="primary"
            :loading="aiState.generating"
            :disabled="!canGenerate"
            @click="generate"
          >
            <template #icon><NavIcon name="sparkles" /></template>
            {{ aiState.generating ? "生成中…" : aiState.draft.length ? "重新生成" : "生成" }}
          </VButton>
          <VButton v-if="aiState.generating" size="sm" @click="cancel">
            <template #icon><NavIcon name="stop" /></template>
            取消
          </VButton>
          <span v-if="aiState.generating" class="nav-hint">
            正在调用 AI Foundation 生成，约需 5~60 秒；切到其它标签页不会中断。
          </span>
          <span v-else class="nav-hint">
            分类数与站点数为参考值，实际以模型输出与校验结果为准。
          </span>
        </div>

        <VAlert
          v-if="aiState.error"
          type="error"
          title="生成失败"
          :description="aiState.error"
          :closable="false"
          class="nav-ai-alert"
        />
        <VAlert
          v-else-if="aiState.cancelledNotice"
          type="info"
          title="已取消生成"
          description="已中止本次请求，之前的草稿（如有）保持不变。"
          :closable="false"
          class="nav-ai-alert"
        />
        <p v-if="aiState.result && aiState.finishReason" class="nav-hint nav-ai-usage">
          <span v-if="aiState.result.finishReason !== 'STOP'" class="nav-tag nav-tag--off">
            结束原因：{{ aiState.result.finishReason }}
          </span>
          <span v-if="usageText">{{ usageText }}</span>
        </p>
      </VCard>

      <!-- 草稿预览 -->
      <VCard v-if="aiState.draft.length" :body-class="['!p-0']">
        <div class="nav-ai-draft-head">
          <div class="nav-ai-draft-title">
            <span class="nav-label">AI 草稿</span>
            <span class="nav-tag nav-tag--muted">{{ selectedGroups.length }} / {{ aiState.draft.length }} 分类</span>
            <span class="nav-tag nav-tag--muted">{{ selectedItems }} / {{ totalItems }} 站点</span>
            <span v-if="aiState.result" class="nav-hint">
              丢弃 {{ aiState.result.stats.dropped }} · 去重 {{ aiState.result.stats.duplicates }}
            </span>
          </div>
          <div class="nav-ai-draft-actions">
            <VButton size="sm" :disabled="aiState.generating" @click="toggleAll(!allSelected)">
              <template #icon><NavIcon :name="allSelected ? 'close' : 'check'" /></template>
              {{ allSelected ? "取消全选" : "全选" }}
            </VButton>
            <VButton size="sm" :disabled="aiState.generating" @click="clearDraft">清空草稿</VButton>
            <VButton
              size="sm"
              type="primary"
              :disabled="aiState.generating || selectedItems === 0"
              @click="apply"
            >
              <template #icon><NavIcon name="check" /></template>
              应用到站点
            </VButton>
          </div>
        </div>

        <div v-if="aiState.result?.warnings?.length" class="nav-ai-warns">
          <VAlert
            type="warning"
            title="生成提示"
            :closable="false"
          >
            <ul class="nav-ai-warn-list">
              <li v-for="(w, i) in aiState.result.warnings" :key="i">{{ warningText(w) }}</li>
            </ul>
          </VAlert>
        </div>

        <div class="nav-ai-toolbar">
          <label class="nav-check">
            <NavTriCheckbox
              :model-value="allSelected"
              :indeterminate="someSelected"
              :disabled="aiState.generating"
              aria-label="全选草稿站点"
              @update:model-value="toggleAll"
            />
            全选（{{ selectedItems }} / {{ totalItems }}）
          </label>
          <span class="nav-hint">
            应用方式：<template v-if="aiState.mode === 'replace'">替换全部分类（应用前会二次确认）</template>
            <template v-else-if="aiState.mode === 'merge'">合并同名分类（跳过重复 URL）</template>
            <template v-else>追加到现有导航（同名分类自动改名）</template>；应用后记得点击底部「保存」。
          </span>
        </div>

        <div class="nav-ai-draft-list">
          <section v-for="g in aiState.draft" :key="g.id" class="nav-ai-group">
            <div class="nav-ai-group-head">
              <NavTriCheckbox
                :model-value="groupChecked(g)"
                :indeterminate="groupIndeterminate(g)"
                :disabled="aiState.generating"
                :aria-label="`选择分类「${g.name}」`"
                @update:model-value="(v) => toggleGroup(g, v)"
              />
              <span class="nav-ai-group-name">{{ g.name }}</span>
              <span class="nav-group-meta">
                {{ g.items.filter((it) => it.selected).length }} / {{ g.items.length }} 个站点
              </span>
              <span class="nav-spacer"></span>
              <button
                type="button"
                class="nav-iconbtn is-danger"
                title="删除整个分类"
                aria-label="删除整个分类"
                :disabled="aiState.generating"
                @click="removeDraftGroup(g)"
              >
                <NavIcon name="trash" />
              </button>
            </div>
            <ul class="nav-ai-items">
              <li v-for="(it, i) in g.items" :key="it.id" class="nav-ai-item">
                <NavTriCheckbox
                  :model-value="it.selected"
                  :disabled="aiState.generating"
                  :aria-label="`选择站点「${it.name}」`"
                  @update:model-value="(v) => (it.selected = v)"
                />
                <span class="nav-ai-item-name" :class="{ 'is-off': !it.selected }">{{ it.name }}</span>
                <span class="nav-ai-item-url" :title="it.url">{{ it.url }}</span>
                <button
                  type="button"
                  class="nav-iconbtn is-danger"
                  title="从草稿中删除该站点"
                  aria-label="从草稿中删除该站点"
                  :disabled="aiState.generating"
                  @click="removeDraftItem(g, i)"
                >
                  <NavIcon name="close" />
                </button>
              </li>
            </ul>
          </section>
        </div>

        <details v-if="aiState.result?.dropped?.length" class="nav-ai-dropped" :open="droppedOpen">
          <summary class="nav-ai-dropped-sum">
            已被丢弃的站点（{{ aiState.result.dropped.length }}）—— 链接不合法或缺少名称，不会写入导航
          </summary>
          <ul class="nav-ai-dropped-list">
            <li v-for="(d, i) in aiState.result.dropped" :key="i">
              <span class="nav-ai-dropped-name">{{ d.name || "（无名称）" }}</span>
              <span class="nav-ai-dropped-url">{{ d.url }}</span>
              <span class="nav-tag nav-tag--off">{{ d.reason }}</span>
            </li>
          </ul>
        </details>
      </VCard>

      <!-- 空草稿提示 -->
      <VCard v-else :body-class="['!p-0']">
        <VEmpty
          title="还没有 AI 草稿"
          message="在上方输入需求描述并点击「生成」，生成的分类与站点会显示在这里供你勾选与应用。"
        />
      </VCard>
    </template>
  </div>
</template>
