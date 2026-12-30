<script setup lang="ts">
/**
 * 原生复选框封装：支持半选态（indeterminate 是 DOM 属性，不能靠 attribute 设置）。
 * 外观交给宿主的全局 input[type=checkbox] 样式，这里只补尺寸。
 * 传入 order（>=1）时表示已按点击顺序选中：复选框本身填充主色并直接显示序号。
 */
import { ref, watch } from "vue";

const props = withDefaults(
  defineProps<{
    modelValue: boolean;
    indeterminate?: boolean;
    disabled?: boolean;
    ariaLabel?: string;
    order?: number | null;
  }>(),
  { indeterminate: false, disabled: false, order: null }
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
  <span class="nav-checkbox-wrap" :class="{ 'is-order': order != null, 'is-on': modelValue, 'is-disabled': disabled }">
    <input
      ref="el"
      class="nav-checkbox-input"
      type="checkbox"
      :checked="modelValue"
      :disabled="disabled"
      :aria-label="ariaLabel"
      @change="onChange"
    />
    <span class="nav-checkbox-box" aria-hidden="true">
      <svg v-if="modelValue && order == null" viewBox="0 0 16 16">
        <path d="M3.5 8.5 6.6 11.4 12.5 4.8" />
      </svg>
      <template v-else-if="order != null">{{ order }}</template>
    </span>
  </span>
</template>

<style scoped>
.nav-checkbox-wrap {
  position: relative;
  display: inline-flex;
  flex: none;
  width: 18px;
  height: 18px;
  vertical-align: middle;
}

.nav-checkbox-wrap .nav-checkbox-input {
  position: absolute;
  inset: 0;
  z-index: 1;
  width: 100%;
  height: 100%;
  margin: 0;
  opacity: 0;
  cursor: pointer;
}

.nav-checkbox-wrap.is-disabled .nav-checkbox-input {
  cursor: not-allowed;
}

.nav-checkbox-box {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  border: 1.5px solid #c4c9d2;
  border-radius: 5px;
  background: #fff;
  color: #fff;
  font-size: 11px;
  font-weight: 700;
  line-height: 1;
  font-variant-numeric: tabular-nums;
  transition: border-color 0.14s ease, background-color 0.14s ease, color 0.14s ease;
  pointer-events: none;
}

.nav-checkbox-wrap:not(.is-disabled):hover .nav-checkbox-box {
  border-color: var(--nav-primary, #4bcba0);
}

.nav-checkbox-wrap.is-on .nav-checkbox-box {
  border-color: var(--nav-primary, #4bcba0);
  background: var(--nav-primary, #4bcba0);
}

.nav-checkbox-wrap.is-order .nav-checkbox-box {
  border-radius: 999px;
}

.nav-checkbox-box svg {
  width: 12px;
  height: 12px;
  fill: none;
  stroke: currentColor;
  stroke-width: 2.2;
  stroke-linecap: round;
  stroke-linejoin: round;
}
</style>
