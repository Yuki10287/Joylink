<script setup lang="ts">
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { onMounted, onUnmounted, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useSessionStore } from './stores/session'
import { SiteView, UserRole } from './domain/enums'
const session = useSessionStore()
const router = useRouter()
watch(() => session.expired, expired => { if (expired) void router.push({ name: SiteView.ACCOUNT }) })
watch(() => session.currentUser?.role, role => {
 if (router.currentRoute.value.meta.admin && role !== UserRole.ADMIN && !session.authChecking) void router.replace({ name: SiteView.CATALOG })
})
onMounted(() => { void session.ensureLoaded() })
onUnmounted(() => session.unsubscribe())
</script>
<template><ElConfigProvider :locale="zhCn" size="large"><RouterView /></ElConfigProvider></template>
