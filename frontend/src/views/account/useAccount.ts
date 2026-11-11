import { nextTick, ref } from 'vue'
import { storeToRefs } from 'pinia'
import { useRouter } from 'vue-router'
import { SiteView } from '../../domain/enums'
import { useSessionStore } from '../../stores/session'
import { authErrorMessage } from '../../shared/errors'

export function useAccount() {
  const session = useSessionStore()
  const router = useRouter()
  const { currentUser, authChecking } = storeToRefs(session)
  const authLoading = ref(false)
  const authError = ref('')

  async function logoutCurrentUser() {
    if (authLoading.value) return
    authLoading.value = true
    authError.value = ''
    try {
      await session.signOut()
      await router.replace({ name: SiteView.LOGIN })
    } catch (cause) {
      authError.value = authErrorMessage(cause)
    } finally {
      authLoading.value = false
    }
  }

  async function passwordChanged() {
    session.clear()
    // 等待会话守卫响应身份清除，再跳转以保留改密成功提示。
    await nextTick()
    await router.replace({ name: SiteView.LOGIN, query: { passwordChanged: '1' } })
  }

  return { currentUser, authChecking, authLoading, authError, logoutCurrentUser, passwordChanged }
}
