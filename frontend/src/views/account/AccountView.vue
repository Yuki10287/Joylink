<script setup lang="ts">
import { ElAlert, ElButton, ElSkeleton } from 'element-plus'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { SiteView, UserRole } from '../../domain/enums'
import { useAccount } from './useAccount'
import AddressBook from './AddressBook.vue'
import ProfileSettings from './ProfileSettings.vue'
import OrdersView from '../orders/OrdersView.vue'
import SiteIcon from '../../components/SiteIcon.vue'

const route = useRoute(), router = useRouter()
const section = computed(() => route.query.section === 'profile' || route.query.section === 'addresses' ? route.query.section : 'orders')
function selectSection(value: 'orders' | 'profile' | 'addresses') {
  void router.push({ name: SiteView.ACCOUNT, query: value === 'orders' ? {} : { section: value } })
}

const { currentUser, authChecking, authLoading, authError, logoutCurrentUser, passwordChanged } =
  useAccount()
</script>

<template>
  <div class="account-workspace mine-workspace">
    <section class="account-panel" aria-label="当前账户">
      <ElSkeleton v-if="authChecking" :rows="2" animated aria-label="正在确认登录状态" />
      <div v-else-if="currentUser" class="auth-session">
        <span class="mine-avatar" aria-hidden="true">{{ currentUser.nickname.slice(0, 1) }}</span>
        <div class="mine-identity">
          <h1 class="auth-user-name">{{ currentUser.nickname }}</h1>
          <p v-if="section === 'profile'" class="auth-user-meta">{{ currentUser.email }}</p>
        </div>
        <button v-if="section === 'orders'" type="button" class="mine-settings" @click="selectSection('profile')"><SiteIcon name="user" />账户设置</button>
        <ElButton v-else text @click="selectSection('orders')">返回我的</ElButton>
      </div>
      <ElAlert v-if="authError" :title="authError" type="error" show-icon :closable="false" />
    </section>
    <OrdersView v-if="currentUser?.role === UserRole.CUSTOMER && section === 'orders'" :key="currentUser.id" />
    <ProfileSettings
      v-if="currentUser?.role === UserRole.CUSTOMER && section === 'profile'"
      :key="currentUser.id"
      @password-changed="passwordChanged"
    />
    <AddressBook v-if="currentUser?.role === UserRole.CUSTOMER && section === 'addresses'" :key="currentUser.id" />
    <nav v-if="currentUser?.role === UserRole.CUSTOMER && section === 'orders'" class="mine-services" aria-label="我的服务">
      <button type="button" @click="selectSection('addresses')"><SiteIcon name="pin" />收货地址<span aria-hidden="true">›</span></button>
      <button type="button" @click="selectSection('profile')"><SiteIcon name="user" />账户资料<span aria-hidden="true">›</span></button>
    </nav>
    <ElButton v-if="currentUser && section === 'profile'" class="auth-action mine-logout" :loading="authLoading" @click="logoutCurrentUser">退出登录</ElButton>
  </div>
</template>
<style scoped>
.mine-workspace { display: block; max-width: 1040px; margin-inline: auto; }
.mine-workspace .account-panel { padding: 4px 0 20px; border: 0; box-shadow: none; background: transparent; }
.mine-workspace .auth-user-name { font-size: 22px; margin: 0; }
.mine-workspace .auth-session { gap: 18px; padding: 0; border: 0; }
.mine-avatar { width: 52px; height: 52px; display: grid; place-items: center; flex: none; border-radius: 17px; background: var(--jl-primary-soft); color: var(--jl-primary-strong); font-size: 24px; font-weight: 700; }
.mine-identity { margin-right: auto; min-width: 0; }
.mine-services { display: flex; flex-wrap: wrap; gap: 28px; margin: 20px 0 0; }
.mine-services button, .mine-settings { display: inline-flex; align-items: center; gap: 8px; min-height: 44px; padding: 6px 0; border: 0; color: var(--jl-muted); background: transparent; font: inherit; font-size: 14px; cursor: pointer; }
.mine-services .site-icon, .mine-settings .site-icon { width: 19px; height: 19px; }
.mine-services button:hover, .mine-settings:hover { color: var(--jl-primary-strong); }
.mine-logout { margin-top: 24px; }
@media (max-width: 560px) {
  .mine-services { gap: 24px; }
  .mine-avatar { width: 48px; height: 48px; border-radius: 16px; font-size: 22px; }
  .mine-workspace .auth-session { flex-wrap: wrap; gap: 12px; }
  .mine-workspace .auth-user-meta { overflow-wrap: anywhere; }
}
</style>
