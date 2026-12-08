<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElAlert, ElButton, ElMenu, ElMenuItem } from 'element-plus'
import 'element-plus/es/components/menu/style/css'
import 'element-plus/es/components/menu-item/style/css'
import { useSessionStore } from '../stores/session'
import { SiteView, UserRole } from '../domain/enums'
import { authErrorMessage } from '../shared/errors'

const session = useSessionStore()
const route = useRoute()
const mainContent = ref<HTMLElement | null>(null)
const signingOut = ref(false)
const logoutError = ref('')
const navigation = [
  { path: '/admin/orders', name: SiteView.ADMIN, label: '订单与发货', icon: 'M6 3h12v18H6zM9 7h6M9 11h6M9 15h3' },
  { path: '/admin/customers', name: SiteView.ADMIN_CUSTOMERS, label: '客户管理', icon: 'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75' },
  { path: '/admin/catalog', name: SiteView.ADMIN_CATALOG, label: '目录与库存', icon: 'M5 3h11l3 3v15H5zM8 3v6h8V3M8 15h8M8 18h5' },
  { path: '/admin/categories', name: SiteView.ADMIN_CATEGORIES, label: '游戏分类', icon: 'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z' },
  { path: '/admin/statistics', name: SiteView.ADMIN_STATISTICS, label: '运营统计', icon: 'M4 3v18h17M8 16v-4M13 16V7M18 16V4' },
  { path: '/admin/logs', name: SiteView.ADMIN_LOGS, label: '操作日志', icon: 'M6 3h12v18H6zM9 7h6M9 11h6M9 15h6' },
]
const activePath = computed(() => navigation.find(item => route.path === item.path || route.path.startsWith(item.path + '/'))?.path ?? route.path)

async function signOut() {
  signingOut.value = true
  logoutError.value = ''
  try {
    await session.signOut()
  } catch (cause) {
    logoutError.value = authErrorMessage(cause)
  } finally {
    signingOut.value = false
  }
}
</script>

<template>
  <div class="admin-site">
    <a class="skip-link" href="#admin-main-content" @click.prevent="mainContent?.focus()"
      >跳到管理内容</a
    >
    <aside class="admin-sidebar">
      <RouterLink
        class="site-logo admin-logo"
        :to="{ name: SiteView.ADMIN }"
        aria-label="JoyLink 管理后台"
      >
        <span class="logo-mark" aria-hidden="true">J<span>•</span></span
        >JoyLink
      </RouterLink>
      <nav aria-label="管理端导航">
        <ElMenu router :default-active="activePath" class="admin-menu">
          <ElMenuItem v-for="item in navigation" :key="item.path" :index="item.path" :route="{ name: item.name }">
            <svg aria-hidden="true" viewBox="0 0 24 24"><path :d="item.icon" /></svg>{{ item.label }}
          </ElMenuItem>
        </ElMenu>
      </nav>
    </aside>
    <div class="admin-content">
      <header class="admin-header">
        <p class="admin-context"><span class="console-accent" aria-hidden="true"></span>店铺管理</p>
        <div class="admin-header-actions">
          <RouterLink class="admin-catalog-link" :to="{ name: SiteView.CATALOG }"
            >查看顾客端 ↗</RouterLink
          >
          <span class="admin-user">{{ session.currentUser?.nickname }}</span>
          <RouterLink class="admin-password-link" :to="{ name: SiteView.ADMIN_PASSWORD }">修改密码</RouterLink>
          <ElButton :loading="signingOut" @click="signOut">退出登录</ElButton>
        </div>
      </header>
      <main id="admin-main-content" ref="mainContent" tabindex="-1" class="admin-main">
        <ElAlert v-if="logoutError" :title="logoutError" type="error" :closable="false" show-icon />
        <RouterView v-slot="{ Component }">
          <KeepAlive v-if="session.currentUser?.role === UserRole.ADMIN" :key="session.revision" :include="['AdminCustomersView', 'AdminCustomerDetailView']" :max="8">
            <component :is="Component" :key="route.name === SiteView.ADMIN_CUSTOMER ? 'customer-' + route.params.customerId : route.name === SiteView.ADMIN_ORDER ? 'order-' + route.params.orderId : String(route.name)" />
          </KeepAlive>
        </RouterView>
      </main>
    </div>
  </div>
</template>

