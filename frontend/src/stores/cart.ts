import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { addCartItem, fetchCart, removeCartItem, updateCart } from '../api/cart'
import { isCancelled } from '../api/http'
import { cartErrorMessage } from '../shared/errors'
import { useSessionScope } from '../shared/sessionScope'
import { useSessionStore } from './session'
import type { Cart, CartItem, Game } from '../domain/types'
import { UserRole } from '../domain/enums'

export const useCartStore = defineStore('cart', () => {
 const session = useSessionStore()
 const cart = ref<Cart | null>(null)
 const cartLoading = ref(false)
 const cartError = ref('')
 const cartNotice = ref('')
 const cartAction = ref('')
 const cartItems = computed(() => cart.value?.items ?? [])
 const cartItemCount = computed(() => cartItems.value.length)
 const cartGameIds = computed(() => new Set(cartItems.value.map(item => item.id)))
 function clearCartMessages() { cartError.value = ''; cartNotice.value = '' }
 function reset() { cart.value = null; cartLoading.value = false; cartAction.value = ''; clearCartMessages() }
 const scope = useSessionScope(reset)
 let listRequest: ReturnType<typeof scope.request> | undefined
 async function loadCart({ silent = false } = {}) {
  if (session.currentUser?.role !== UserRole.CUSTOMER) { reset(); if (!silent) cartNotice.value = '请先登录后使用租赁车。'; return }
  listRequest?.abort()
  const request = scope.request()
  listRequest = request
  cartLoading.value = true
  if (!silent) cartError.value = ''
  try {
   const result = await fetchCart(request.signal)
   if (request.valid()) cart.value = result
  } catch (cause) {
   if (!isCancelled(cause) && request.valid()) { cart.value = null; cartError.value = cartErrorMessage(cause) }
  } finally { request.done(); if (listRequest === request && request.valid()) cartLoading.value = false }
 }
 async function mutate(action: string, task: (signal: AbortSignal) => Promise<Cart>, notice = '') {
  if (session.currentUser?.role !== UserRole.CUSTOMER || cartAction.value) return
  clearCartMessages()
  listRequest?.abort()
  cartLoading.value = false
  const request = scope.request()
  cartAction.value = action
  try { const result = await task(request.signal); if (request.valid()) { cart.value = result; cartNotice.value = notice } }
  catch (cause) {
   if (!isCancelled(cause) && request.valid()) {
    cartError.value = cartErrorMessage(cause)
   }
  } finally { request.done(); if (request.valid()) cartAction.value = '' }
 }
 async function setRentalDays(days: number) {
  if (session.currentUser?.role !== UserRole.CUSTOMER) { cartNotice.value = '请先登录后调整租期。'; return }
  if (!Number.isInteger(days) || days < 3 || days > 30) { cartError.value = '租期须为 3～30 天的整数。'; return }
  if (cart.value && cart.value.rentalDays !== days) await mutate('days', signal => updateCart(days, signal))
 }
 async function addToCart(game: Game) {
  clearCartMessages()
  if (session.currentUser?.role !== UserRole.CUSTOMER) { cartNotice.value = '请先登录后加入租赁车。'; return false }
  if (cartGameIds.value.has(game.id)) return true
  await mutate('add:' + game.id, signal => addCartItem(game.id, signal), '已将“' + game.name + '”加入租赁车。')
  return true
 }
 async function removeFromCart(item: CartItem) {
  await mutate('remove:' + item.id, signal => removeCartItem(item.id, signal), '已移除“' + item.name + '”。')
 }
 function isInCart(game: Game) { return cartGameIds.value.has(game.id) }
 function cartButtonLabel(game: Game) {
  if (session.currentUser?.role === UserRole.ADMIN) return '仅顾客可租赁'
  if (session.currentUser?.role !== UserRole.CUSTOMER) return '登录后加入'
  if (isInCart(game)) return '已在租赁车'
  return cartAction.value === 'add:' + game.id ? '加入中…' : '加入租赁车'
 }
 watch(() => session.identity, () => { if (session.currentUser?.role === UserRole.CUSTOMER) void loadCart({ silent: true }) }, { immediate: true })
 return { cart, cartLoading, cartError, cartNotice, cartAction, cartItems, cartItemCount, loadCart, setRentalDays, addToCart, removeFromCart, isInCart, cartButtonLabel }
})
