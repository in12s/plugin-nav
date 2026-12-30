<script setup lang="ts">
/**
 * 主题配色控件：浅色 / 深色各 3 色（主色、背景上、背景下）+ 对比度软提示。
 * 直接修改传入的 theme 对象，并通过 dirty 事件通知父级；在页面设计工作室「样式 → 配色」中使用。
 */
import { computed } from "vue";
import { VAlert } from "@halo-dev/components";
import type { NavTheme, NavThemeColors } from "@/types/nav";
import { contrastWarning } from "@/utils/theme";

const props = defineProps<{ theme: NavTheme }>();
const emit = defineEmits<{ (e: "dirty"): void }>();

type ColorKey = keyof NavThemeColors;
type ModeKey = "light" | "dark";

const COLORS: Array<{ key: ColorKey; label: string }> = [
  { key: "accent", label: "主色" },
  { key: "bgTop", label: "背景上" },
  { key: "bgBottom", label: "背景下" },
];

const warning = computed(() => contrastWarning(props.theme));

function onColorInput(mode: ModeKey, key: ColorKey, event: Event) {
  const v = (event.target as HTMLInputElement).value.toLowerCase();
  props.theme[mode][key] = v;
  // 手动改色后不再属于任何模板
  props.theme.preset = "custom";
  emit("dirty");
}

function onHexInput(mode: ModeKey, key: ColorKey, event: Event) {
  const input = event.target as HTMLInputElement;
  const v = input.value.trim().toLowerCase();
  if (!/^#[0-9a-f]{6}$/.test(v)) {
    input.classList.add("is-invalid");
    return;
  }
  input.classList.remove("is-invalid");
  props.theme[mode][key] = v;
  props.theme.preset = "custom";
  emit("dirty");
}

function onHexBlur(mode: ModeKey, key: ColorKey, event: Event) {
  const input = event.target as HTMLInputElement;
  input.classList.remove("is-invalid");
  // 输入非法时回显当前生效值
  input.value = props.theme[mode][key];
}
</script>

<template>
  <div class="nav-theme-colors">
    <div class="nav-theme-colorgroup">
      <span class="nav-theme-grp">浅色模式</span>
      <div class="nav-theme-colorlist">
        <label v-for="c in COLORS" :key="c.key" class="nav-theme-color">
          <span class="nav-theme-color-label">{{ c.label }}</span>
          <span class="nav-theme-color-ctl">
            <input
              class="nav-theme-swatch"
              type="color"
              :value="theme.light[c.key]"
              :aria-label="`浅色${c.label}`"
              @input="onColorInput('light', c.key, $event)"
            />
            <input
              class="nav-theme-hex"
              type="text"
              :value="theme.light[c.key]"
              maxlength="7"
              spellcheck="false"
              :aria-label="`浅色${c.label}十六进制`"
              @change="onHexInput('light', c.key, $event)"
              @blur="onHexBlur('light', c.key, $event)"
            />
          </span>
        </label>
      </div>
    </div>
    <div class="nav-theme-colorgroup">
      <span class="nav-theme-grp">深色模式</span>
      <div class="nav-theme-colorlist">
        <label v-for="c in COLORS" :key="c.key" class="nav-theme-color">
          <span class="nav-theme-color-label">{{ c.label }}</span>
          <span class="nav-theme-color-ctl">
            <input
              class="nav-theme-swatch"
              type="color"
              :value="theme.dark[c.key]"
              :aria-label="`深色${c.label}`"
              @input="onColorInput('dark', c.key, $event)"
            />
            <input
              class="nav-theme-hex"
              type="text"
              :value="theme.dark[c.key]"
              maxlength="7"
              spellcheck="false"
              :aria-label="`深色${c.label}十六进制`"
              @change="onHexInput('dark', c.key, $event)"
              @blur="onHexBlur('dark', c.key, $event)"
            />
          </span>
        </label>
      </div>
    </div>
    <VAlert v-if="warning" type="warning" :description="warning" :closable="false" class="nav-theme-warn" />
  </div>
</template>
