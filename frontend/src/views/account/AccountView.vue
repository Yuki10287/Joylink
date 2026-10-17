<script setup lang="ts">
import { ElAlert, ElButton, ElSkeleton } from 'element-plus'
import { UserRole } from '../../domain/enums'
import { useAccount } from './useAccount'
import AddressBook from './AddressBook.vue'
import ProfileSettings from './ProfileSettings.vue'

const { currentUser, authChecking, authLoading, authError, logoutCurrentUser, passwordChanged } =
  useAccount()
</script>

<template>
  <div class="account-workspace">
    <section class="account-panel" aria-label="当前账户">
      <ElSkeleton v-if="authChecking" :rows="2" animated aria-label="正在确认登录状态" />
      <div v-else-if="currentUser" class="auth-session">
        <div>
          <p class="auth-user-name">{{ currentUser.nickname }}</p>
          <p class="auth-user-meta">{{ currentUser.email }}</p>
        </div>
        <ElButton class="auth-action" :loading="authLoading" @click="logoutCurrentUser">退出登录</ElButton>
      </div>
      <ElAlert v-if="authError" :title="authError" type="error" show-icon :closable="false" />
    </section>
    <ProfileSettings
      v-if="currentUser?.role === UserRole.CUSTOMER"
      :key="currentUser.id"
      @password-changed="passwordChanged"
    />
    <AddressBook v-if="currentUser?.role === UserRole.CUSTOMER" :key="currentUser.id" />
  </div>
</template>