<style scoped>
.admin-site {
  display: grid;
  grid-template-columns: 224px minmax(0, 1fr);
  min-height: 100vh;
}
.admin-sidebar {
  position: sticky;
  top: 0;
  height: 100vh;
  overflow-y: auto;
  padding: 28px 16px;
  background: var(--jl-surface);
  border-right: 1px solid var(--el-border-color);
}
.admin-logo {
  margin: 0 12px 40px;
}
.admin-menu {
  --el-menu-bg-color: transparent;
  --el-menu-hover-bg-color: var(--jl-primary-soft);
  border: 0;
}
.admin-menu .el-menu-item {
  margin-bottom: 8px;
  height: 48px;
  border-radius: 8px;
  font-weight: 600;
}
.admin-menu svg { width: 18px; height: 18px; margin-right: 12px; fill: none; stroke: currentColor; stroke-width: 1.5; stroke-linecap: round; stroke-linejoin: round; }
.admin-menu .el-menu-item.is-active,
.admin-menu .el-menu-item.is-active:hover {
  color: var(--jl-primary-strong);
  background: var(--jl-primary-soft);
  box-shadow: none;
}
.admin-content {
  min-width: 0;
}
.admin-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;
  min-height: 80px;
  padding: 20px 32px;
  border-bottom: 1px solid var(--el-border-color-light);
  background: var(--jl-surface);
}
.admin-context {
  margin: 0;
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--jl-muted);
  font-size: 14px;
}
.admin-user { color: var(--jl-ink); font-size: 14px; }
.admin-header-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 16px;
}
.admin-catalog-link,
.admin-password-link {
  font-size: 14px;
  color: var(--el-text-color-secondary);
  text-decoration: none;
}
.admin-catalog-link:hover,
.admin-password-link:hover {
  color: var(--el-color-primary);
}
.admin-password-link { display: inline-flex; align-items: center; min-height: 44px; }
.admin-main {
  padding: 36px 40px;
  max-width: 1600px;
  margin: 0 auto;
}
.admin-main:focus {
  outline: none;
}
.admin-main :deep(.el-table__empty-text) {
  width: 100%;
  padding: 16px;
  line-height: 1.7;
}
.admin-main :deep(.admin-panel),
.admin-main :deep(.admin-orders) {
  margin: 0;
  padding: 0;
  background: transparent;
  border: 0;
  border-radius: 0;
  box-shadow: none;
}
.admin-main :deep(.admin-filters) {
  display: flex;
  align-items: flex-end;
  flex-wrap: wrap;
  gap: 12px 20px;
  margin: 24px 0;
  padding: 0;
  background: transparent;
}
.admin-main :deep(.admin-filters .el-form-item) {
  margin: 0;
}
.admin-main :deep(.admin-toolbar),
.admin-main :deep(.catalog-toolbar) {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px 20px;
  margin: 24px 0;
}
.admin-main :deep(.admin-toolbar .el-form-item),
.admin-main :deep(.catalog-toolbar .el-form-item) {
  margin: 0;
}
.admin-main :deep(.el-table) {
  border-radius: 0;
  --el-table-header-bg-color: var(--jl-background);
  --el-table-current-row-bg-color: var(--jl-primary-soft);
  --el-table-header-text-color: var(--jl-muted);
}
.admin-main :deep(.el-table .cell) {
  padding: 0 16px;
}
.admin-main :deep(.el-table__cell) {
  padding: 14px 0;
}
.admin-main :deep(.el-table .el-button.is-text) {
  height: 36px;
  padding: 8px;
}
.admin-main :deep(.section-heading) {
  align-items: center;
  margin-bottom: 24px;
}
.admin-main :deep(.section-heading h2) { font-size: 28px; }
.admin-main :deep(.in-page-panel) { width: min(100%, 860px); padding: 0 0 24px; }
.admin-main :deep(.in-page-panel > .el-form) { padding: 28px; background: var(--jl-surface); border: 1px solid var(--jl-border); border-radius: 12px; }
.admin-main :deep(.admin-workspace) { display: block; }
.admin-main :deep(.admin-detail) { width: 100%; padding: 0; border: 0; background: transparent; }
.admin-main :deep(.admin-order-content) { display: grid; grid-template-columns: minmax(0, 1.25fr) minmax(280px, 1fr); gap: 36px; margin-top: 24px; align-items: start; }
.admin-main :deep(.admin-order-content .order-details) { margin: 0; border: 0; padding: 0; }
.admin-main :deep(.admin-order-operations) { border: 1px solid var(--jl-border); border-radius: 12px; background: var(--jl-surface); padding: 24px; }
.admin-main :deep(.admin-order-operations h3) { font-size: 18px; }
.admin-main :deep(.admin-shipment-result) { margin-top: 24px; }
.admin-main :deep(.editor-actions) { padding-top: 20px; border-top: 1px solid var(--jl-border); }
.admin-main :deep(.log-facts .el-descriptions__label) { width: 120px; color: var(--jl-muted); background: var(--jl-background); font-weight: 400; }
.admin-main :deep(.admin-filters .el-select) {
  width: 100%;
}
.admin-main :deep(.el-pagination) {
  margin-top: 20px;
  flex-wrap: wrap;
}
@media (max-width: 1000px) {
  .admin-main :deep(.admin-order-content) { grid-template-columns: 1fr; }
  .admin-site {
    grid-template-columns: 184px minmax(0, 1fr);
  }
  .admin-sidebar {
    padding: 24px 12px;
  }
  .admin-main,
  .admin-header {
    padding: 24px;
  }
}
@media (max-width: 760px) {
  .admin-site {
    display: block;
  }
  .admin-sidebar {
    position: static;
    height: auto;
    padding: 16px;
    border-right: 0;
    border-bottom: 1px solid var(--el-border-color);
  }
  .admin-logo {
    margin: 0 0 16px;
  }
  .admin-context { display: none; }
  .admin-menu .el-menu-item {
    height: 44px;
    margin: 0;
    padding: 0 14px;
    flex-shrink: 0;
  }
  .admin-menu {
    display: flex;
    overflow-x: auto;
    overflow-y: hidden;
    scrollbar-width: thin;
    gap: 4px;
    padding: 4px 0;
  }
  .admin-main :deep(.el-table-fixed-column--right) { position: static !important; box-shadow: none; }
  .admin-main :deep(.el-table-fixed-column--right::before) { display: none; }
  .admin-header {
    min-height: 64px;
    padding: 12px 16px;
  }
  .admin-header-actions {
    gap: 12px;
  }
  .admin-main {
    padding: 16px;
  }
  .admin-main :deep(.admin-panel),
  .admin-main :deep(.admin-orders) {
    padding: 0;
  }
  .admin-main :deep(.admin-filters) {
    padding: 0;
  }
  .admin-main :deep(.in-page-panel > .el-form) { padding: 20px 16px; }
  .admin-main :deep(.section-heading h2) { font-size: 24px; }
  .admin-main :deep(.section-heading) {
    align-items: flex-start;
  }
  .admin-main :deep(.admin-filters .el-form-item),
  .admin-main :deep(.admin-filters .el-select),
  .admin-main :deep(.admin-filters .el-input) {
    width: 100%;
  }
}
</style>
