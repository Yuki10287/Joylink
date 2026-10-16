<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { storeToRefs } from 'pinia'
import { useSessionStore } from '../stores/session'
import { useCartStore } from '../stores/cart'
import { SiteView, UserRole, viewTitles } from '../domain/enums'

const { currentUser, authChecking } = storeToRefs(useSessionStore())
const { cartItemCount } = storeToRefs(useCartStore())
const route = useRoute()
const mainContent = ref<HTMLElement | null>(null)
const activeView = computed(
  () => Object.values(SiteView).find((view) => view === route.name) ?? SiteView.CATALOG,
)
const isAdmin = computed(() => currentUser.value?.role === UserRole.ADMIN)
</script>

<template>
  <div class="joylink-site customer-site">
    <a class="skip-link" href="#main-content" @click.prevent="mainContent?.focus()">跳到主要内容</a>
    <header class="site-header">
      <div class="site-header-inner">
        <RouterLink class="site-logo" :to="{ name: SiteView.CATALOG }" aria-label="JoyLink 首页">
          <span class="logo-mark" aria-hidden="true">J<span>•</span></span
          >JoyLink
          <span class="logo-caption"
            ><span class="console-accent" aria-hidden="true"></span>卡带租赁</span
          >
        </RouterLink>
        <nav class="site-nav" aria-label="顾客端导航">
          <RouterLink :to="{ name: SiteView.CATALOG }">卡带库</RouterLink>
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
        <RouterLink v-else class="account-link" :to="{ name: SiteView.ACCOUNT }">
          <span class="account-dot" aria-hidden="true"></span
          ><span class="account-name">{{
            authChecking ? '账户' : currentUser ? currentUser.nickname : '登录 / 注册'
          }}</span>
        </RouterLink>
      </div>
    </header>
    <main
      id="main-content"
      ref="mainContent"
      tabindex="-1"
      class="catalog-shell"
      :class="{ 'customer-workspace': activeView !== SiteView.CATALOG }"
    >
      <header v-if="activeView !== SiteView.CATALOG" class="page-heading">
        <h1>{{ viewTitles[activeView] }}</h1>
        <RouterLink :to="{ name: SiteView.CATALOG }">← 继续挑选卡带</RouterLink>
      </header>
      <div
        v-if="
          !currentUser && !authChecking && [SiteView.CART, SiteView.ORDERS].includes(activeView)
        "
        class="signin-prompt"
      >
        <p>登录后，把想玩的卡带和租赁记录留在这里。</p>
        <RouterLink :to="{ name: SiteView.ACCOUNT }" class="hero-cta">登录 / 注册 →</RouterLink>
      </div>
      <RouterView v-slot="{ Component }">
        <KeepAlive><component :is="Component" /></KeepAlive>
      </RouterView>
    </main>
    <footer class="site-footer">
      <RouterLink class="footer-brand" :to="{ name: SiteView.CATALOG }"
        >JoyLink<span>让好游戏，连接下一份快乐。</span></RouterLink
      >
      <p>Switch 卡带租赁平台 · 课程项目</p>
      <RouterLink v-if="isAdmin" :to="{ name: SiteView.ADMIN }">管理后台 ↗</RouterLink>
      <RouterLink v-else :to="{ name: SiteView.ACCOUNT }">账户与收货地址 ↗</RouterLink>
    </footer>
  </div>
</template>
