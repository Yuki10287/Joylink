<script setup lang="ts">
import { AuthMode, roleLabels } from '../../domain/enums'
import { useAccount } from './useAccount'
import AddressBook from './AddressBook.vue'
const { currentUser, authChecking, authMode, authForm, authLoading, authError, authSuccess, switchAuthMode, submitAuth, logoutCurrentUser } = useAccount()
</script>
<template>
    <section class="auth-panel" aria-labelledby="auth-title">
      <div class="section-heading auth-heading">
        <div>
          <p class="eyebrow">ACCOUNT</p>
          <h2 id="auth-title">{{ currentUser ? '当前账户' : authMode === AuthMode.LOGIN ? '登录 JoyLink' : '创建顾客账户' }}</h2>
        </div>
        <p class="section-hint">登录后可继续使用需要身份的功能</p>
      </div>

      <div v-if="authChecking" class="auth-status" role="status">正在确认登录状态…</div>

      <div v-else-if="currentUser" class="auth-session">
        <div>
          <p class="auth-user-name">{{ currentUser.nickname }}</p>
          <p class="auth-user-meta">{{ currentUser.email }} · {{ roleLabels[currentUser.role] }}</p>
        </div>
        <button class="secondary-button auth-action" type="button" :disabled="authLoading" @click="logoutCurrentUser">
          {{ authLoading ? '处理中…' : '退出登录' }}
        </button>
      </div>

      <template v-else>
        <div class="auth-tabs" role="tablist" aria-label="认证方式">
          <button
            type="button"
            :class="['auth-tab', { active: authMode === AuthMode.LOGIN }]"
            :aria-selected="authMode === AuthMode.LOGIN"
            role="tab"
            @click="switchAuthMode(AuthMode.LOGIN)"
          >
            登录
          </button>
          <button
            type="button"
            :class="['auth-tab', { active: authMode === AuthMode.REGISTER }]"
            :aria-selected="authMode === AuthMode.REGISTER"
            role="tab"
            @click="switchAuthMode(AuthMode.REGISTER)"
          >
            注册
          </button>
        </div>

        <form class="auth-form" novalidate @submit.prevent="submitAuth">
          <label>
            <span>邮箱</span>
            <input
              v-model="authForm.email"
              type="email"
              name="email"
              autocomplete="email"
              placeholder="you@example.com"
              required
            />
          </label>

          <label v-if="authMode === AuthMode.REGISTER">
            <span>昵称</span>
            <input
              v-model="authForm.nickname"
              type="text"
              name="nickname"
              autocomplete="nickname"
              maxlength="50"
              placeholder="用于展示的昵称"
              required
            />
          </label>

          <label>
            <span>密码</span>
            <input
              v-model="authForm.password"
              type="password"
              name="password"
              :autocomplete="authMode === AuthMode.LOGIN ? 'current-password' : 'new-password'"
              minlength="8"
              maxlength="72"
              placeholder="8–72 个 UTF-8 字节"
              required
            />
          </label>

          <label v-if="authMode === AuthMode.REGISTER">
            <span>确认密码</span>
            <input
              v-model="authForm.confirmPassword"
              type="password"
              name="confirmPassword"
              autocomplete="new-password"
              minlength="8"
              maxlength="72"
              placeholder="再次输入密码"
              required
            />
          </label>

          <button class="primary-button auth-submit" type="submit" :disabled="authLoading">
            {{ authLoading ? '提交中…' : authMode === AuthMode.LOGIN ? '登录' : '注册' }}
          </button>
        </form>
      </template>

      <p v-if="authError" class="auth-message auth-error" role="alert">{{ authError }}</p>
      <p v-if="authSuccess" class="auth-message auth-success" role="status">{{ authSuccess }}</p>
    </section>


<AddressBook v-if="currentUser" :key="currentUser.id" />
</template>
