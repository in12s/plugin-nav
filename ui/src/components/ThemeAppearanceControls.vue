<script setup lang="ts">
/**
 * 主题「背景与字体」控件：4 种背景纹理与 4 组系统字体栈。
 * 在页面设计工作室「样式 → 背景与字体」中使用；直接修改传入的 theme 对象并触发 dirty。
 */
import type { NavTheme } from "@/types/nav";

const props = defineProps<{ theme: NavTheme }>();
const emit = defineEmits<{ (e: "dirty"): void }>();

const BACKGROUND_OPTIONS: Array<{ id: NavTheme["background"]; label: string }> = [
  { id: "gradient", label: "渐变" },
  { id: "plain", label: "纯色" },
  { id: "grid", label: "网格" },
  { id: "dots", label: "点阵" },
];
const FONT_OPTIONS: Array<{ id: NavTheme["font"]; label: string }> = [
  { id: "system", label: "默认" },
  { id: "serif", label: "衬线" },
  { id: "round", label: "圆体" },
  { id: "mono", label: "等宽" },
];

function setField<K extends "background" | "font">(key: K, value: NavTheme[K]) {
  props.theme[key] = value;
  props.theme.preset = "custom";
  emit("dirty");
}
</script>

<template>
  <div class="nav-theme-appearance">
    <div class="nav-theme-row">
      <span class="nav-theme-rowtitle">背景</span>
      <div class="nav-theme-seg" role="group" aria-label="背景">
        <button
          v-for="b in BACKGROUND_OPTIONS"
          :key="b.id"
          type="button"
          class="nav-theme-segbtn"
          :class="{ 'is-on': theme.background === b.id }"
          :aria-pressed="theme.background === b.id"
          @click="setField('background', b.id)"
        >
          {{ b.label }}
        </button>
      </div>
    </div>
    <div class="nav-theme-row">
      <span class="nav-theme-rowtitle">字体</span>
      <div class="nav-theme-seg" role="group" aria-label="字体">
        <button
          v-for="f in FONT_OPTIONS"
          :key="f.id"
          type="button"
          class="nav-theme-segbtn"
          :class="{ 'is-on': theme.font === f.id }"
          :aria-pressed="theme.font === f.id"
          @click="setField('font', f.id)"
        >
          {{ f.label }}
        </button>
      </div>
    </div>
    <p class="nav-hint">字体只使用系统自带字体栈，不加载外部字体文件。</p>
  </div>
</template>
