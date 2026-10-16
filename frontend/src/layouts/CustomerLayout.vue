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
const isWorkspace = computed(() => activeView.value !== SiteView.HOME && activeView.value !== SiteView.CATALOG)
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
      <header v-if="isWorkspace" class="page-heading">
        <h1>{{ viewTitles[activeView] }}</h1>
        <RouterLink :to="{ name: SiteView.CATALOG }">← 继续挑选卡带</RouterLink>
      </header>
      <RouterView v-slot="{ Component }">
        <KeepAlive><component :is="Component" /></KeepAlive>
      </RouterView>
    </main>
    <footer class="site-footer">
      <RouterLink class="footer-brand" :to="{ name: SiteView.HOME }"
        >JoyLink<span>让好游戏，连接下一份快乐。</span></RouterLink
      >
      <p>Switch 卡带租赁平台 · 课程项目</p>
      <RouterLink v-if="isAdmin" :to="{ name: SiteView.ADMIN }">管理后台 ↗</RouterLink>
      <RouterLink v-else :to="{ name: currentUser ? SiteView.ACCOUNT : SiteView.LOGIN }">{{
        currentUser ? '账户与收货地址 ↗' : '登录账户 ↗'
      }}</RouterLink>
    </footer>
  </div>
</template>
