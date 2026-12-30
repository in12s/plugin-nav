<script setup lang="ts">
/**
 * 主题「模式与开关」控件：启用动效、减弱动态效果。
 * 被页面设计工作室「配置」分区使用；直接修改传入的 theme 对象并触发 dirty（工作室收到后直接保存，无需再点顶部「保存」）。
 * 默认深浅由模板/样式参数决定，访客切换样式只保存在自己的浏览器中，因此这里不再提供
 * 「默认深浅」与「允许访客覆盖配色」开关；搜索框显示与否不再提供开关（showSearch 字段保留以兼容旧数据与 AI 主题）。
 */
import { VSwitch } from "@halo-dev/components";
import type { NavTheme } from "@/types/nav";

const props = defineProps<{ theme: NavTheme }>();
const emit = defineEmits<{ (e: "dirty"): void }>();

function setMotion(v: boolean) {
  props.theme.motion = v;
  props.theme.preset = "custom";
  emit("dirty");
}
function setReduceMotion(v: boolean) {
  props.theme.reduceMotion = v;
  props.theme.preset = "custom";
  emit("dirty");
}
</script>

<template>
  <div class="nav-theme-switches">
    <div class="nav-switch-row">
      <div class="nav-switch-text">
        <span class="nav-switch-title">启用动效</span>
        <span class="nav-hint">关闭后卡片 hover 位移、淡入与过渡动画全部停用；系统开启「减少动态效果」时同样会停用。切换后自动保存。</span>
      </div>
      <VSwitch :model-value="theme.motion" aria-label="启用动效" @update:model-value="setMotion" />
    </div>
    <div class="nav-switch-row">
      <div class="nav-switch-text">
        <span class="nav-switch-title">减弱动态效果</span>
        <span class="nav-hint">开启后保留基础的颜色与透明度过渡，但背景特效停止流动、卡片悬停不再位移、图标不再起伏跳动，同时关闭背景模糊与滤镜（更省电、进一步降低电流声）；访客系统开启「减少动态效果」时效果相同。切换后自动保存。</span>
      </div>
      <VSwitch
        :model-value="theme.reduceMotion"
        aria-label="减弱动态效果"
        @update:model-value="setReduceMotion"
      />
    </div>
    <p class="nav-hint nav-theme-rowhint nav-theme-switchhint">
      访客在导航页右上角切换已保存的设计时只保存在访客自己的浏览器中，不会改动后台启用的样式。
    </p>
  </div>
</template>
