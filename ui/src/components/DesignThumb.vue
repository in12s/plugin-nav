<script setup lang="ts">
/**
 * 页面设计缩略图：用纯 CSS 按主题参数画出迷你导航页（背景纹理、主色、圆角、卡片样式、密度、列数）。
 * 不加载任何图片资源；用于「页面设计」卡片与「选择一个模板」卡片。
 */
import { computed } from "vue";
import type { NavTheme } from "@/types/nav";
import { normalizeTheme } from "@/utils/theme";

const props = defineProps<{ theme: NavTheme }>();

const t = computed(() => normalizeTheme(props.theme));
const isDark = computed(() => t.value.defaultMode === "dark");
const colors = computed(() => (isDark.value ? t.value.dark : t.value.light));

const lineColor = computed(() => (isDark.value ? "rgba(255, 255, 255, 0.18)" : "rgba(17, 19, 23, 0.10)"));

const rootStyle = computed(() => ({
  background:
    t.value.background === "plain"
      ? colors.value.bgBottom
      : `linear-gradient(160deg, ${colors.value.bgTop}, ${colors.value.bgBottom})`,
}));

const patternStyle = computed(() => {
  if (t.value.background === "grid") {
    return {
      backgroundImage: `repeating-linear-gradient(0deg, transparent 0 11px, ${lineColor.value} 11px 12px), repeating-linear-gradient(90deg, transparent 0 11px, ${lineColor.value} 11px 12px)`,
    };
  }
  if (t.value.background === "dots") {
    return {
      backgroundImage: `radial-gradient(${lineColor.value} 1px, transparent 1.2px)`,
      backgroundSize: "10px 10px",
    };
  }
  return {};
});

const cols = computed(() => (t.value.columns === 0 ? 5 : t.value.columns));
const gap = computed(
  () => ({ compact: "3px", normal: "4px", cozy: "5px" } as Record<string, string>)[t.value.density] || "4px"
);
const radius = computed(
  () => ({ none: "0px", sm: "3px", md: "5px", lg: "8px" } as Record<string, string>)[t.value.radius] || "5px"
);

const cardStyle = computed(() => {
  const soft = isDark.value ? "rgba(255, 255, 255, 0.09)" : "rgba(17, 19, 23, 0.05)";
  const solid = isDark.value ? "rgba(255, 255, 255, 0.16)" : "rgba(255, 255, 255, 0.96)";
  let background = soft;
  let borderColor = "transparent";
  let boxShadow = "none";
  if (t.value.card === "outline") {
    background = "transparent";
    borderColor = lineColor.value;
  } else if (t.value.card === "solid") {
    background = solid;
    borderColor = isDark.value ? "rgba(255, 255, 255, 0.16)" : "rgba(17, 19, 23, 0.14)";
    boxShadow = isDark.value ? "none" : "0 1px 2px rgba(15, 23, 42, 0.06)";
  } else if (t.value.card === "ghost") {
    background = "transparent";
    borderColor = "transparent";
  } else if (t.value.card === "glass") {
    background = isDark.value ? "rgba(255, 255, 255, 0.14)" : "rgba(255, 255, 255, 0.56)";
    borderColor = "rgba(255, 255, 255, 0.55)";
    boxShadow = "inset 0 1px 1px rgba(255, 255, 255, 0.65), inset 0 -1px 1px rgba(255, 255, 255, 0.2), 0 5px 12px -8px rgba(15, 23, 42, 0.45)";
  }
  return {
    background,
    borderColor,
    borderRadius: radius.value,
    boxShadow,
  };
});

// 4 行卡片：小尺寸模板卡会自然裁出半截，大尺寸设计缩略图能填满预览区
const cardCount = computed(() => cols.value * 4);
const brandStyle = computed(() => ({ background: colors.value.accent }));
const pillStyle = computed(() => ({
  borderColor: lineColor.value,
  background: isDark.value ? "rgba(255, 255, 255, 0.06)" : "rgba(255, 255, 255, 0.7)",
}));
</script>

<template>
  <div
    class="nav-design-thumb"
    :data-mode="isDark ? 'dark' : 'light'"
    :style="rootStyle"
    aria-hidden="true"
  >
    <div class="nav-design-thumb-pattern" :style="patternStyle"></div>
    <div class="nav-design-thumb-top">
      <span class="nav-design-thumb-brand" :style="brandStyle"></span>
      <span class="nav-design-thumb-pill" :style="pillStyle"></span>
    </div>
    <div
      class="nav-design-thumb-grid"
      :style="{ gap, gridTemplateColumns: `repeat(${cols}, minmax(0, 1fr))` }"
    >
      <span v-for="n in cardCount" :key="n" class="nav-design-thumb-card" :style="cardStyle"></span>
    </div>
  </div>
</template>
