import { computed, onActivated, reactive, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { useRoute, useRouter } from 'vue-router'
import { confirmOrderReceipt, fetchOrder, fetchOrders } from '../../api/order'
import { payOrder } from '../../api/payment'
import { ApiError, isCancelled } from '../../api/http'
import { OrderStatus, UserRole } from '../../domain/enums'
import type { Id, Order, OrderSummary } from '../../domain/types'
import { useSessionStore } from '../../stores/session'
import { useSessionScope } from '../../shared/sessionScope'
import { orderErrorMessage, paymentErrorMessage } from '../../shared/errors'
import { formatOrderDate, orderStatusLabel } from '../../shared/format'
export function useOrders() {
 const session = useSessionStore(), route = useRoute(), router = useRouter()
 const { currentUser } = storeToRefs(session)
 const orders = ref<OrderSummary[]>([])
 const ordersLoading = ref(false), ordersError = ref(''), orderNotice = ref('')
 const paymentAction = ref(''), orderPage = ref(1), orderTotal = ref(0)
 const orderDetails = reactive<Record<Id, Order>>({})
 const orderDetailLoading = ref<Id | null>(null), receiptAction = ref<Id | null>(null), receiptConfirmId = ref<Id | null>(null)
 const orderList = computed(() => orders.value)
 function clearDetails() { Object.keys(orderDetails).forEach(key => delete orderDetails[key]) }
 function reset() {
  orders.value = []; ordersLoading.value = false; ordersError.value = ''; orderNotice.value = ''; paymentAction.value = ''
  orderPage.value = 1; orderTotal.value = 0; clearDetails(); orderDetailLoading.value = null; receiptAction.value = null; receiptConfirmId.value = null
 }
 const scope = useSessionScope(reset)
 let listRequest: ReturnType<typeof scope.request> | undefined
 async function loadOrders({ silent = false, page = orderPage.value } = {}) {
  receiptConfirmId.value = null
  if (currentUser.value?.role !== UserRole.CUSTOMER) { reset(); if (!silent) orderNotice.value = '请先登录后查看订单。'; return }
  listRequest?.abort()
  const request = scope.request(); listRequest = request; ordersLoading.value = true
  if (!silent) ordersError.value = ''
  try {
   const result = await fetchOrders(page, 10, request.signal)
   if (request.valid()) { orders.value = result.list; orderPage.value = result.page; orderTotal.value = result.total; clearDetails() }
  } catch (cause) { if (request.valid() && !isCancelled(cause)) { orders.value = []; ordersError.value = orderErrorMessage(cause) } }
  finally { request.done(); if (request.valid() && listRequest === request) ordersLoading.value = false }
 }
 function clearOrderMessages() { ordersError.value = ''; orderNotice.value = '' }
 async function toggleOrderDetails(order: OrderSummary) {
  if (orderDetails[order.id]) { delete orderDetails[order.id]; return }
  const request = scope.request(); orderDetailLoading.value = order.id
  try { const detail = await fetchOrder(order.id, request.signal); if (request.valid()) orderDetails[order.id] = detail }
  catch (cause) { if (request.valid() && !isCancelled(cause)) ordersError.value = orderErrorMessage(cause) }
  finally { request.done(); if (request.valid()) orderDetailLoading.value = null }
 }
 async function receiveOrder(order: OrderSummary) {
  if (!currentUser.value || receiptAction.value !== null || paymentAction.value || orderDetailLoading.value !== null || order.status !== OrderStatus.SHIPPED || receiptConfirmId.value !== order.id) return
  listRequest?.abort(); ordersLoading.value = false
  const request = scope.request(); receiptAction.value = order.id; clearOrderMessages()
  try {
   const result = await confirmOrderReceipt(order.id, request.signal)
   if (!request.valid()) return
   listRequest?.abort(); ordersLoading.value = false
   const row = orders.value.find(item => item.id === order.id)
   if (row) { row.status = result.status; orderDetails[order.id] = result }
   receiptConfirmId.value = null
   orderNotice.value = '订单 ' + result.id + ' 已确认收货，租期已开始。请于 ' + formatOrderDate(result.returnDueAt) + ' 前归还。'
  } catch (cause) {
   if (request.valid() && !isCancelled(cause)) ordersError.value = cause instanceof ApiError ? orderErrorMessage(cause) : '确认结果尚未核实，请刷新订单查看；重复确认不会重置租期。'
  } finally { request.done(); if (request.valid()) receiptAction.value = null }
 }
 async function payPendingOrder(order: OrderSummary) {
  if (!currentUser.value || order.status !== OrderStatus.PENDING_PAYMENT || paymentAction.value || receiptAction.value !== null || orderDetailLoading.value !== null) return
  clearOrderMessages()
  listRequest?.abort(); ordersLoading.value = false
  const request = scope.request(); paymentAction.value = 'pay:' + order.id
  try {
   const result = await payOrder(order.id, request.signal)
   if (!request.valid()) return
   orderNotice.value = '订单 ' + result.id + ' 支付结果已确认，当前状态为' + orderStatusLabel(result.status) + '。'
   await loadOrders({ silent: true })
  } catch (cause) {
   if (request.valid() && !isCancelled(cause)) { ordersError.value = paymentErrorMessage(cause); await loadOrders({ silent: true }) }
  } finally { request.done(); if (request.valid()) paymentAction.value = '' }
 }
 watch(() => session.identity, () => { if (currentUser.value?.role === UserRole.CUSTOMER) void loadOrders({ silent: true }) }, { immediate: true })
 onActivated(() => { if (currentUser.value?.role === UserRole.CUSTOMER && receiptAction.value === null && !paymentAction.value) void loadOrders({ silent: true }) })
 watch(() => route.query.created, created => {
  if (typeof created === 'string') {
   orderNotice.value = '订单 ' + created + ' 已创建，请核对下方订单状态。'
   void router.replace({ query: { ...route.query, created: undefined } })
  }
 }, { immediate: true })
 return { currentUser, orderNotice, ordersError, ordersLoading, orderList, orderDetailLoading, orderDetails, receiptAction, receiptConfirmId, paymentAction, orderTotal, orderPage, loadOrders, toggleOrderDetails, receiveOrder, payPendingOrder }
}
