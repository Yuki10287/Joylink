<script setup lang="ts">
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { onMounted, onUnmounted, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useSessionStore } from './stores/session'
import { SiteView, UserRole } from './domain/enums'
const session = useSessionStore()
const router = useRouter()
watch(
  [() => session.currentUser?.role, () => session.expired, () => session.authChecking],
  ([role, expired, checking]) => {
    if (checking) return
    const route = router.currentRoute.value
    if (expired) void router.replace({ name: SiteView.ACCOUNT })
    else if (route.meta.admin && role !== UserRole.ADMIN)
      void router.replace({ name: role ? SiteView.CATALOG : SiteView.ACCOUNT })
    else if (role === UserRole.ADMIN && (route.meta.customerOnly || route.name === SiteView.ACCOUNT))
      void router.replace({ name: SiteView.ADMIN })
  },
)
onMounted(() => {
  void session.ensureLoaded()
})
onUnmounted(() => session.unsubscribe())
</script>
<template>
  <ElConfigProvider :locale="zhCn" size="large"><RouterView /></ElConfigProvider>
</template>
