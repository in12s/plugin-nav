<script setup lang="ts">
/**
 * 侧边栏菜单图标：指南针（外圈 + 双色指针 + 圆心），与插件 Logo（src/main/resources/logo.png）同一造型。
 * 用内联 SVG 而不是外链图片，尺寸随字号缩放并自动继承 Console 的 currentColor。
 */
withDefaults(defineProps<{ size?: string | number }>(), { size: '1.35em' })
</script>

<template>
  <svg
    :width="size"
    :height="size"
    viewBox="12 12 40 40"
    fill="none"
    xmlns="http://www.w3.org/2000/svg"
    aria-hidden="true"
  >
    <!-- 指南针外圈 -->
    <circle
      cx="32"
      cy="32"
      r="15.25"
      fill="none"
      stroke="currentColor"
      stroke-width="3.75"
    />
    <!-- 指针上半段（指向东北） -->
    <path d="M42.25 21.75 34.25 34.25 29.75 29.75 Z" fill="currentColor" />
    <!-- 指针下半段（指向西南，半透明形成双色） -->
    <path d="M21.75 42.25 34.25 34.25 29.75 29.75 Z" fill="currentColor" fill-opacity="0.55" />
    <!-- 圆心 -->
    <circle cx="32" cy="32" r="2.6" fill="none" stroke="currentColor" stroke-width="2.6" />
  </svg>
</template>
