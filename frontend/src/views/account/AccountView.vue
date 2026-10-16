<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  ElAlert,
  ElButton,
  ElForm,
  ElFormItem,
  ElInput,
  ElSkeleton,
  ElTabs,
  ElTabPane,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { AuthMode, UserRole, roleLabels } from '../../domain/enums'
import { useAccount } from './useAccount'
import AddressBook from './AddressBook.vue'
import ProfileSettings from './ProfileSettings.vue'
const {
  currentUser,
  authChecking,
  authMode,
  authForm,
  authLoading,
  authError,
  authSuccess,
  switchAuthMode,
  submitAuth,
  logoutCurrentUser,
  passwordChanged,
} = useAccount()
const form = ref<FormInstance>()
const rules = computed<FormRules>(() => ({
  username: [
    {
      required: true,
      pattern: /^[A-Za-z0-9_]{3,30}$/,
      message: '用户名须为 3～30 位字母、数字或下划线。',
      trigger: 'blur',
    },
  ],
  password:
    authMode.value === AuthMode.LOGIN
      ? [{ required: true, message: '请输入密码。', trigger: 'blur' }]
      : [
          {
            required: true,
            pattern: /^[\x21-\x7E]{8,32}$/,
            message: '密码须为 8～32 位字母、数字或常见符号。',
            trigger: 'blur',
          },
        ],
  email: [{ required: true, type: 'email', message: '请输入有效的邮箱地址。', trigger: 'blur' }],
  nickname: [{ max: 30, message: '昵称不能超过 30 个字符。', trigger: 'blur' }],
  confirmPassword: [
    {
      validator: (_rule, value, done) =>
        done(value === authForm.password ? undefined : new Error('两次输入的密码不一致。')),
      trigger: 'blur',
    },
  ],
}))
watch(authMode, () => form.value?.clearValidate())
async function submit() {
  if (await form.value?.validate().catch(() => false)) await submitAuth()
}
</script>
<template>
  <section class="auth-panel" :class="{ 'auth-panel-guest': !currentUser }" aria-labelledby="auth-title">
    <div class="section-heading auth-heading">
      <div>
        <h2 id="auth-title">
          {{ currentUser ? '当前账户' : authMode === AuthMode.LOGIN ? '登录 JoyLink' : '创建顾客账户' }}
        </h2>
      </div>
      <p v-if="!currentUser" class="section-hint">登录后可继续使用需要身份的功能</p>
    </div>
    <ElSkeleton v-if="authChecking" :rows="2" animated aria-label="正在确认登录状态" />
    <div v-else-if="currentUser" class="auth-session">
      <div>
        <p class="auth-user-name">{{ currentUser.nickname }}</p>
        <p class="auth-user-meta">{{ currentUser.email }} · {{ roleLabels[currentUser.role] }}</p>
      </div>
      <ElButton class="auth-action" :loading="authLoading" @click="logoutCurrentUser">退出登录</ElButton>
    </div>
    <template v-else>
      <ElTabs
        :model-value="authMode"
        class="account-tabs"
        aria-label="认证方式"
        @tab-change="switchAuthMode($event as AuthMode)"
      >
        <ElTabPane label="登录" :name="AuthMode.LOGIN" /><ElTabPane label="注册" :name="AuthMode.REGISTER" />
      </ElTabs>
      <ElForm
        ref="form"
        :model="authForm"
        :rules="rules"
        :validate-on-rule-change="false"
        label-position="top"
        class="auth-form"
        :disabled="authLoading"
        @submit.prevent="submit"
      >
        <ElFormItem label="用户名" prop="username"
          ><ElInput
            v-model.trim="authForm.username"
            name="username"
            autocomplete="username"
            maxlength="30"
            placeholder="3～30 位字母、数字或下划线"
        /></ElFormItem>
        <ElFormItem v-if="authMode === AuthMode.REGISTER" label="邮箱" prop="email"
          ><ElInput
            v-model.trim="authForm.email"
            type="email"
            name="email"
            autocomplete="email"
            placeholder="you@example.com"
        /></ElFormItem>
        <ElFormItem v-if="authMode === AuthMode.REGISTER" label="昵称（可选）" prop="nickname"
          ><ElInput
            v-model.trim="authForm.nickname"
            name="nickname"
            autocomplete="nickname"
            maxlength="30"
            placeholder="未填写时使用用户名"
        /></ElFormItem>
        <ElFormItem label="密码" prop="password"
          ><ElInput
            v-model="authForm.password"
            type="password"
            name="password"
            :autocomplete="authMode === AuthMode.LOGIN ? 'current-password' : 'new-password'"
            maxlength="32"
            placeholder="8～32 位字母、数字或常见符号"
            show-password
        /></ElFormItem>
        <ElFormItem v-if="authMode === AuthMode.REGISTER" label="确认密码" prop="confirmPassword"
          ><ElInput
            v-model="authForm.confirmPassword"
            type="password"
            name="confirmPassword"
            autocomplete="new-password"
            maxlength="32"
            placeholder="再次输入密码"
            show-password
        /></ElFormItem>
        <ElButton type="primary" native-type="submit" class="auth-submit" :loading="authLoading">{{
          authMode === AuthMode.LOGIN ? '登录' : '注册'
        }}</ElButton>
      </ElForm>
    </template>
    <ElAlert v-if="authError" :title="authError" type="error" show-icon :closable="false" />
    <ElAlert v-if="authSuccess" :title="authSuccess" type="success" show-icon :closable="false" />
  </section>
  <ProfileSettings v-if="currentUser?.role === UserRole.CUSTOMER" :key="currentUser.id" @password-changed="passwordChanged" />
  <AddressBook v-if="currentUser?.role === UserRole.CUSTOMER" :key="currentUser.id" />
</template>
