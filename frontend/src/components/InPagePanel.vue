<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, useId } from 'vue'
import { ElButton } from 'element-plus'

const props = defineProps<{ title: string; backLabel: string; busy?: boolean; returnFocus?: HTMLElement | null }>()
defineEmits<{ back: [] }>()
const titleId = useId()
const heading = ref<HTMLElement>()
const trigger = props.returnFocus
onMounted(() => heading.value?.focus())
onUnmounted(async () => {
  await nextTick()
  if (trigger?.isConnected) {
    trigger.focus()
  }
})
</script>

<template>
  <section class="in-page-panel" :aria-labelledby="titleId" :aria-busy="busy">
    <ElButton class="in-page-back" text :disabled="busy" @click="$emit('back')">
      <svg aria-hidden="true" viewBox="0 0 24 24"><path d="m14 6-6 6 6 6M8 12h12" /></svg>
      {{ backLabel }}
    </ElButton>
    <h2 :id="titleId" ref="heading" tabindex="-1">{{ title }}</h2>
    <slot />
  </section>
</template>

<style scoped>
.in-page-panel { width: min(100%, 760px); padding-bottom: 16px; }
.in-page-back.el-button { margin: 0 0 20px; padding: 0 8px 0 0; color: var(--jl-muted); }
.in-page-back.el-button:hover { color: var(--jl-primary-strong); background: transparent; }
.in-page-back svg { width: 20px; height: 20px; margin-right: 8px; fill: none; stroke: currentColor; stroke-width: 1.6; stroke-linecap: round; stroke-linejoin: round; }
.in-page-panel h2 { margin: 0 0 24px; scroll-margin-top: 120px; font-size: 24px; line-height: 1.4; }
.in-page-panel h2:focus { outline: none; }
.in-page-panel :deep(.el-form) { margin-top: 24px; }
</style>
