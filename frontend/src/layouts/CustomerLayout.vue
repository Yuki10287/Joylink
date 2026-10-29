<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { storeToRefs } from 'pinia'
import { ElDrawer } from 'element-plus'
import { useSessionStore } from '../stores/session'
import { useCartStore } from '../stores/cart'
import { SiteView, UserRole } from '../domain/enums'
import SiteIcon from '../components/SiteIcon.vue'
import CartView from '../views/cart/CartView.vue'
import RentalNotes from '../components/RentalNotes.vue'
import '../customer-layout.css'

const session = useSessionStore()
const { currentUser } = storeToRefs(session)
const cartStore = useCartStore()
const { cartItemCount, drawerOpen } = storeToRefs(cartStore)
const route = useRoute(), router = useRouter()
const mainContent = ref<HTMLElement | null>(null)
const notesOpen = ref(false)
const isAdmin = computed(() => currentUser.value?.role === UserRole.ADMIN)
const isMine = computed(() => route.name === SiteView.ACCOUNT || route.name === SiteView.ORDERS)
const isWorkspace = computed(() => ![SiteView.HOME, SiteView.CATALOG, SiteView.GAME_DETAIL].includes(route.name as SiteView))
async function openCart() {
  await session.ensureLoaded()
  if (!currentUser.value) {
    await router.push({ name: SiteView.LOGIN, query: { redirect: route.fullPath } })
    return
  }
  if (isAdmin.value) return
  drawerOpen.value = true
  void cartStore.loadCart({ silent: true })
}
watch(() => route.fullPath, () => { drawerOpen.value = false; notesOpen.value = false })
</script>
<template>
  <div class="joylink-site customer-site customer-layout">
    <a class="skip-link" href="#main-content" @click.prevent="mainContent?.focus()">跳到主要内容</a>
    <header class="site-header"><div class="site-header-inner">
      <RouterLink class="site-logo" :to="{ name: SiteView.HOME }" aria-label="JoyLink 首页">
        <span class="logo-mark" aria-hidden="true">J<span>•</span></span>JoyLink
        <span class="logo-caption"><span class="console-accent" aria-hidden="true"></span>卡带租赁</span>
      </RouterLink>
      <div class="header-actions">
        <button class="rental-notes-link" type="button" @click="notesOpen = true"><SiteIcon name="help" />租赁须知</button>
        <RouterLink v-if="isAdmin" class="account-link" :to="{ name: SiteView.ADMIN }">进入管理后台 ↗</RouterLink>
        <RouterLink v-else-if="currentUser" class="account-link" :to="{ name: SiteView.ACCOUNT }"><span class="account-dot" aria-hidden="true"></span><span class="account-name">{{ currentUser.nickname }}</span></RouterLink>
        <RouterLink v-else class="login-link" :to="{ name: SiteView.LOGIN }">登录</RouterLink>
      </div>
    </div></header>
    <aside class="customer-rail">
      <span class="console-accent rail-brand" aria-hidden="true"></span>
      <nav class="site-nav" aria-label="顾客端导航">
        <RouterLink :to="{ name: SiteView.HOME }"><SiteIcon name="home" /><span>首页</span></RouterLink>
        <RouterLink :to="{ name: SiteView.CATALOG }" :class="{ 'is-current': route.name === SiteView.GAME_DETAIL }"><SiteIcon name="catalog" /><span>卡带库</span></RouterLink>
        <RouterLink v-if="!isAdmin" :to="{ name: SiteView.ACCOUNT }" :class="{ 'is-current': isMine }"><SiteIcon name="user" /><span>我的</span></RouterLink>
      </nav>
      <span class="rail-caption" aria-hidden="true">PLAY MORE</span>
    </aside>
    <button v-if="!isAdmin" class="cart-float" type="button" aria-label="打开租赁车" aria-haspopup="dialog" :aria-expanded="drawerOpen" @click="openCart">
      <SiteIcon name="bag" /><span class="cart-float-label">租赁车</span><span v-if="cartItemCount" class="cart-float-count" aria-live="polite">{{ cartItemCount }}</span>
    </button>
    <main id="main-content" ref="mainContent" tabindex="-1" class="catalog-shell" :class="{ 'customer-workspace': isWorkspace }">
      <RouterView v-slot="{ Component }"><KeepAlive><component :is="Component" /></KeepAlive></RouterView>
    </main>
    <ElDrawer v-model="drawerOpen" :title="cartItemCount ? `租赁车 · ${cartItemCount} 款` : '租赁车'" class="cart-drawer" size="min(620px, 100vw)" append-to-body destroy-on-close>
      <CartView v-if="drawerOpen" drawer />
    </ElDrawer>
    <ElDrawer v-model="notesOpen" title="租赁须知" size="min(480px, 100vw)" class="rental-notes-drawer" append-to-body destroy-on-close><RentalNotes /></ElDrawer>
  </div>
</template>
