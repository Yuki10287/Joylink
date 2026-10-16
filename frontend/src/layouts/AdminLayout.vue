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
    <a class="skip-link" href="#admin-main-content" @click.prevent="mainContent?.focus()">跳到管理内容</a>
    <aside class="admin-sidebar">
      <RouterLink class="site-logo admin-logo" :to="{ name: SiteView.ADMIN }" aria-label="JoyLink 管理后台">
        <span class="logo-mark" aria-hidden="true">J<span>•</span></span
        >JoyLink
      </RouterLink>
      <p class="admin-sidebar-label">店铺管理</p>
      <nav aria-label="管理端导航">
        <ElMenu router :default-active="route.path" class="admin-menu">
          <ElMenuItem index="/admin/orders" :route="{ name: SiteView.ADMIN }">订单与发货</ElMenuItem>
          <ElMenuItem index="/admin/catalog" :route="{ name: SiteView.ADMIN_CATALOG }">目录与库存</ElMenuItem>
          <ElMenuItem index="/admin/categories" :route="{ name: SiteView.ADMIN_CATEGORIES }"
            >游戏分类</ElMenuItem
          >
          <ElMenuItem index="/admin/statistics" :route="{ name: SiteView.ADMIN_STATISTICS }"
            >运营统计</ElMenuItem
          >
          <ElMenuItem index="/admin/logs" :route="{ name: SiteView.ADMIN_LOGS }">操作日志</ElMenuItem>
        </ElMenu>
      </nav>
    </aside>
    <div class="admin-content">
      <header class="admin-header">
        <h1>管理后台</h1>
        <div class="admin-header-actions">
          <RouterLink class="admin-catalog-link" :to="{ name: SiteView.CATALOG }">查看顾客端 ↗</RouterLink>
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
  grid-template-columns: 210px minmax(0, 1fr);
  min-height: 100vh;
}
.admin-sidebar {
  padding: 28px 18px;
  background: #eeeee6;
  border-right: 1px solid var(--el-border-color);
}
.admin-logo {
  margin: 0 8px 40px;
}
.admin-sidebar-label {
  margin: 0 16px 14px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.admin-menu {
  --el-menu-bg-color: transparent;
  --el-menu-hover-bg-color: #e5e7dc;
  border: 0;
}
.admin-menu .el-menu-item {
  border-radius: 8px;
  font-weight: 600;
}
.admin-menu .el-menu-item.is-active {
  background: var(--el-color-primary-light-9);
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
  min-height: 88px;
  padding: 20px 32px;
  border-bottom: 1px solid var(--el-border-color-light);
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
  font-size: 13px;
  color: var(--el-text-color-secondary);
  text-decoration: none;
}
.admin-catalog-link:hover {
  color: var(--el-color-primary);
}
.admin-main {
  padding: 32px;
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
  padding: 28px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-light);
  border-radius: 12px;
}
.admin-main :deep(.admin-filters) {
  margin-top: 20px;
}
.admin-main :deep(.admin-filters .el-select) {
  width: 190px;
}
.admin-main :deep(.el-pagination) {
  margin-top: 20px;
  flex-wrap: wrap;
}
@media (max-width: 760px) {
  .admin-site {
    grid-template-columns: 1fr;
  }
  .admin-sidebar {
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
    padding: 20px 16px;
  }
}
</style>
