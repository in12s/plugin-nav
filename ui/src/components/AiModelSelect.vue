<script setup lang="ts">
/**
 * AI 语言模型选择下拉（页面设计 → AI / 站点设计共用）：
 * 首项固定为「默认模型」（使用 AI Foundation 的默认语言模型），其余为已启用的 language 模型。
 * 仅当存在可选模型时显示；选择结果由父级持久化到 localStorage['nav-ai-model']。
 * choosable 为 false 时按钮只读（不展开菜单），仅展示当前模型名。
 */
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
import type { NavAiModelOption } from "@/types/nav";
import { aiModelDisplayName, aiModelOptionLabel } from "@/utils/aiModel";
import NavIcon from "./NavIcon.vue";

const props = defineProps<{
  models: NavAiModelOption[];
  defaultModel?: string;
  modelValue: string;
  disabled?: boolean;
  /** 是否允许自选模型（canChooseModel 为 false 时只展示当前模型名）。 */
  choosable?: boolean;
}>();
const emit = defineEmits<{
  (e: "update:modelValue", name: string): void;
}>();

const open = ref(false);
const root = ref<HTMLElement | null>(null);

const options = computed<NavAiModelOption[]>(() => {
  const list = props.models ?? [];
  const def = props.defaultModel || list.find((m) => m.isDefault)?.name || "";
  const defHit = list.find((m) => m.name === def);
  return [
    {
      name: "",
      label: defHit ? `默认模型（${defHit.label}）` : "默认模型",
      provider: "",
      isDefault: true,
    },
    ...list.filter((m) => m.name !== def),
  ];
});

const visible = computed(() => (props.models?.length ?? 0) > 0);
const currentLabel = computed(() =>
  aiModelDisplayName(props.modelValue, props.models ?? [], props.defaultModel || ""),
);
const canOpen = computed(() => visible.value && props.choosable !== false && !props.disabled);

function toggle() {
  if (!canOpen.value) return;
  open.value = !open.value;
}

function choose(name: string) {
  if (props.disabled) return;
  emit("update:modelValue", name);
  open.value = false;
}

function onDocClick(e: MouseEvent) {
  if (!open.value) return;
  const el = root.value;
  if (el && e.target instanceof Node && !el.contains(e.target)) open.value = false;
}

function onDocKeydown(e: KeyboardEvent) {
  if (e.key === "Escape" && open.value) open.value = false;
}

onMounted(() => {
  document.addEventListener("mousedown", onDocClick, true);
  document.addEventListener("keydown", onDocKeydown);
});
onBeforeUnmount(() => {
  document.removeEventListener("mousedown", onDocClick, true);
  document.removeEventListener("keydown", onDocKeydown);
});
</script>

<template>
  <div v-if="visible" ref="root" class="nav-ai-modelpick" :class="{ 'is-open': open, 'is-static': !canOpen }">
    <span class="nav-ai-modellabel">
      <NavIcon name="sparkles" />
      <span>生成模型</span>
    </span>
    <button
      type="button"
      class="nav-ai-modelbtn"
      :disabled="!canOpen"
      :aria-haspopup="canOpen ? 'listbox' : undefined"
      :aria-expanded="canOpen ? open : undefined"
      :title="canOpen ? '选择用于本次生成的语言模型' : '当前使用默认模型；可在 AI Foundation 中添加更多语言模型'"
      @click="toggle"
    >
      <span class="nav-ai-modelbtn-text">{{ currentLabel }}</span>
      <NavIcon v-if="canOpen" name="chevron" class="nav-ai-modelbtn-caret" />
    </button>
    <ul v-if="open" class="nav-ai-modelmenu" role="listbox" aria-label="选择语言模型">
      <li v-for="m in options" :key="m.name || '__default__'">
        <button
          type="button"
          class="nav-ai-modelopt"
          :class="{ 'is-on': (modelValue || '') === m.name }"
          role="option"
          :aria-label="aiModelOptionLabel(m)"
          :aria-selected="(modelValue || '') === m.name"
          @click="choose(m.name)"
        >
          <span class="nav-ai-modelopt-text">
            <span class="nav-ai-modelopt-name">{{ m.label }}</span>
            <span v-if="m.provider" class="nav-ai-modelopt-sub">{{ m.provider }}</span>
          </span>
          <NavIcon v-if="(modelValue || '') === m.name" name="check" class="nav-ai-modelopt-check" />
        </button>
      </li>
    </ul>
  </div>
</template>
