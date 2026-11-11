<script setup lang="ts">
import { onDeactivated, reactive, ref } from 'vue'
import { ElAlert, ElButton, ElForm, ElFormItem, ElInput, type FormInstance, type FormRules } from 'element-plus'
import { changePassword } from '../../api/auth'
import { isCancelled } from '../../api/http'
import { useSessionScope } from '../../shared/sessionScope'
import { authErrorMessage } from '../../shared/errors'

defineProps<{ standalone?: boolean }>()
const emit = defineEmits<{ passwordChanged: [] }>()
const saving = defineModel<boolean>('saving', { default: false })
const passwords = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })
const passwordForm = ref<FormInstance>()
const error = ref('')
function clearPasswords() {
  Object.assign(passwords, { currentPassword: '', newPassword: '', confirmPassword: '' })
}
const scope = useSessionScope(() => {
  clearPasswords()
  error.value = ''
  saving.value = false
})
onDeactivated(() => {
  clearPasswords()
  passwordForm.value?.clearValidate()
})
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
  <div class="password-settings" :class="{ 'password-settings--standalone': standalone }">
    <p class="section-hint">修改后所有设备需使用新密码重新登录</p>
    <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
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
          placeholder="请输入当前密码"
          show-password
      /></ElFormItem>
      <ElFormItem label="新密码" prop="newPassword"
        ><ElInput
          v-model="passwords.newPassword"
          name="newPassword"
          placeholder="8～32 位字母、数字或常见符号"
          type="password"
          autocomplete="new-password"
          maxlength="32"
          show-password
      /></ElFormItem>
      <ElFormItem label="确认新密码" prop="confirmPassword"
        ><ElInput
          v-model="passwords.confirmPassword"
          name="confirmNewPassword"
          placeholder="再次输入新密码"
          type="password"
          autocomplete="new-password"
          maxlength="32"
          show-password
      /></ElFormItem>
      <ElFormItem><ElButton :type="standalone ? 'primary' : 'default'" native-type="submit" :loading="saving">修改密码并重新登录</ElButton></ElFormItem>
    </ElForm>
  </div>
</template>

<style scoped>
.password-form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 24px;
  margin-top: 20px;
  align-items: end;
}
.password-form > :last-child { grid-column: 1 / -1; }
.password-settings--standalone > .section-hint {
  margin: 0 0 28px;
  line-height: 1.6;
}
.password-settings--standalone .password-form {
  grid-template-columns: minmax(0, 1fr);
  margin-top: 0;
}
.password-settings--standalone .password-form > :last-child {
  margin: 8px 0 0;
}
@media (max-width: 760px) {
  .password-form { grid-template-columns: 1fr; }
}
</style>
