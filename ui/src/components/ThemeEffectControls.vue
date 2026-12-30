<script setup lang="ts">
/**
 * 主题「效果」控件：背景特效（静态 / 动态）、交互样式。
 * 在页面设计工作室「效果」分区中使用；直接修改传入的 theme 对象并触发 dirty。
 * 动画速度、效果强度、入场动效已迁至「配置」分区的 ThemeConfigControls。
 */
import type { NavEffectBg, NavInteractive, NavTheme } from "@/types/nav";

const props = defineProps<{ theme: NavTheme }>();
const emit = defineEmits<{ (e: "dirty"): void }>();

const EFFECT_OPTIONS: Array<{
  id: NavEffectBg;
  label: string;
  kind: "静态" | "动态";
  desc: string;
}> = [
  { id: "none", label: "无", kind: "静态", desc: "只保留基础背景" },
  { id: "mesh", label: "弥散光晕", kind: "静态", desc: "多层柔和光晕铺底" },
  { id: "bokeh", label: "光斑", kind: "静态", desc: "半透明散景光斑" },
  { id: "vignette", label: "暗角聚光", kind: "静态", desc: "四周压暗、中央提亮" },
  { id: "flow", label: "流动渐变", kind: "动态", desc: "渐变缓慢流动" },
  { id: "blobs", label: "漂浮光斑", kind: "动态", desc: "光斑缓慢漂浮缩放" },
  { id: "aurora", label: "极光", kind: "动态", desc: "极光色带轻轻摆动" },
  { id: "particles", label: "粒子", kind: "动态", desc: "细微粒子缓缓上升" },
  { id: "laser", label: "激光扫过", kind: "动态", desc: "斜向柔光束幕连续扫过，边缘羽化、中间带亮芯，科技/赛博首选" },
  { id: "gridpulse", label: "网格脉冲", kind: "动态", desc: "科技网格配扩散光波" },
  { id: "scan", label: "扫描线", kind: "动态", desc: "细亮线自上而下扫过" },
  { id: "meteor", label: "流星", kind: "动态", desc: "短拖尾流星间歇划过，夜空/梦幻" },
];
const INTERACTIVE_OPTIONS: Array<{ id: NavInteractive; label: string; desc: string }> = [
  { id: "none", label: "无", desc: "仅保留基础悬停反馈" },
  { id: "lift", label: "图标起伏", desc: "悬停导航图标时上下起伏，卡片轻微上浮" },
  { id: "spotlight", label: "指针高亮", desc: "鼠标在卡片上移动时，高亮跟随指针位置" },
  { id: "glow", label: "悬停发光", desc: "悬停时卡片与图标浮现主色辉光" },
  { id: "sheen", label: "悬停扫光", desc: "悬停时一道高光斜向掠过卡片" },
  { id: "borderflow", label: "流光描边", desc: "主色流光沿卡片边框缓慢环绕" },
  { id: "tilt", label: "3D 倾斜", desc: "悬停时卡片随指针位置轻微透视倾斜" },
  { id: "neon", label: "霓虹描边", desc: "常驻主色霓虹细边，悬停时呼吸增强" },
];

function setEffectBg(v: NavEffectBg) {
  props.theme.effectBg = v;
  props.theme.preset = "custom";
  emit("dirty");
}
function setInteractive(v: NavInteractive) {
  props.theme.interactive = v;
  props.theme.preset = "custom";
  emit("dirty");
}
</script>

<template>
  <div class="nav-theme-effects">
    <section class="nav-theme-effectsec" aria-label="背景">
      <div class="nav-theme-effecthead">
        <span class="nav-theme-rowtitle">背景</span>
        <span class="nav-hint">在基础背景上叠加的静态 / 动态背景特效</span>
      </div>
      <div class="nav-fx-grid" role="group" aria-label="背景效果">
        <button
          v-for="e in EFFECT_OPTIONS"
          :key="e.id"
          type="button"
          class="nav-fx-card"
          :class="{ 'is-on': theme.effectBg === e.id }"
          :aria-pressed="theme.effectBg === e.id"
          :title="e.desc"
          @click="setEffectBg(e.id)"
        >
          <span class="nav-fx-prev" :data-fx="e.id" aria-hidden="true"><i></i><i></i><i></i></span>
          <span class="nav-fx-meta">
            <span class="nav-fx-name">{{ e.label }}</span>
            <span class="nav-fx-tag" :class="`is-${e.kind === '动态' ? 'dyn' : 'static'}`">{{ e.kind }}</span>
          </span>
        </button>
      </div>
      <p class="nav-hint">静态特效只剩一次绘制、不产生动画开销，也不随动画开关变化；动态特效靠位移 / 透明度 / 渐变动画实现（不用滤镜模糊），会随「配置」中的「动画速度」「效果强度」调整，关闭「启用动效」或系统开启「减少动态效果」时自动静止并停用滤镜。</p>
    </section>

    <section class="nav-theme-effectsec" aria-label="交互">
      <div class="nav-theme-effecthead">
        <span class="nav-theme-rowtitle">交互</span>
        <span class="nav-hint">鼠标悬停或移动时的反馈样式</span>
      </div>
      <div class="nav-inter-grid" role="group" aria-label="交互样式">
        <button
          v-for="it in INTERACTIVE_OPTIONS"
          :key="it.id"
          type="button"
          class="nav-inter-card"
          :class="{ 'is-on': theme.interactive === it.id }"
          :aria-pressed="theme.interactive === it.id"
          @click="setInteractive(it.id)"
        >
          <span class="nav-inter-name">{{ it.label }}</span>
          <span class="nav-inter-desc">{{ it.desc }}</span>
        </button>
      </div>
      <p class="nav-hint">交互样式在桌面端（鼠标 / 触控板）悬停时生效，触屏设备不受影响；「3D 倾斜」会随指针在卡片内的位置变化。</p>
    </section>
  </div>
</template>
