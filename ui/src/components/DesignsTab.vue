<script setup lang="ts">
/**
 * 「页面设计」标签页（内嵌在网址导航后台，位于「配置」右侧）：
 * - 与「站点」「配置」统一使用 VCard 容器（页面设计 / 选择一个模板）与同一套圆角、标题字号和内边距。
 * - 页面设计：展示用户保存的设计；没有设计时提示从下方模板开始。卡片可进入设计工作室、启用、复制、删除。
 * - 选择一个模板：6 个预制模板 + 空白设计，点击进入设计工作室（保存后才写入配置）。
 * 设计的启用/复制/删除在操作后立即写入配置并落库（emit dirty + save-now），无需再点底部「保存」；
 * 「页面设计」标签页本身不显示底部保存栏（保存逻辑由父级 NavAdminView 统一处理并提示「已保存」）。
 */
import { computed, ref } from "vue";
import { useRouter } from "vue-router";
import { Dialog, Toast, VButton, VCard } from "@halo-dev/components";
import type { NavDesign, NavSpec } from "@/types/nav";
import {
  MAX_DESIGNS,
  cloneDesign,
  copyDesignName,
  designStarters,
  newDesignId,
  relativeTime,
  validateDesignMeta,
} from "@/utils/designs";
import { normalizeTheme } from "@/utils/theme";
import NavIcon from "@/components/NavIcon.vue";
import DesignThumb from "@/components/DesignThumb.vue";

const props = defineProps<{ spec: NavSpec }>();
const emit = defineEmits<{ (e: "dirty"): void; (e: "save-now", message?: string): void }>();

const router = useRouter();
const starters = designStarters();
const busyId = ref("");

const designs = computed(() => props.spec.settings.designs ?? []);
const activeDesignId = computed(() => props.spec.settings.activeDesignId ?? "");

/** 立即保存（由父级 NavAdminView.save 执行并弹出「已保存」类提示）。 */
function saveNow(message?: string) {
  emit("dirty");
  emit("save-now", message);
}

function createDesign() {
  void router.push({ name: "NavDesignNew", query: { template: "blank" } });
}

function pickTemplate(id: string) {
  void router.push({ name: "NavDesignNew", query: { template: id } });
}

function editDesign(d: NavDesign) {
  void router.push({ name: "NavDesignEdit", params: { id: d.id } });
}

function enableDesign(d: NavDesign) {
  if (busyId.value || activeDesignId.value === d.id) return;
  busyId.value = `enable:${d.id}`;
  try {
    const target = props.spec.settings.designs.find((x) => x.id === d.id);
    if (!target) {
      Toast.error("设计已不存在，请重新加载后重试");
      return;
    }
    props.spec.settings.theme = normalizeTheme(JSON.parse(JSON.stringify(target.theme)));
    props.spec.settings.activeDesignId = target.id;
    saveNow(`已启用「${d.name}」`);
  } finally {
    busyId.value = "";
  }
}

function copyDesign(d: NavDesign) {
  if (busyId.value) return;
  busyId.value = `copy:${d.id}`;
  try {
    if (props.spec.settings.designs.length >= MAX_DESIGNS) {
      Toast.error(`页面设计最多 ${MAX_DESIGNS} 个`);
      return;
    }
    const src = props.spec.settings.designs.find((x) => x.id === d.id);
    if (!src) {
      Toast.error("设计已不存在，请重新加载后重试");
      return;
    }
    const copy = cloneDesign(src);
    let tries = 0;
    do {
      copy.id = newDesignId();
      tries += 1;
    } while (props.spec.settings.designs.some((x) => x.id === copy.id) && tries < 20);
    copy.name = copyDesignName(src.name);
    copy.updatedAt = new Date().toISOString();
    props.spec.settings.designs.push(copy);
    saveNow(`已复制为「${copy.name}」`);
  } finally {
    busyId.value = "";
  }
}

function removeDesign(d: NavDesign) {
  if (busyId.value) return;
  const active = activeDesignId.value === d.id;
  Dialog.warning({
    title: `删除设计「${d.name}」？`,
    description: active
      ? "这是正在使用的设计：删除后站点当前外观保持不变，但不再关联到页面设计。此操作无法撤销。"
      : "删除后该设计无法恢复，此操作无法撤销。",
    confirmType: "danger",
    confirmText: "删除",
    cancelText: "取消",
    onConfirm() {
      const index = props.spec.settings.designs.findIndex((x) => x.id === d.id);
      if (index < 0) {
        Toast.error("设计已不存在，请重新加载后重试");
        return;
      }
      props.spec.settings.designs.splice(index, 1);
      if (props.spec.settings.activeDesignId === d.id) props.spec.settings.activeDesignId = "";
      saveNow("设计已删除");
    },
  });
}

