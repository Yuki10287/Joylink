import { computed, onScopeDispose, ref } from 'vue'
import { defineStore } from 'pinia'
import { fetchCurrentUser, login, logout } from '../api/auth'
import { ApiError, isCancelled, onSessionExpired } from '../api/http'
import type { LoginInput, User } from '../domain/types'

export const useSessionStore = defineStore('session', () => {
 const currentUser = ref<User | null>(null)
 const authChecking = ref(true)
 const expired = ref(false)
 const checkError = ref('')
 const revision = ref(0)
 const identity = computed(() => currentUser.value?.id ?? null)
 let pending: Promise<void> | undefined
 let controller: AbortController | undefined
 let initialized = false
 function clear(isExpired = false) {
  controller?.abort()
  revision.value++
  currentUser.value = null
  expired.value = isExpired
 }
 function setUser(user: User) {
  if (currentUser.value?.id !== user.id || currentUser.value?.role !== user.role) revision.value++
  currentUser.value = user
  expired.value = false
 }
 async function refresh() {
  controller?.abort()
  const request = new AbortController()
  controller = request
  authChecking.value = true
  checkError.value = ''
  try {
   const user = await fetchCurrentUser(request.signal)
   if (!request.signal.aborted) setUser(user)
  } catch (cause) {
   if (isCancelled(cause)) return
   clear()
   if (!(cause instanceof ApiError && cause.status === 401)) checkError.value = '暂时无法确认登录状态，请稍后重试。'
  } finally {
   if (controller === request) authChecking.value = false
   initialized = true
  }
 }
 function ensureLoaded() {
  if (initialized) return Promise.resolve()
  if (!pending) pending = refresh().finally(() => { pending = undefined })
  return pending
 }
 async function signIn(input: LoginInput) {
  controller?.abort()
  const request = new AbortController()
  controller = request
  const user = await login(input, request.signal)
  if (!request.signal.aborted) setUser(user)
 }
 async function signOut() { await logout(); clear() }
 // This store belongs to one app/Pinia instance, never to global module state.
 const unsubscribe = onSessionExpired(() => { if (currentUser.value) clear(true) })
 onScopeDispose(unsubscribe)
 return { currentUser, authChecking, expired, checkError, revision, identity, refresh, ensureLoaded, signIn, signOut, clear, unsubscribe }
})
