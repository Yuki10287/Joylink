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

 function switchAuthMode(mode: AuthMode) {
  authMode.value = mode; localError.value = ''; authSuccess.value = ''
  authForm.password = ''; authForm.confirmPassword = ''
  if (mode === AuthMode.LOGIN) authForm.nickname = ''
 }
 async function submitAuth() {
  if (authLoading.value) return
  localError.value = ''; authSuccess.value = ''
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
 function passwordChanged() {
  session.clear(); authMode.value = AuthMode.LOGIN
  authSuccess.value = '密码已修改，所有旧登录会话已失效，请使用新密码重新登录。'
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
 return { currentUser, authChecking, authMode, authForm, authLoading, authError, authSuccess, switchAuthMode, submitAuth, logoutCurrentUser, passwordChanged }
}
