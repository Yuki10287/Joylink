<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElAlert, ElButton, ElForm, ElFormItem, ElInput, ElSkeleton, type FormInstance, type FormRules } from 'element-plus'
import { AuthMode, SiteView } from '../../domain/enums'
import AuthLayout from '../../layouts/AuthLayout.vue'
import { useAuth } from './useAuth'
const { authChecking, authForm, authLoading, authError, submitAuth } = useAuth(AuthMode.REGISTER)
const form = ref<FormInstance>()
const router = useRouter()
const route = useRoute()
const rules: FormRules = {
  username: [{ required: true, pattern: /^[A-Za-z0-9_]{3,30}$/, message: '用户名须为 3～30 位字母、数字或下划线。', trigger: 'blur' }],
  email: [{ required: true, type: 'email', message: '请输入有效的邮箱地址。', trigger: 'blur' }],
  nickname: [{ max: 30, message: '昵称不能超过 30 个字符。', trigger: 'blur' }],
  password: [{ required: true, pattern: /^[\x21-\x7E]{8,32}$/, message: '密码须为 8～32 位字母、数字或常见符号。', trigger: 'blur' }],
  confirmPassword: [
    { required: true, message: '请再次输入密码。', trigger: 'blur' },
    {
      validator: (_rule, value, done) =>
        done(value === authForm.password ? undefined : new Error('两次输入的密码不一致。')),
      trigger: 'blur',
    },
  ],
}
async function submit() {
  if (await form.value?.validate().catch(() => false) && await submitAuth())
    await router.replace({ name: SiteView.LOGIN, query: { registered: '1', redirect: route.query.redirect } })
}
</script>
<template>
  <AuthLayout title="创建顾客账户">
    <ElSkeleton v-if="authChecking" :rows="5" animated aria-label="正在确认登录状态" />
    <ElForm
      v-else ref="form" :model="authForm" :rules="rules" label-position="top"
      class="auth-form" :disabled="authLoading" @submit.prevent="submit"
    >
      <ElFormItem label="用户名" prop="username">
        <ElInput v-model.trim="authForm.username" name="username" autocomplete="username" maxlength="30" placeholder="3～30 位字母、数字或下划线" />
      </ElFormItem>
      <ElFormItem label="邮箱" prop="email">
        <ElInput v-model.trim="authForm.email" type="email" name="email" autocomplete="email" placeholder="you@example.com" />
      </ElFormItem>
      <ElFormItem label="昵称（可选）" prop="nickname">
        <ElInput v-model.trim="authForm.nickname" name="nickname" autocomplete="nickname" maxlength="30" placeholder="未填写时使用用户名" />
      </ElFormItem>
      <ElFormItem label="密码" prop="password">
        <ElInput v-model="authForm.password" type="password" name="password" autocomplete="new-password" maxlength="32" placeholder="8～32 位字母、数字或常见符号" show-password />
      </ElFormItem>
      <ElFormItem label="确认密码" prop="confirmPassword">
        <ElInput v-model="authForm.confirmPassword" type="password" name="confirmPassword" autocomplete="new-password" maxlength="32" placeholder="再次输入密码" show-password />
      </ElFormItem>
      <ElButton type="primary" native-type="submit" class="auth-submit" :loading="authLoading">创建账户</ElButton>
    </ElForm>
    <ElAlert v-if="authError" :title="authError" type="error" show-icon :closable="false" />
    <template #alternative>
      <span>已有账户？</span>
      <RouterLink :to="{ name: SiteView.LOGIN, query: { redirect: route.query.redirect } }">登录</RouterLink>
    </template>
  </AuthLayout>
</template>
