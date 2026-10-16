<script setup lang="ts">
import { ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElAlert, ElButton, ElMenu, ElMenuItem, ElTag } from 'element-plus'
import 'element-plus/es/components/menu/style/css'
import 'element-plus/es/components/menu-item/style/css'
import { useSessionStore } from '../stores/session'
import { SiteView } from '../domain/enums'
import { authErrorMessage } from '../shared/errors'

const session = useSessionStore()
const route = useRoute()
const mainContent = ref<HTMLElement | null>(null)
const signingOut = ref(false)
const logoutError = ref('')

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
      <p class="admin-sidebar-label">
        <span class="console-accent" aria-hidden="true"></span>店铺管理
      </p>
      <nav aria-label="管理端导航">
        <ElMenu router :default-active="route.path" class="admin-menu">
          <ElMenuItem index="/admin/orders" :route="{ name: SiteView.ADMIN }"
            >订单与发货</ElMenuItem
          >
          <ElMenuItem index="/admin/catalog" :route="{ name: SiteView.ADMIN_CATALOG }"
            >目录与库存</ElMenuItem
          >
          <ElMenuItem index="/admin/categories" :route="{ name: SiteView.ADMIN_CATEGORIES }"
            >游戏分类</ElMenuItem
          >
          <ElMenuItem index="/admin/statistics" :route="{ name: SiteView.ADMIN_STATISTICS }"
            >运营统计</ElMenuItem
          >
          <ElMenuItem index="/admin/logs" :route="{ name: SiteView.ADMIN_LOGS }"
            >操作日志</ElMenuItem
          >
        </ElMenu>
      </nav>
    </aside>
    <div class="admin-content">
      <header class="admin-header">
        <h1>管理后台</h1>
        <div class="admin-header-actions">
          <RouterLink class="admin-catalog-link" :to="{ name: SiteView.CATALOG }"
            >查看顾客端 ↗</RouterLink
          >
          <ElTag type="info" effect="plain">{{ session.currentUser?.nickname }}</ElTag>
          <ElButton :loading="signingOut" @click="signOut">退出登录</ElButton>
        </div>
      </header>
      <main id="admin-main-content" ref="mainContent" tabindex="-1" class="admin-main">
        <ElAlert v-if="logoutError" :title="logoutError" type="error" :closable="false" show-icon />
        <RouterView />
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
.admin-sidebar-label {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0 16px 14px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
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
.admin-menu .el-menu-item.is-active,
.admin-menu .el-menu-item.is-active:hover {
  color: var(--jl-primary-strong);
  background: var(--jl-primary-soft);
  box-shadow: inset 3px 0 var(--jl-primary);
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
.admin-header h1 {
  margin: 0;
  font-size: 22px;
  letter-spacing: 0;
}
.admin-header-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 16px;
}
.admin-catalog-link {
  font-size: 14px;
  color: var(--el-text-color-secondary);
  text-decoration: none;
}
.admin-catalog-link:hover {
  color: var(--el-color-primary);
}
.admin-main {
  padding: 32px;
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
  padding: 20px;
  background: var(--jl-surface);
  border: 1px solid var(--jl-border);
  border-radius: 12px;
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
  border-radius: 12px;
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
}
.admin-main :deep(.admin-filters .el-select) {
  width: 190px;
}
.admin-main :deep(.el-pagination) {
  margin-top: 20px;
  flex-wrap: wrap;
}
@media (max-width: 1000px) {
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
    grid-template-columns: 1fr;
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
  .admin-sidebar-label {
    display: none;
  }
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
  .admin-header {
    padding: 20px 16px;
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
    padding: 16px;
  }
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
