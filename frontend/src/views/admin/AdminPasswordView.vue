<script setup lang="ts">
import PasswordForm from '../account/PasswordForm.vue'
import { useSessionStore } from '../../stores/session'
import { useAccount } from '../account/useAccount'

const session = useSessionStore()
const { passwordChanged } = useAccount()
</script>

<template>
  <section class="admin-password" aria-labelledby="admin-password-title">
    <header class="password-heading">
      <h2 id="admin-password-title">修改密码</h2>
      <p class="password-account">当前账号：{{ session.currentUser?.username }}</p>
    </header>
    <PasswordForm standalone @password-changed="passwordChanged" />
  </section>
</template>

<style scoped>
.admin-password { width: 100%; max-width: 440px; }
.password-heading { margin-bottom: 24px; }
.password-heading h2 { margin: 0; font-size: 28px; }
.password-account { margin: 8px 0 0; color: var(--jl-muted); font-size: 14px; }
</style>
