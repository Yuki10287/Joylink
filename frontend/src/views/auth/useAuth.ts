import { computed, onScopeDispose, reactive, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { register } from '../../api/auth'
import { isCancelled } from '../../api/http'
import { AuthMode } from '../../domain/enums'
import { useSessionStore } from '../../stores/session'
import { authErrorMessage } from '../../shared/errors'
export function useAuth(mode: AuthMode) {
 const session = useSessionStore()
 const { authChecking } = storeToRefs(session)
 const authForm = reactive({ username: '', email: '', nickname: '', password: '', confirmPassword: '' })
 const authLoading = ref(false), localError = ref('')
 const authError = computed(() => localError.value || (session.expired ? '登录状态已失效，请重新登录。' : session.checkError))
 let controller: AbortController | undefined

 async function submitAuth() {
  if (authLoading.value) return false
  localError.value = ''
  controller = new AbortController()
  authLoading.value = true
  try {
   if (mode === AuthMode.REGISTER) {
    await register({ username: authForm.username.trim(), email: authForm.email.trim(), nickname: authForm.nickname.trim(), password: authForm.password }, controller.signal)
   } else {
    await session.signIn({ username: authForm.username.trim(), password: authForm.password })
   }
   authForm.password = ''; authForm.confirmPassword = ''
   return true
  } catch (cause) {
   if (!isCancelled(cause)) localError.value = authErrorMessage(cause)
   return false
  }
  finally { authLoading.value = false }
 }
 watch(() => session.revision, () => {
  controller?.abort()
  authForm.password = ''; authForm.confirmPassword = ''
  localError.value = ''
 }, { flush: 'sync' })
 onScopeDispose(() => controller?.abort())
 return { authChecking, authForm, authLoading, authError, submitAuth }
}
