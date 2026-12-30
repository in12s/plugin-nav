<script setup lang="ts">
/**
 * 主题「布局」控件：圆角、卡片样式、密度、宽屏列数、最大宽度。
 * 在页面设计工作室「布局」分区中使用；直接修改传入的 theme 对象并触发 dirty。
 */
import type { NavTheme } from "@/types/nav";

const props = defineProps<{ theme: NavTheme }>();
const emit = defineEmits<{ (e: "dirty"): void }>();

const RADIUS_OPTIONS: Array<{ id: NavTheme["radius"]; label: string }> = [
  { id: "none", label: "直角" },
  { id: "sm", label: "小" },
  { id: "md", label: "标准" },
  { id: "lg", label: "大" },
];
const CARD_OPTIONS: Array<{ id: NavTheme["card"]; label: string }> = [
  { id: "soft", label: "柔和" },
  { id: "outline", label: "描边" },
  { id: "solid", label: "实底" },
  { id: "ghost", label: "无底" },
  { id: "glass", label: "玻璃" },
];
const DENSITY_OPTIONS: Array<{ id: NavTheme["density"]; label: string }> = [
  { id: "compact", label: "紧凑" },
  { id: "normal", label: "标准" },
  { id: "cozy", label: "宽松" },
];
const COLUMN_OPTIONS: Array<{ id: NavTheme["columns"]; label: string }> = [
  { id: 0, label: "自动" },
  { id: 4, label: "4 列" },
  { id: 5, label: "5 列" },
  { id: 6, label: "6 列" },
];
const MAX_WIDTH_OPTIONS: Array<{ id: NavTheme["maxWidth"]; label: string; title: string }> = [
  { id: 960, label: "960", title: "窄版 · 960px" },
  { id: 1120, label: "1120", title: "标准 · 1120px" },
  { id: 1280, label: "1280", title: "宽版 · 1280px" },
  { id: 1440, label: "1440", title: "超宽 · 1440px" },
];

function setField<K extends "radius" | "card" | "density" | "columns" | "maxWidth">(
  key: K,
  value: NavTheme[K]
) {
  props.theme[key] = value;
  props.theme.preset = "custom";
  emit("dirty");
}
</script>

<template>
  <div class="nav-theme-layout">
    <div class="nav-theme-row">
      <span class="nav-theme-rowtitle">圆角</span>
      <div class="nav-theme-seg" role="group" aria-label="圆角">
        <button
          v-for="r in RADIUS_OPTIONS"
          :key="r.id"
          type="button"
          class="nav-theme-segbtn"
          :class="{ 'is-on': theme.radius === r.id }"
          :aria-pressed="theme.radius === r.id"
          @click="setField('radius', r.id)"
        >
          {{ r.label }}
        </button>
      </div>
    </div>
    <div class="nav-theme-row">
      <span class="nav-theme-rowtitle">卡片样式</span>
      <div class="nav-theme-seg" role="group" aria-label="卡片样式">
        <button
          v-for="c in CARD_OPTIONS"
          :key="c.id"
          type="button"
          class="nav-theme-segbtn"
          :class="{ 'is-on': theme.card === c.id }"
          :aria-pressed="theme.card === c.id"
          @click="setField('card', c.id)"
        >
          {{ c.label }}
        </button>
      </div>
    </div>
    <div class="nav-theme-row">
      <span class="nav-theme-rowtitle">密度</span>
      <div class="nav-theme-seg" role="group" aria-label="密度">
        <button
          v-for="d in DENSITY_OPTIONS"
          :key="d.id"
          type="button"
          class="nav-theme-segbtn"
          :class="{ 'is-on': theme.density === d.id }"
          :aria-pressed="theme.density === d.id"
          @click="setField('density', d.id)"
        >
          {{ d.label }}
        </button>
      </div>
    </div>
    <div class="nav-theme-row">
      <span class="nav-theme-rowtitle">宽屏列数</span>
      <div class="nav-theme-seg" role="group" aria-label="宽屏列数">
        <button
          v-for="c in COLUMN_OPTIONS"
          :key="c.id"
          type="button"
          class="nav-theme-segbtn"
          :class="{ 'is-on': theme.columns === c.id }"
          :aria-pressed="theme.columns === c.id"
          @click="setField('columns', c.id)"
        >
          {{ c.label }}
        </button>
      </div>
    </div>
    <div class="nav-theme-row">
      <span class="nav-theme-rowtitle">最大宽度</span>
      <div class="nav-theme-seg nav-theme-seg--even" role="group" aria-label="最大宽度">
        <button
          v-for="w in MAX_WIDTH_OPTIONS"
          :key="w.id"
          type="button"
          class="nav-theme-segbtn"
          :class="{ 'is-on': theme.maxWidth === w.id }"
          :aria-pressed="theme.maxWidth === w.id"
          :title="w.title"
          :aria-label="w.title"
          @click="setField('maxWidth', w.id)"
        >
          {{ w.label }}
        </button>
      </div>
    </div>
    <p class="nav-hint">卡片样式「玻璃」为半透明玻璃底 + 高光边 + 光泽层，全页只保留一层整屏虚化（18px 柔焦 + 1.6 增艳）让背景与光斑隔着玻璃透出，卡片本身不再逐张叠加模糊（避免大量模糊叠加拖慢显卡），配合「效果」里的光斑 / 扫光更通透。列数只在宽屏生效，窄屏仍按屏幕宽度自动降列（4/3/2 列）。</p>
  </div>
</template>
