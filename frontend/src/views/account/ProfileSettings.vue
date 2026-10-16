<script setup lang="ts">
import { onDeactivated, reactive, ref, watch } from 'vue'
import {
  ElAlert,
  ElButton,
  ElForm,
  ElFormItem,
  ElInput,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { updateProfile, changePassword } from '../../api/auth'
import { isCancelled } from '../../api/http'
import { useSessionStore } from '../../stores/session'
import { useSessionScope } from '../../shared/sessionScope'
import { authErrorMessage } from '../../shared/errors'
import { formatOrderDate } from '../../shared/format'

const emit = defineEmits<{ passwordChanged: [] }>()
const session = useSessionStore()
const profile = reactive({ nickname: '', email: '' })
const passwords = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })
const profileForm = ref<FormInstance>(),
  passwordForm = ref<FormInstance>()
const saving = ref(false),
  error = ref(''),
  notice = ref('')
function clearPasswords() {
  Object.assign(passwords, { currentPassword: '', newPassword: '', confirmPassword: '' })
}
const scope = useSessionScope(() => {
  clearPasswords()
  error.value = ''
  notice.value = ''
  saving.value = false
})
watch(
  () => session.currentUser,
  (user) => {
    profile.nickname = user?.nickname ?? ''
    profile.email = user?.email ?? ''
  },
  { immediate: true },
)
onDeactivated(() => {
  clearPasswords()
  passwordForm.value?.clearValidate()
})
const profileRules: FormRules = {
  nickname: [
    {
      required: true,
      min: 1,
      max: 30,
      whitespace: true,
      message: '昵称须为 1～30 个字符。',
      trigger: 'blur',
    },
  ],
  email: [{ required: true, type: 'email', message: '请输入有效的邮箱地址。', trigger: 'blur' }],
}
const passwordRules: FormRules = {
  currentPassword: [{ required: true, message: '请输入当前密码。', trigger: 'blur' }],
  newPassword: [
    {
      required: true,
      pattern: /^[\x21-\x7E]{8,32}$/,
      message: '新密码须为 8～32 位字母、数字或常见符号。',
      trigger: 'blur',
    },
  ],
  confirmPassword: [
    {
      validator: (_rule, value, done) =>
        done(value === passwords.newPassword ? undefined : new Error('两次输入的新密码不一致。')),
      trigger: 'blur',
    },
  ],
}
async function saveProfile() {
  if (saving.value || !(await profileForm.value?.validate().catch(() => false))) return
  const request = scope.request()
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    const user = await updateProfile({ ...profile }, request.signal)
    if (request.valid()) {
      session.currentUser = user
      notice.value = '资料已保存，登录用户名保持不变。'
    }
  } catch (cause) {
    if (request.valid() && !isCancelled(cause)) error.value = authErrorMessage(cause)
  } finally {
    request.done()
    if (request.valid()) saving.value = false
  }
}
async function savePassword() {
  if (saving.value || !(await passwordForm.value?.validate().catch(() => false))) return
  const request = scope.request()
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    await changePassword(
      { currentPassword: passwords.currentPassword, newPassword: passwords.newPassword },
      request.signal,
    )
    if (request.valid()) {
      clearPasswords()
      emit('passwordChanged')
    }
  } catch (cause) {
    if (request.valid() && !isCancelled(cause)) error.value = authErrorMessage(cause)
  } finally {
    request.done()
    if (request.valid()) saving.value = false
  }
}
</script>

<template>
  <section class="profile-settings" aria-labelledby="profile-title">
    <div class="section-heading">
      <h2 id="profile-title">账户资料</h2>
      <p class="section-hint">邮箱用于接收发货通知</p>
    </div>
    <p class="account-fixed-fields">
      用户名：{{ session.currentUser?.username }} · 注册时间：{{
        formatOrderDate(session.currentUser?.createdAt)
      }}
    </p>
    <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <ElAlert v-if="notice" :title="notice" type="success" :closable="false" show-icon />
    <ElForm
      ref="profileForm"
      class="profile-form"
      :model="profile"
      :rules="profileRules"
      :disabled="saving"
      label-position="top"
      @submit.prevent="saveProfile"
    >
      <ElFormItem label="昵称" prop="nickname"
        ><ElInput
          v-model.trim="profile.nickname"
          name="profileNickname"
          autocomplete="nickname"
          maxlength="30"
      /></ElFormItem>
      <ElFormItem label="邮箱" prop="email"
        ><ElInput v-model.trim="profile.email" name="profileEmail" type="email" autocomplete="email"
      /></ElFormItem>
      <ElFormItem
        ><ElButton type="primary" native-type="submit" :loading="saving">保存资料</ElButton></ElFormItem
      >
    </ElForm>
    <h3>修改密码</h3>
    <p class="section-hint">修改成功后，所有设备上的旧登录会话均会失效，请使用新密码重新登录。</p>
    <ElForm
      ref="passwordForm"
      class="password-form"
      :model="passwords"
      :rules="passwordRules"
      :disabled="saving"
      label-position="top"
      @submit.prevent="savePassword"
    >
      <ElFormItem label="当前密码" prop="currentPassword"
        ><ElInput
          v-model="passwords.currentPassword"
          name="currentPassword"
          type="password"
          autocomplete="current-password"
          show-password
      /></ElFormItem>
      <ElFormItem label="新密码" prop="newPassword"
        ><ElInput
          v-model="passwords.newPassword"
          name="newPassword"
          type="password"
          autocomplete="new-password"
          maxlength="32"
          show-password
      /></ElFormItem>
      <ElFormItem label="确认新密码" prop="confirmPassword"
        ><ElInput
          v-model="passwords.confirmPassword"
          name="confirmNewPassword"
          type="password"
          autocomplete="new-password"
          maxlength="32"
          show-password
      /></ElFormItem>
      <ElFormItem><ElButton native-type="submit" :loading="saving">修改密码并重新登录</ElButton></ElFormItem>
    </ElForm>
  </section>
</template>
<style scoped>
.profile-settings {
  margin-top: 32px;
  padding: 24px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 12px;
}
.account-fixed-fields {
  color: var(--el-text-color-secondary);
  font-size: 14px;
  overflow-wrap: anywhere;
}
.profile-form,
.password-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 24px;
  margin-top: 20px;
  align-items: end;
}
.profile-form > :last-child {
  grid-column: 1 / -1;
}
@media (max-width: 760px) {
  .profile-form,
  .password-form {
    grid-template-columns: 1fr;
  }
  .profile-settings {
    padding: 20px 16px;
  }
}
</style>
