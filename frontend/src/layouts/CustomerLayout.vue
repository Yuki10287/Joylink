<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { storeToRefs } from 'pinia'
import { useSessionStore } from '../stores/session'
import { useCartStore } from '../stores/cart'
import { SiteView, UserRole, viewTitles } from '../domain/enums'

const { currentUser } = storeToRefs(useSessionStore())
const { cartItemCount } = storeToRefs(useCartStore())
const route = useRoute()
const mainContent = ref<HTMLElement | null>(null)
const activeView = computed(
  () => Object.values(SiteView).find((view) => view === route.name) ?? SiteView.CATALOG,
)
const isAdmin = computed(() => currentUser.value?.role === UserRole.ADMIN)
const isWorkspace = computed(() => activeView.value !== SiteView.HOME && activeView.value !== SiteView.CATALOG && activeView.value !== SiteView.GAME_DETAIL)
</script>

<template>
  <div class="joylink-site customer-site">
    <a class="skip-link" href="#main-content" @click.prevent="mainContent?.focus()">跳到主要内容</a>
    <header class="site-header">
      <div class="site-header-inner">
        <RouterLink class="site-logo" :to="{ name: SiteView.HOME }" aria-label="JoyLink 首页">
          <span class="logo-mark" aria-hidden="true">J<span>•</span></span
          >JoyLink
          <span class="logo-caption"
            ><span class="console-accent" aria-hidden="true"></span>卡带租赁</span
          >
        </RouterLink>
        <nav class="site-nav" aria-label="顾客端导航">
          <RouterLink :to="{ name: SiteView.HOME }">首页</RouterLink>
          <RouterLink :to="{ name: SiteView.CATALOG }" :class="{ 'is-current': activeView === SiteView.GAME_DETAIL }">卡带库</RouterLink>
          <template v-if="!isAdmin">
            <RouterLink :to="{ name: SiteView.CART }"
              >租赁车<span v-if="cartItemCount" class="nav-count">{{
                cartItemCount
              }}</span></RouterLink
            >
            <RouterLink :to="{ name: SiteView.ORDERS }">我的订单</RouterLink>
          </template>
        </nav>
        <RouterLink v-if="isAdmin" class="account-link" :to="{ name: SiteView.ADMIN }"
          >进入管理后台 ↗</RouterLink
        >
        <RouterLink v-else-if="currentUser" class="account-link" :to="{ name: SiteView.ACCOUNT }">
          <span class="account-dot" aria-hidden="true"></span
          ><span class="account-name">{{ currentUser.nickname }}</span>
        </RouterLink>
        <RouterLink v-else class="login-link" :to="{ name: SiteView.LOGIN }">登录</RouterLink>
      </div>
    </header>
    <main
      id="main-content"
      ref="mainContent"
      tabindex="-1"
      class="catalog-shell"
      :class="{ 'customer-workspace': isWorkspace }"
    >
      <header v-if="activeView === SiteView.ACCOUNT" class="page-heading">
        <h1>{{ viewTitles[activeView] }}</h1>
        <RouterLink :to="{ name: SiteView.CATALOG }">← 继续挑选卡带</RouterLink>
      </header>
      <h1 v-else-if="isWorkspace" class="workspace-title">{{ viewTitles[activeView] }}</h1>
      <RouterView v-slot="{ Component }">
        <KeepAlive><component :is="Component" /></KeepAlive>
      </RouterView>
    </main>
  </div>
</template>

<style scoped>
.workspace-title {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
  border: 0;
}
</style>
