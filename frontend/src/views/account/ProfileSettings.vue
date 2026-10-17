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
import { showMessage } from '../../shared/message'
import { formatOrderDate } from '../../shared/format'

const emit = defineEmits<{ passwordChanged: [] }>()
const session = useSessionStore()
const profile = reactive({ nickname: '', email: '' })
const passwords = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })
const profileForm = ref<FormInstance>(),
  passwordForm = ref<FormInstance>()
const saving = ref(false),
  error = ref('')
function clearPasswords() {
  Object.assign(passwords, { currentPassword: '', newPassword: '', confirmPassword: '' })
}
const scope = useSessionScope(() => {
  clearPasswords()
  error.value = ''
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
    { required: true, message: '请再次输入新密码。', trigger: 'blur' },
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
  try {
    const user = await updateProfile({ ...profile }, request.signal)
    if (request.valid()) {
      session.currentUser = user
      showMessage('资料已保存，登录用户名保持不变。')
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
    <div class="section-heading profile-heading">
      <h2 id="profile-title">账户资料</h2>
      <p class="section-hint">邮箱用于接收发货通知</p>
    </div>
      <dl class="account-fixed-fields">
        <div><dt>登录用户名</dt><dd>{{ session.currentUser?.username }}</dd></div>
        <div><dt>注册时间</dt><dd>{{ formatOrderDate(session.currentUser?.createdAt) }}</dd></div>
      </dl>
    <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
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
    <details class="password-section">
      <summary><span>修改密码</span><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m8 10 4 4 4-4" /></svg></summary>
      <p class="section-hint">修改后所有设备需使用新密码重新登录</p>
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
    </details>
  </section>
</template>
<style scoped>
.profile-settings {
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr);
  column-gap: 48px;
  padding: 32px 0;
  border-bottom: 1px solid var(--jl-border);
}
.profile-heading {
  grid-column: 1;
  flex-direction: column;
  align-items: flex-start;
  justify-content: flex-start;
  gap: 8px;
  margin: 0;
}
.profile-settings > :not(.profile-heading) { grid-column: 2; }
.profile-settings > .el-alert { grid-column: 1 / -1; }
.account-fixed-fields {
  display: flex;
  flex-wrap: wrap;
  gap: 16px 32px;
  margin: 0;
}
.account-fixed-fields dt { font-size: 13px; }
.account-fixed-fields dd { font-size: 14px; font-weight: 500; white-space: normal; }
.password-section {
  margin-top: 8px;
  border-top: 1px solid var(--jl-border);
}
.password-section summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 64px;
  cursor: pointer;
  list-style: none;
  font-size: 16px;
  font-weight: 600;
}
.password-section summary::-webkit-details-marker { display: none; }
.password-section summary:hover { color: var(--jl-primary-strong); }
.password-section svg { width: 20px; height: 20px; fill: none; stroke: currentColor; stroke-width: 1.6; transition: transform 180ms ease; }
.password-section[open] svg { transform: rotate(180deg); }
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
.password-form > :last-child { grid-column: 1 / -1; }
@media (max-width: 760px) {
  .profile-form,
  .password-form {
    grid-template-columns: 1fr;
  }
  .profile-settings {
    display: block;
    padding: 24px 0;
  }
  .profile-heading { margin-bottom: 20px; }
}
</style>
