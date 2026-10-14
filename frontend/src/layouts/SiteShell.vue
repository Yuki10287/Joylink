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
const activeView = computed(() => Object.values(SiteView).find(view => view === route.name) ?? SiteView.CATALOG)
</script>
<template><div class="joylink-site">
    <a class="skip-link" href="#main-content" @click.prevent="mainContent?.focus()">跳到主要内容</a>
    <header class="site-header">
      <div class="site-header-inner">
        <a class="site-logo" href="#/catalog" aria-label="JoyLink 首页"><span class="logo-mark" aria-hidden="true">J<span>•</span></span>JoyLink<span class="logo-caption">卡带租赁</span></a>
        <nav class="site-nav" aria-label="主导航">
          <a href="#/catalog" :aria-current="activeView === SiteView.CATALOG ? 'page' : undefined">卡带库</a>
          <a href="#/cart" :aria-current="activeView === SiteView.CART ? 'page' : undefined">租赁车<span v-if="cartItemCount" class="nav-count">{{ cartItemCount }}</span></a>
          <a href="#/orders" :aria-current="activeView === SiteView.ORDERS ? 'page' : undefined">我的订单</a>
          <a v-if="currentUser?.role === UserRole.ADMIN" href="#/admin" :aria-current="activeView === SiteView.ADMIN ? 'page' : undefined">管理后台</a>
        </nav>
        <a class="account-link" href="#/account" :aria-current="activeView === SiteView.ACCOUNT ? 'page' : undefined"><span class="account-dot" aria-hidden="true"></span>{{ authChecking ? '账户' : currentUser ? currentUser.nickname : '登录 / 注册' }}</a>
      </div>
    </header>
    <main id="main-content" ref="mainContent" tabindex="-1" class="catalog-shell">
    <header v-if="activeView !== SiteView.CATALOG" class="page-heading"><p class="eyebrow">JOYLINK / {{ activeView.toUpperCase() }}</p><h1>{{ viewTitles[activeView] }}</h1><a href="#/catalog">← 继续挑选卡带</a></header>
    <div v-if="!currentUser && !authChecking && [SiteView.CART, SiteView.ORDERS].includes(activeView)" class="signin-prompt"><p>登录后，把想玩的卡带和租赁记录留在这里。</p><a href="#/account" class="hero-cta">登录 / 注册 →</a></div>
    <slot />
  </main>
  <footer class="site-footer"><a class="footer-brand" href="#/catalog">JoyLink<span>让好游戏，连接下一份快乐。</span></a><p>Switch 卡带租赁平台 · 课程项目</p><a href="#/account">账户与收货地址 ↗</a></footer>
</div></template>
