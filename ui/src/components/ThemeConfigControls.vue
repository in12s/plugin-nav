<script setup lang="ts">
/**
 * 主题「配置」控件：动画速度、效果强度、入场动效。
 * 在页面设计工作室「配置」分区中使用；直接修改传入的 theme 对象并触发 dirty。
 */
import type { NavEntrance, NavFxIntensity, NavSpeed, NavTheme } from "@/types/nav";

const props = defineProps<{ theme: NavTheme }>();
const emit = defineEmits<{ (e: "dirty"): void }>();

const SPEED_OPTIONS: Array<{ id: NavSpeed; label: string }> = [
  { id: "slow", label: "舒缓" },
  { id: "normal", label: "适中" },
  { id: "fast", label: "轻快" },
];
const INTENSITY_OPTIONS: Array<{ id: NavFxIntensity; label: string; desc: string }> = [
  { id: "subtle", label: "克制", desc: "特效更淡更柔，适合极简/安静风格" },
  { id: "normal", label: "标准", desc: "默认强度" },
  { id: "bold", label: "强烈", desc: "特效更亮更浓，适合炫酷/赛博风格" },
];
const ENTRANCE_OPTIONS: Array<{ id: NavEntrance; label: string }> = [
  { id: "none", label: "无" },
  { id: "fade", label: "淡入" },
  { id: "rise", label: "上浮" },
  { id: "stagger", label: "逐项浮现" },
];

function setSpeed(v: NavSpeed) {
  props.theme.speed = v;
  props.theme.preset = "custom";
  emit("dirty");
}
function setIntensity(v: NavFxIntensity) {
  props.theme.fxIntensity = v;
  props.theme.preset = "custom";
  emit("dirty");
}
function setEntrance(v: NavEntrance) {
  props.theme.entrance = v;
  props.theme.preset = "custom";
  emit("dirty");
}
</script>

<template>
  <div class="nav-theme-effects nav-theme-configs">
    <section class="nav-theme-effectsec" aria-label="动画速度">
      <div class="nav-theme-row">
        <span class="nav-theme-rowtitle">动画速度</span>
        <div class="nav-theme-seg" role="group" aria-label="动画速度">
          <button
            v-for="sp in SPEED_OPTIONS"
            :key="sp.id"
            type="button"
            class="nav-theme-segbtn"
            :class="{ 'is-on': theme.speed === sp.id }"
            :aria-pressed="theme.speed === sp.id"
            @click="setSpeed(sp.id)"
          >
            {{ sp.label }}
          </button>
        </div>
      </div>
      <p class="nav-hint">同时影响背景特效、悬停过渡与交互动画；系统开启「减少动态效果」时所有动画自动关闭。</p>
    </section>

    <section class="nav-theme-effectsec" aria-label="效果强度">
      <div class="nav-theme-row">
        <span class="nav-theme-rowtitle">效果强度</span>
        <div class="nav-theme-seg" role="group" aria-label="效果强度">
          <button
            v-for="it in INTENSITY_OPTIONS"
            :key="it.id"
            type="button"
            class="nav-theme-segbtn"
            :class="{ 'is-on': theme.fxIntensity === it.id }"
            :aria-pressed="theme.fxIntensity === it.id"
            :title="it.desc"
            @click="setIntensity(it.id)"
          >
            {{ it.label }}
          </button>
        </div>
      </div>
      <p class="nav-hint">缩放背景特效与交互的亮度、饱和度与光晕：极简 / 安静风格选「克制」，科技 / 赛博风格选「强烈」。</p>
    </section>

    <section class="nav-theme-effectsec" aria-label="入场动效">
      <div class="nav-theme-row">
        <span class="nav-theme-rowtitle">入场动效</span>
        <div class="nav-theme-seg" role="group" aria-label="入场动效">
          <button
            v-for="en in ENTRANCE_OPTIONS"
            :key="en.id"
            type="button"
            class="nav-theme-segbtn"
            :class="{ 'is-on': theme.entrance === en.id }"
            :aria-pressed="theme.entrance === en.id"
            @click="setEntrance(en.id)"
          >
            {{ en.label }}
          </button>
        </div>
      </div>
      <p class="nav-hint">页面载入时卡片播放一次；关闭「启用动效」或开启「减弱动态效果」时不播放。</p>
    </section>
  </div>
</template>