function validateDraftMeta(d: NavDesign): string {
  return validateDesignMeta(d.name, d.description);
}
</script>

<template>
  <div class="nav-designs">
    <!-- 页面设计（用户保存的设计） -->
    <VCard title="页面设计" class="nav-designs-saved">
      <template #actions>
        <span v-if="designs.length" class="nav-designs-count">{{ designs.length }} 个设计</span>
        <VButton size="sm" type="primary" @click="createDesign">
          <template #icon><NavIcon name="plus" /></template>
          新建设计
        </VButton>
      </template>
      <p class="nav-card-desc nav-designs-sub">
        设计保存在导航配置中。点击设计进入设计工作室，用 AI（站点设计与页面设计）、布局、效果与样式调整外观与站点内容；点「启用」后前台导航页立即使用该设计，访客也可以在导航页右上角调色板中切换已保存的设计（仅保存在访客自己的浏览器）。
      </p>

      <div v-if="!designs.length" class="nav-design-empty" role="status">
        <span class="nav-design-empty-ic"><NavIcon name="layout" /></span>
        <h3>还没有页面设计</h3>
        <p>当前使用站点默认样式。从下方选择一个模板开始，或点右上角「新建设计」新建一个空白设计。</p>
      </div>

      <div v-else class="nav-design-grid">
        <article
          v-for="d in designs"
          :key="d.id"
          class="nav-design-card"
          :class="{ 'is-active': activeDesignId === d.id }"
          tabindex="0"
          role="button"
          :aria-label="`编辑页面设计 ${d.name}`"
          @click="editDesign(d)"
          @keydown.enter.prevent="editDesign(d)"
        >
          <div class="nav-design-cardthumb">
            <DesignThumb :theme="d.theme" />
            <span class="nav-design-cardhover">
              <NavIcon name="edit" />
              打开设计工作室
            </span>
          </div>
          <div class="nav-design-cardmeta">
            <div class="nav-design-cardhead">
              <strong class="nav-design-cardname">{{ d.name }}</strong>
              <span v-if="activeDesignId === d.id" class="nav-tag nav-tag--def">使用中</span>
            </div>
            <p class="nav-design-carddesc">{{ d.description || "未填写设计说明。" }}</p>
            <span class="nav-design-cardtime">
              {{ relativeTime(d.updatedAt) ? `更新于 ${relativeTime(d.updatedAt)}` : "尚未记录更新时间" }}
            </span>
          </div>
          <div class="nav-design-cardacts" @click.stop @keydown.stop>
            <VButton size="sm" type="primary" :disabled="!!busyId" @click="editDesign(d)">
              <template #icon><NavIcon name="edit" /></template>
              编辑
            </VButton>
            <VButton
              v-if="activeDesignId !== d.id"
              size="sm"
              :loading="busyId === `enable:${d.id}`"
              :disabled="!!busyId"
              @click="enableDesign(d)"
            >
              <template #icon><NavIcon name="check" /></template>
              启用
            </VButton>
            <VButton size="sm" :loading="busyId === `copy:${d.id}`" :disabled="!!busyId" @click="copyDesign(d)">
              <template #icon><NavIcon name="copy" /></template>
              复制
            </VButton>
            <VButton size="sm" :disabled="!!busyId" @click="removeDesign(d)">
              <template #icon><NavIcon name="trash" /></template>
              删除
            </VButton>
          </div>
          <span v-if="validateDraftMeta(d)" class="nav-hint nav-design-cardwarn">{{ validateDraftMeta(d) }}</span>
        </article>
      </div>
    </VCard>

    <!-- 选择一个模板（预制起点） -->
    <VCard title="选择一个模板" class="nav-designs-starters">
      <p class="nav-card-desc nav-designs-sub">
        6 套风格差异明显的起点 + 空白设计；点击进入设计工作室，保存后才会写入页面设计，进入后仍可逐项调整。
      </p>
      <div class="nav-template-grid">
        <button
          v-for="t in starters"
          :key="t.id"
          type="button"
          class="nav-template-card"
          :class="{ 'is-blank': t.id === 'blank' }"
          :title="t.description"
          @click="pickTemplate(t.id)"
        >
          <DesignThumb :theme="t.theme" />
          <span class="nav-template-name">{{ t.name }}</span>
          <span class="nav-template-desc">{{ t.description }}</span>
        </button>
      </div>
    </VCard>
  </div>
</template>
