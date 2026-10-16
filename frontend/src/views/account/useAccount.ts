import { computed, onScopeDispose, reactive, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { register } from '../../api/auth'
import { isCancelled } from '../../api/http'
import { AuthMode } from '../../domain/enums'
import { useSessionStore } from '../../stores/session'
import { authErrorMessage } from '../../shared/errors'
export function useAccount() {
 const session = useSessionStore()
 const { currentUser, authChecking } = storeToRefs(session)
 const authMode = ref(AuthMode.LOGIN)
 const authForm = reactive({ username: '', email: '', nickname: '', password: '', confirmPassword: '' })
 const authLoading = ref(false), localError = ref(''), authSuccess = ref('')
 const authError = computed(() => localError.value || (session.expired ? '登录状态已失效，请重新登录。' : session.checkError))
 let controller: AbortController | undefined
function validateAuthForm() {
 if (!/^[A-Za-z0-9_]{3,30}$/.test(authForm.username.trim())) return '用户名须为 3～30 位字母、数字或下划线。'
 if (!authForm.password) return '请输入密码。'
 if (authMode.value === AuthMode.REGISTER) {
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(authForm.email.trim())) return '请输入有效的邮箱地址。'
  if (authForm.nickname.trim().length > 30) return '昵称不能超过 30 个字符。'
  if (!/^[\x21-\x7E]{8,32}$/.test(authForm.password)) return '密码须为 8～32 位字母、数字或常见符号。'
  if (authForm.password !== authForm.confirmPassword) return '两次输入的密码不一致。'
 }
 return ''
}
 function switchAuthMode(mode: AuthMode) {
  authMode.value = mode; localError.value = ''; authSuccess.value = ''
  authForm.password = ''; authForm.confirmPassword = ''
  if (mode === AuthMode.LOGIN) authForm.nickname = ''
 }
 async function submitAuth() {
  if (authLoading.value) return
  localError.value = ''; authSuccess.value = ''
  const validationError = validateAuthForm()
  if (validationError) { localError.value = validationError; return }
  controller = new AbortController()
  authLoading.value = true
  try {
   if (authMode.value === AuthMode.REGISTER) {
    await register({ username: authForm.username.trim(), email: authForm.email.trim(), nickname: authForm.nickname.trim(), password: authForm.password }, controller.signal)
    authMode.value = AuthMode.LOGIN; authForm.nickname = ''; authForm.password = ''; authForm.confirmPassword = ''
    authSuccess.value = '注册成功，请使用新账户登录。'
   } else {
    await session.signIn({ username: authForm.username.trim(), password: authForm.password })
    authForm.password = ''; authForm.confirmPassword = ''
    if (currentUser.value) authSuccess.value = '登录成功，欢迎回来，' + currentUser.value.nickname + '。'
   }
  } catch (cause) { if (!isCancelled(cause)) localError.value = authErrorMessage(cause) }
  finally { authLoading.value = false }
 }
 async function logoutCurrentUser() {
  localError.value = ''; authSuccess.value = ''; authLoading.value = true
  try { await session.signOut(); authMode.value = AuthMode.LOGIN; authForm.password = ''; authForm.confirmPassword = ''; authSuccess.value = '已退出登录。' }
  catch (cause) { localError.value = authErrorMessage(cause) }
  finally { authLoading.value = false }
 }
 watch(() => session.revision, () => {
  controller?.abort(); authMode.value = AuthMode.LOGIN
  authForm.password = ''; authForm.confirmPassword = ''
  localError.value = ''; authSuccess.value = ''
 }, { flush: 'sync' })
 onScopeDispose(() => controller?.abort())
 return { currentUser, authChecking, authMode, authForm, authLoading, authError, authSuccess, switchAuthMode, submitAuth, logoutCurrentUser }
}
