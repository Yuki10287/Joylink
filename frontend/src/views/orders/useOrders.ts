import { computed, onActivated, onDeactivated, onMounted, onScopeDispose, reactive, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { useRoute, useRouter } from 'vue-router'
import { cancelOrder, confirmOrderReceipt, fetchOrder, fetchOrders, submitOrderReturn } from '../../api/order'
import { payOrder } from '../../api/payment'
import { isCancelled } from '../../api/http'
import { OrderStatus, UserRole } from '../../domain/enums'
import type { Id, Order, OrderSummary } from '../../domain/types'
import { useSessionStore } from '../../stores/session'
import { useSessionScope } from '../../shared/sessionScope'
import { orderErrorMessage } from '../../shared/errors'
import { formatOrderDate, orderStatusLabel } from '../../shared/format'

type OrderAction = 'payment' | 'receipt' | 'cancellation' | 'return'
export function useOrders() {
  const session = useSessionStore(),
    route = useRoute(),
    router = useRouter()
  const { currentUser } = storeToRefs(session)
  const orderList = ref<OrderSummary[]>([])
  const ordersLoading = ref(false),
    ordersError = ref(''),
    orderNotice = ref('')
  const orderPage = ref(1),
    orderTotal = ref(0)
  const status = ref<OrderStatus | ''>(''),
    overdueOnly = ref(false)
  const orderDetails = reactive<Record<Id, Order>>({})
  const orderDetailLoading = ref<Id | null>(null),
    receiptConfirmId = ref<Id | null>(null)
  const action = ref<{ id: Id; kind: OrderAction } | null>(null)
  const actionBusy = computed(() => action.value !== null)
  const receiptAction = computed(() => (action.value?.kind === 'receipt' ? action.value.id : null))
  const returnOrder = ref<OrderSummary | null>(null),
    returnTracking = ref('')
  const now = ref(Date.now())
  let timer: ReturnType<typeof setInterval> | undefined
  function stopClock() {
    clearInterval(timer)
    timer = undefined
  }
  function startClock() {
    stopClock()
    now.value = Date.now()
    timer = setInterval(() => {
      now.value = Date.now()
    }, 1000)
  }
  onMounted(startClock)
  onDeactivated(stopClock)
  onScopeDispose(stopClock)
  function clearDetails() {
    Object.keys(orderDetails).forEach((key) => delete orderDetails[key])
  }
  function reset() {
    orderList.value = []
    ordersLoading.value = false
    ordersError.value = ''
    orderNotice.value = ''
    action.value = null
    orderPage.value = 1
    orderTotal.value = 0
    status.value = ''
    overdueOnly.value = false
    clearDetails()
    orderDetailLoading.value = null
    receiptConfirmId.value = null
    returnOrder.value = null
    returnTracking.value = ''
  }
  const scope = useSessionScope(reset)
  let listRequest: ReturnType<typeof scope.request> | undefined
  async function loadOrders({ silent = false, page = orderPage.value } = {}) {
    if (actionBusy.value) return
    receiptConfirmId.value = null
    if (currentUser.value?.role !== UserRole.CUSTOMER) {
      reset()
      return
    }
    listRequest?.abort()
    const request = scope.request()
    listRequest = request
    ordersLoading.value = true
    if (!silent) {
      ordersError.value = ''
      orderNotice.value = ''
    }
    try {
      const result = await fetchOrders(
        { page, pageSize: 10, status: status.value, overdue: overdueOnly.value || undefined },
        request.signal,
      )
      if (request.valid()) {
        orderList.value = result.list
        orderPage.value = result.page
        orderTotal.value = result.total
        clearDetails()
      }
    } catch (cause) {
      if (request.valid() && !isCancelled(cause)) ordersError.value = orderErrorMessage(cause)
    } finally {
      request.done()
      if (request.valid() && listRequest === request) ordersLoading.value = false
    }
  }
  function applyOrder(result: Order) {
    const index = orderList.value.findIndex((item) => item.id === result.id)
    if (index !== -1) orderList.value[index] = result
    orderDetails[result.id] = result
    if (result.returnSubmittedAt) {
      returnOrder.value = null
      returnTracking.value = ''
    }
  }
  async function toggleOrderDetails(order: OrderSummary) {
    if (actionBusy.value || orderDetailLoading.value !== null) return
    if (orderDetails[order.id]) {
      delete orderDetails[order.id]
      return
    }
    const request = scope.request()
    orderDetailLoading.value = order.id
    try {
      const detail = await fetchOrder(order.id, request.signal)
      if (request.valid()) applyOrder(detail)
    } catch (cause) {
      if (request.valid() && !isCancelled(cause)) ordersError.value = orderErrorMessage(cause)
    } finally {
      request.done()
      if (request.valid()) orderDetailLoading.value = null
    }
  }
  async function performOrderAction(order: OrderSummary, kind: OrderAction) {
    if (
      currentUser.value?.role !== UserRole.CUSTOMER ||
      actionBusy.value ||
      orderDetailLoading.value !== null
    )
      return
    listRequest?.abort()
    ordersLoading.value = false
    const request = scope.request()
    action.value = { id: order.id, kind }
    ordersError.value = ''
    orderNotice.value = ''
    try {
      const result =
        kind === 'payment'
          ? await payOrder(order.id, request.signal)
          : kind === 'receipt'
            ? await confirmOrderReceipt(order.id, request.signal)
            : kind === 'cancellation'
              ? await cancelOrder(order.id, request.signal)
              : await submitOrderReturn(order.id, returnTracking.value, request.signal)
      if (!request.valid()) return
      applyOrder(result)
      receiptConfirmId.value = null
      orderNotice.value =
        kind === 'receipt' && result.status === OrderStatus.RENTING
          ? '订单 ' +
            result.id +
            ' 已确认收货，租期已开始。请于 ' +
            formatOrderDate(result.returnDueAt) +
            ' 前归还。'
          : '订单 ' + result.id + ' 操作结果已确认，当前状态为' + orderStatusLabel(result.status) + '。'
    } catch (cause) {
      if (!request.valid() || isCancelled(cause)) return
      ordersError.value = orderErrorMessage(cause)
      try {
        const saved = await fetchOrder(order.id, request.signal)
        if (request.valid()) {
          applyOrder(saved)
          orderNotice.value =
            '已重新读取订单，当前状态为' + orderStatusLabel(saved.status) + '，请以下方保存结果为准。'
        }
      } catch (readFailure) {
        if (request.valid() && !isCancelled(readFailure))
          ordersError.value +=
            '；订单结果核对失败：' + orderErrorMessage(readFailure) + '。请刷新核对后再操作。'
      }
    } finally {
      request.done()
      if (request.valid()) action.value = null
    }
  }
  function receiveOrder(order: OrderSummary) {
    if (order.status === OrderStatus.SHIPPED && receiptConfirmId.value === order.id)
      return performOrderAction(order, 'receipt')
  }
  function payPendingOrder(order: OrderSummary) {
    if (order.status === OrderStatus.PENDING_PAYMENT) return performOrderAction(order, 'payment')
  }
  function cancelCustomerOrder(order: OrderSummary) {
    if ([OrderStatus.PENDING_PAYMENT, OrderStatus.PENDING_SHIPMENT].includes(order.status))
      return performOrderAction(order, 'cancellation')
  }
  function openReturn(order: OrderSummary) {
    if (!actionBusy.value && order.status === OrderStatus.RENTING) {
      returnOrder.value = order
      returnTracking.value = ''
    }
  }
  function returnCustomerOrder() {
    if (returnOrder.value?.status === OrderStatus.RENTING)
      return performOrderAction(returnOrder.value, 'return')
  }
  watch(
    () => session.identity,
    () => {
      if (currentUser.value?.role === UserRole.CUSTOMER) void loadOrders({ silent: true })
    },
    { immediate: true },
  )
  onActivated(() => {
    startClock()
    if (currentUser.value?.role === UserRole.CUSTOMER) void loadOrders({ silent: true })
  })
  watch(
    () => route.query.created,
    (created) => {
      if (typeof created === 'string') {
        status.value = ''
        overdueOnly.value = false
        orderPage.value = 1
        orderNotice.value = '订单 ' + created + ' 已创建，请核对下方订单状态。'
        void loadOrders({ silent: true, page: 1 })
        void router.replace({ query: { ...route.query, created: undefined } })
      }
    },
    { immediate: true },
  )
  return {
    currentUser,
    orderNotice,
    ordersError,
    ordersLoading,
    orderList,
    orderDetailLoading,
    orderDetails,
    receiptAction,
    receiptConfirmId,
    action,
    actionBusy,
    orderTotal,
    orderPage,
    status,
    overdueOnly,
    now,
    returnOrder,
    returnTracking,
    loadOrders,
    toggleOrderDetails,
    receiveOrder,
    payPendingOrder,
    cancelCustomerOrder,
    openReturn,
    returnCustomerOrder,
  }
}
