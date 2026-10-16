<script setup lang="ts">
import { ElImage } from 'element-plus'
defineProps<{ src: string; name: string }>()
</script>

<template>
  <div class="cover-frame">
    <ElImage v-if="src" :src="src" :alt="`${name}封面`" fit="contain" loading="lazy">
      <template #error><span class="cover-placeholder">封面加载失败</span></template>
    </ElImage>
    <span v-else class="cover-placeholder">暂无封面</span>
  </div>
</template>

<style scoped>
.el-image {
  width: 100%;
  height: 100%;
  display: block;
}
</style>
