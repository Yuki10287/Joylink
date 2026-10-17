<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElAlert, ElButton, ElForm, ElFormItem, ElInput, ElSkeleton, type FormInstance, type FormRules } from 'element-plus'
import { AuthMode, SiteView } from '../../domain/enums'
import AuthLayout from '../../layouts/AuthLayout.vue'
import { useAuth } from './useAuth'
import { showMessage } from '../../shared/message'
const { authChecking, authForm, authLoading, authError, submitAuth } = useAuth(AuthMode.LOGIN)
const props = defineProps<{ passwordChanged?: boolean; registered?: boolean }>()
onMounted(() => {
  if (props.passwordChanged) showMessage('密码已修改，所有旧登录会话已失效，请使用新密码重新登录。')
  else if (props.registered) showMessage('注册成功，请使用新账户登录。')
})
const form = ref<FormInstance>()
const route = useRoute()
const rules: FormRules = {
  username: [{ required: true, pattern: /^[A-Za-z0-9_]{3,30}$/, message: '用户名须为 3～30 位字母、数字或下划线。', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码。', trigger: 'blur' }],
}
async function submit() {
  if (await form.value?.validate().catch(() => false)) await submitAuth()
}
</script>
<template>
  <AuthLayout title="登录 JoyLink">
    <ElSkeleton v-if="authChecking" :rows="3" animated aria-label="正在确认登录状态" />
    <ElForm
      v-else ref="form" :model="authForm" :rules="rules" label-position="top"
      class="auth-form" :disabled="authLoading" @submit.prevent="submit"
    >
      <ElFormItem label="用户名" prop="username">
        <ElInput v-model.trim="authForm.username" name="username" autocomplete="username" maxlength="30" placeholder="请输入用户名" />
      </ElFormItem>
      <ElFormItem label="密码" prop="password">
        <ElInput v-model="authForm.password" type="password" name="password" autocomplete="current-password" maxlength="32" placeholder="请输入密码" show-password />
      </ElFormItem>
      <ElButton type="primary" native-type="submit" class="auth-submit" :loading="authLoading">登录</ElButton>
    </ElForm>
    <ElAlert v-if="authError" :title="authError" type="error" show-icon :closable="false" />
    <template #alternative>
      <span>还没有账户？</span>
      <RouterLink :to="{ name: SiteView.REGISTER, query: { redirect: route.query.redirect } }">注册</RouterLink>
    </template>
  </AuthLayout>
</template>
