<script setup lang="ts">
import SiteShell from './SiteShell.vue'
</script>
<template>
 <SiteShell>
  <RouterView v-slot="{ Component }">
   <KeepAlive><component :is="Component" /></KeepAlive>
  </RouterView>
 </SiteShell>
</template>
