<!-- AI 辅助：本页交互骨架经 Codex 协助整理，目录与认证契约和业务范围由项目使用者确认。 -->
<script setup>
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { allowedView, viewFromHash } from './api/navigation'

import { fetchGameById, fetchGames } from './api/catalog'
import { AuthApiError, fetchCurrentUser, login, logout, register } from './api/auth'
import {
  CartApiError,
  addCartItem,
  fetchCart,
  removeCartItem,
  updateCart,
} from './api/cart'
import {
  AddressApiError,
  createAddress,
  deleteAddress,
  fetchAddresses,
  setDefaultAddress,
  updateAddress,
} from './api/address'
import { OrderApiError, createOrder, fetchOrders, fetchOrder, confirmOrderReceipt } from './api/order'
import { PaymentApiError, payOrder } from './api/payment'
import AdminOrders from './components/AdminOrders.vue'

const DEFAULT_PAGE_SIZE = 12

const filters = reactive({
  keyword: '',
  categoryId: '',
  languageCode: '',
  players: '',
  availableOnly: false,
})

const items = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(DEFAULT_PAGE_SIZE)
const loading = ref(false)
const errorMessage = ref('')
const detailOpen = ref(false)
const detailLoading = ref(false)
const detailError = ref('')
const selectedGame = ref(null)

const authMode = ref('login')
const authForm = reactive({
  email: '',
  nickname: '',
  password: '',
  confirmPassword: '',
})
const currentUser = ref(null)
const authChecking = ref(true)
const activeView = ref(viewFromHash(window.location.hash))
const viewTitles = { catalog: '卡带库', cart: '我的租赁车', orders: '我的订单', account: '账户与地址', admin: '管理后台' }
function navigate(view) {
  window.location.hash = `/${allowedView(view, currentUser.value, authChecking.value)}`
}
function syncView() {
  activeView.value = allowedView(viewFromHash(window.location.hash), currentUser.value, authChecking.value)
  closeDetail()
  window.scrollTo({ top: 0 })
}
watch([currentUser, authChecking], () => {
  const requested = viewFromHash(window.location.hash)
  const permitted = allowedView(requested, currentUser.value, authChecking.value)
  if (permitted !== requested) navigate(permitted)
})
const authLoading = ref(false)
const authError = ref('')
const authSuccess = ref('')
const cart = ref(null)
const cartLoading = ref(false)
const cartError = ref('')
const cartNotice = ref('')
const cartAction = ref('')
const addresses = ref([])
const addressLoading = ref(false)
const addressError = ref('')
const addressNotice = ref('')
const addressAction = ref('')
const addressFormOpen = ref(false)
const addressEditingId = ref(null)
const addressForm = reactive(createEmptyAddressForm())
const selectedAddressId = ref('')
const orders = ref([])
const ordersLoading = ref(false)
const ordersError = ref('')
const orderNotice = ref('')
const orderAction = ref('')
const paymentAction = ref('')
const orderPage = ref(1)
const orderTotal = ref(0)
const orderDetails = reactive({})
const orderDetailLoading = ref(null)
const receiptConfirmId = ref(null)
const receiptAction = ref(null)
let receiptController

let listController
let detailController
let authController
let cartController
let addressController
let orderController
let orderCreateController
let paymentController
let latestListRequest = 0

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))
const hasActiveFilters = computed(() =>
  Boolean(
    filters.keyword.trim() ||
      filters.categoryId ||
      filters.languageCode.trim() ||
      filters.players ||
      filters.availableOnly,
  ),
)

const emptyTitle = computed(() =>
  hasActiveFilters.value ? '没有匹配的卡带' : '目录暂时为空',
)

const emptyDescription = computed(() =>
  hasActiveFilters.value
    ? '可以调整筛选条件后重新查询。'
    : '接口当前返回空列表，页面不会自行填入演示数据。',
)

const cartItems = computed(() => (Array.isArray(cart.value?.items) ? cart.value.items : []))
const cartGameIds = computed(() => new Set(cartItems.value.map((item) => Number(item.gameId))))
const cartItemCount = computed(() => cartItems.value.length)
const addressList = computed(() => (Array.isArray(addresses.value) ? addresses.value : []))
const addressFormTitle = computed(() => (addressEditingId.value ? '编辑收货地址' : '新增收货地址'))
const selectedAddress = computed(() =>
  addressList.value.find((address) => String(address.id) === String(selectedAddressId.value)) || null,
)
const orderList = computed(() => (Array.isArray(orders.value) ? orders.value : []))
const canCreateOrder = computed(() =>
  Boolean(currentUser.value && cartItemCount.value > 0 && selectedAddress.value && !orderAction.value),
)

function currentParams() {
  return {
    page: page.value,
    size: pageSize.value,
    keyword: filters.keyword.trim(),
    categoryId: filters.categoryId,
    languageCode: filters.languageCode.trim(),
    players: filters.players,
    availableOnly: filters.availableOnly ? true : undefined,
  }
}

async function loadGames({ resetPage = false } = {}) {
  if (resetPage) {
    page.value = 1
  }

  listController?.abort()
  listController = new AbortController()
  const requestId = ++latestListRequest
  loading.value = true
  errorMessage.value = ''

  try {
    const result = await fetchGames(currentParams(), listController.signal)
    if (requestId !== latestListRequest) {
      return
    }

    items.value = Array.isArray(result.items) ? result.items : []
    total.value = Number.isFinite(Number(result.total)) ? Number(result.total) : 0
    page.value = Number(result.page) || page.value
    pageSize.value = Number(result.size) || pageSize.value
  } catch (error) {
    if (error.name !== 'AbortError' && requestId === latestListRequest) {
      items.value = []
      total.value = 0
      errorMessage.value = error.message || '暂时无法读取目录，请稍后重试。'
    }
  } finally {
    if (requestId === latestListRequest) {
      loading.value = false
    }
  }
}

function applyFilters() {
  loadGames({ resetPage: true })
}

function resetFilters() {
  Object.assign(filters, {
    keyword: '',
    categoryId: '',
    languageCode: '',
    players: '',
    availableOnly: false,
  })
  loadGames({ resetPage: true })
}

function changePage(nextPage) {
  const safePage = Math.min(Math.max(1, nextPage), totalPages.value)
  if (safePage !== page.value) {
    page.value = safePage
    loadGames()
  }
}

function formatMoney(value) {
  if (value === null || value === undefined || value === '') {
    return '—'
  }
  return `¥${Number(value).toFixed(2)}`
}

function formatPlayers(game) {
  if (!game.minPlayers && !game.maxPlayers) {
    return '人数信息待补充'
  }
  if (game.minPlayers === game.maxPlayers) {
    return `${game.minPlayers} 人`
  }
  return `${game.minPlayers}–${game.maxPlayers} 人`
}

function formatLanguages(languages) {
  return Array.isArray(languages) && languages.length ? languages.join(' / ') : '语言信息待补充'
}

function cartErrorMessage(error) {
  if (error instanceof CartApiError) {
    if (error.code === 'AUTHENTICATION_REQUIRED' || error.status === 401) {
      expireSession()
      return '请先登录后使用租赁车。'
    }
    if (error.code === 'GAME_NOT_RENTABLE') {
      return '该游戏当前不可加入租赁车。'
    }
    if (error.code === 'CART_ITEM_ALREADY_EXISTS') {
      return '该游戏已在租赁车中。'
    }
    if (error.code === 'CART_ITEM_NOT_FOUND') {
      return '该游戏已经不在租赁车中。'
    }
    if (error.code === 'INVALID_CART_REQUEST' || error.status === 400) {
      return '租赁车参数不符合要求，请重试。'
    }
    return error.message
  }
  return error?.message || '租赁车暂时无法使用，请稍后重试。'
}

async function loadCart({ silent = false } = {}) {
  if (!currentUser.value) {
    cart.value = null
    cartError.value = ''
    if (!silent) {
      cartNotice.value = '请先登录后使用租赁车。'
    }
    return
  }

  cartController?.abort()
  cartController = new AbortController()
  cartLoading.value = true
  if (!silent) {
    cartError.value = ''
  }

  try {
    cart.value = await fetchCart(cartController.signal)
  } catch (error) {
    if (error.name !== 'AbortError') {
      cart.value = null
      cartError.value = cartErrorMessage(error)
    }
  } finally {
    cartLoading.value = false
  }
}

function clearCartMessages() {
  cartError.value = ''
  cartNotice.value = ''
}

async function setRentalDays(rentalDays) {
  if (!currentUser.value) {
    cartNotice.value = '请先登录后调整租期。'
    return
  }
  if (!cart.value || cart.value.rentalDays === rentalDays) {
    return
  }

  clearCartMessages()
  cartAction.value = 'days'
  try {
    cart.value = await updateCart(rentalDays)
  } catch (error) {
    if (error.name !== 'AbortError') {
      cartError.value = cartErrorMessage(error)
    }
  } finally {
    cartAction.value = ''
  }
}

async function addToCart(game) {
  clearCartMessages()
  if (!currentUser.value) {
    cartNotice.value = '请先登录后加入租赁车。'
    closeDetail()
    navigate('account')
    return
  }
  if (!game?.id || cartGameIds.value.has(Number(game.id))) {
    return
  }

  cartAction.value = `add:${game.id}`
  try {
    cart.value = await addCartItem(game.id)
    cartNotice.value = `已将“${game.name}”加入租赁车。`
  } catch (error) {
    if (error.name !== 'AbortError') {
      cartError.value = cartErrorMessage(error)
      if (error.code === 'CART_ITEM_ALREADY_EXISTS') {
        await loadCart({ silent: true })
      }
    }
  } finally {
    cartAction.value = ''
  }
}

async function removeFromCart(item) {
  if (!currentUser.value || !item?.gameId) {
    return
  }

  clearCartMessages()
  cartAction.value = `remove:${item.gameId}`
  try {
    cart.value = await removeCartItem(item.gameId)
    cartNotice.value = `已移除“${item.name}”。`
  } catch (error) {
    if (error.name !== 'AbortError') {
      cartError.value = cartErrorMessage(error)
      if (error.code === 'CART_ITEM_NOT_FOUND') {
        await loadCart({ silent: true })
      }
    }
  } finally {
    cartAction.value = ''
  }
}

function isInCart(game) {
  return Boolean(game?.id && cartGameIds.value.has(Number(game.id)))
}

function cartButtonLabel(game) {
  if (!currentUser.value) {
    return '登录后加入'
  }
  if (isInCart(game)) {
    return '已在租赁车'
  }
  return cartAction.value === `add:${game.id}` ? '加入中…' : '加入租赁车'
}

function createEmptyAddressForm() {
  return {
    receiverName: '',
    phone: '',
    province: '',
    city: '',
    district: '',
    detail: '',
    postalCode: '',
    isDefault: false,
  }
}

function addressErrorMessage(error) {
  if (error instanceof AddressApiError) {
    if (error.code === 'AUTHENTICATION_REQUIRED' || error.status === 401) {
      expireSession()
      return '请先登录后管理收货地址。'
    }
    if (error.code === 'INVALID_ADDRESS_REQUEST' || error.status === 400) {
      return '地址信息不符合要求，请检查后重试。'
    }
    if (error.code === 'ADDRESS_NOT_FOUND' || error.status === 404) {
      return '该收货地址不存在，可能已被删除。'
    }
    return error.message
  }
  return error?.message || '收货地址暂时无法使用，请稍后重试。'
}

function syncSelectedAddress() {
  const current = addressList.value.find((address) => String(address.id) === String(selectedAddressId.value))
  if (current) {
    return
  }
  const preferred = addressList.value.find((address) => address.isDefault) || addressList.value[0]
  selectedAddressId.value = preferred ? String(preferred.id) : ''
}

async function loadAddresses({ silent = false } = {}) {
  if (!currentUser.value) {
    addresses.value = []
    addressError.value = ''
    if (!silent) {
      addressNotice.value = '请先登录后管理收货地址。'
    }
    return
  }

  addressController?.abort()
  addressController = new AbortController()
  addressLoading.value = true
  if (!silent) {
    addressError.value = ''
  }

  try {
    const result = await fetchAddresses(addressController.signal)
    addresses.value = Array.isArray(result) ? result : []
    syncSelectedAddress()
  } catch (error) {
    if (error.name !== 'AbortError') {
      addresses.value = []
      selectedAddressId.value = ''
      addressError.value = addressErrorMessage(error)
    }
  } finally {
    addressLoading.value = false
  }
}

function clearAddressMessages() {
  addressError.value = ''
  addressNotice.value = ''
}

function resetAddressForm() {
  Object.assign(addressForm, createEmptyAddressForm())
  addressEditingId.value = null
}

function closeAddressForm() {
  addressFormOpen.value = false
  resetAddressForm()
}

function openNewAddressForm() {
  clearAddressMessages()
  resetAddressForm()
  addressFormOpen.value = true
}

function openEditAddressForm(address) {
  clearAddressMessages()
  Object.assign(addressForm, {
    receiverName: address.receiverName || '',
    phone: address.phone || '',
    province: address.province || '',
    city: address.city || '',
    district: address.district || '',
    detail: address.detail || '',
    postalCode: address.postalCode || '',
    isDefault: Boolean(address.isDefault),
  })
  addressEditingId.value = address.id
  addressFormOpen.value = true
}

function validateAddressForm() {
  const fields = [
    ['receiverName', '收件人', 50],
    ['phone', '联系电话', 30],
    ['province', '省份', 50],
    ['city', '城市', 50],
    ['district', '区/县', 50],
    ['detail', '详细地址', 255],
  ]
  for (const [key, label, maxLength] of fields) {
    const value = String(addressForm[key] || '').trim()
    if (!value) {
      return `请输入${label}。`
    }
    if (value.length > maxLength) {
      return `${label}不能超过 ${maxLength} 个字符。`
    }
  }
  if (String(addressForm.postalCode || '').trim().length > 20) {
    return '邮政编码不能超过 20 个字符。'
  }
  return ''
}

function addressPayload() {
  return {
    receiverName: addressForm.receiverName.trim(),
    phone: addressForm.phone.trim(),
    province: addressForm.province.trim(),
    city: addressForm.city.trim(),
    district: addressForm.district.trim(),
    detail: addressForm.detail.trim(),
    postalCode: addressForm.postalCode.trim() || null,
    isDefault: Boolean(addressForm.isDefault),
  }
}

async function submitAddress() {
  clearAddressMessages()
  const validationError = validateAddressForm()
  if (validationError) {
    addressError.value = validationError
    return
  }
  if (!currentUser.value) {
    addressNotice.value = '请先登录后管理收货地址。'
    return
  }

  const editingId = addressEditingId.value
  addressAction.value = editingId ? `save:${editingId}` : 'save:new'
  try {
    const payload = addressPayload()
    if (editingId) {
      await updateAddress(editingId, payload)
      addressNotice.value = '收货地址已更新。'
    } else {
      await createAddress(payload)
      addressNotice.value = '收货地址已添加。'
    }
    closeAddressForm()
    await loadAddresses({ silent: true })
  } catch (error) {
    if (error.name !== 'AbortError') {
      addressError.value = addressErrorMessage(error)
    }
  } finally {
    addressAction.value = ''
  }
}

async function makeAddressDefault(address) {
  if (!currentUser.value || !address?.id || address.isDefault) {
    return
  }

  clearAddressMessages()
  addressAction.value = `default:${address.id}`
  try {
    await setDefaultAddress(address.id)
    addressNotice.value = '默认收货地址已更新。'
    await loadAddresses({ silent: true })
  } catch (error) {
    if (error.name !== 'AbortError') {
      addressError.value = addressErrorMessage(error)
    }
  } finally {
    addressAction.value = ''
  }
}

async function removeAddress(address) {
  if (!currentUser.value || !address?.id) {
    return
  }

  clearAddressMessages()
  addressAction.value = `delete:${address.id}`
  try {
    await deleteAddress(address.id)
    if (addressEditingId.value === address.id) {
      closeAddressForm()
    }
    addressNotice.value = '收货地址已删除。'
    await loadAddresses({ silent: true })
  } catch (error) {
    if (error.name !== 'AbortError') {
      addressError.value = addressErrorMessage(error)
      if (error.code === 'ADDRESS_NOT_FOUND') {
        await loadAddresses({ silent: true })
      }
    }
  } finally {
    addressAction.value = ''
  }
}

function orderErrorMessage(error) {
  if (error instanceof OrderApiError) {
    if (error.code === 'RECEIPT_STATE_CONFLICT') {
      return '订单状态已变化，当前不能确认收货，请刷新订单核对。'
    }
    if (error.code === 'AUTHENTICATION_REQUIRED' || error.status === 401) {
      expireSession()
      return '请先登录后查看订单。'
    }
    if (error.code === 'INVALID_ORDER_REQUEST' || error.status === 400) {
      return '下单参数不符合要求，请重新选择收货地址。'
    }
    if (error.code === 'ADDRESS_NOT_FOUND') {
      return '所选收货地址不存在，请重新选择。'
    }
    if (error.code === 'EMPTY_CART') {
      return '租赁车为空，请先加入想租的卡带。'
    }
    if (error.code === 'GAME_NOT_RENTABLE') {
      return '租赁车中有卡带已不可租，请刷新租赁车后重试。'
    }
    if (error.code === 'ORDER_NOT_FOUND' || error.status === 404) {
      return '该订单不存在，可能已被移除。'
    }
    return error.message
  }
  return error?.message || '订单暂时无法处理，请稍后重试。'
}

function paymentErrorMessage(error) {
  if (error instanceof PaymentApiError) {
    if (error.code === 'AUTHENTICATION_REQUIRED' || error.status === 401) {
      expireSession()
      return '登录状态已失效，请重新登录后支付。'
    }
    if (error.code === 'INSUFFICIENT_STOCK') {
      return '库存不足，订单仍为待支付；补充库存后可以再次尝试。'
    }
    if (error.code === 'PAYMENT_REQUEST_CONFLICT') {
      return '支付请求发生冲突，请重新点击模拟支付以获取当前请求号。'
    }
    if (error.code === 'PAYMENT_ORDER_STATE_CONFLICT') {
      return '订单状态已经变化，请刷新订单列表。'
    }
    if (error.code === 'ORDER_NOT_FOUND' || error.status === 404) {
      return '该订单不存在，可能已被移除。'
    }
    if (error.code === 'INVALID_PAYMENT_REQUEST' || error.status === 400) {
      return '支付请求参数不符合要求，请重试。'
    }
    return error.message
  }
  return error?.message || '模拟支付暂时无法完成，请稍后重试。'
}

async function receiveOrder(order) {
  if (!currentUser.value || receiptAction.value !== null || orderDetailLoading.value !== null || order.status !== 'SHIPPED' || receiptConfirmId.value !== order.id) return
  const userId = currentUser.value.id
  const request = new AbortController()
  receiptController = request
  receiptAction.value = order.id
  clearOrderMessages()
  try {
    const result = await confirmOrderReceipt(order.id, request.signal)
    if (request.signal.aborted || currentUser.value?.id !== userId) return
    const row = orders.value.find((item) => item.id === order.id)
    if (row) {
      row.status = result.status
      orderDetails[order.id] = result
    }
    receiptConfirmId.value = null
    orderNotice.value = `订单 ${result.orderNo} 已确认收货，租期已开始。请于 ${formatOrderDate(result.returnDueAt)} 前归还。`
  } catch (error) {
    if (!request.signal.aborted && currentUser.value?.id === userId) {
      ordersError.value = error instanceof OrderApiError ? orderErrorMessage(error)
        : '确认结果尚未核实，请刷新订单查看；重复确认不会重置租期。'
    }
  } finally {
    if (receiptController === request) {
      receiptAction.value = null
      receiptController = undefined
    }
  }
}

async function payPendingOrder(order) {
  if (!currentUser.value || !order?.id || order.status !== 'PENDING_PAYMENT') {
    return
  }

  clearOrderMessages()
  paymentController?.abort()
  paymentController = new AbortController()
  paymentAction.value = `pay:${order.id}`
  try {
    const result = await payOrder(order.id, paymentController.signal)
    orderNotice.value = result?.orderNo
      ? `订单 ${result.orderNo} 支付成功，已进入待发货。`
      : '模拟支付成功，订单已进入待发货。'
    await Promise.all([loadOrders({ silent: true }), loadGames()])
  } catch (error) {
    if (error.name !== 'AbortError') {
      ordersError.value = paymentErrorMessage(error)
      await loadOrders({ silent: true })
    }
  } finally {
    paymentAction.value = ''
  }
}

async function loadOrders({ silent = false, page = orderPage.value } = {}) {
  receiptConfirmId.value = null
  if (!currentUser.value) {
    orders.value = []
    ordersError.value = ''
    if (!silent) {
      orderNotice.value = '请先登录后查看订单。'
    }
    return
  }

  orderController?.abort()
  orderController = new AbortController()
  ordersLoading.value = true
  if (!silent) {
    ordersError.value = ''
  }

  try {
    const result = await fetchOrders(page, 10, orderController.signal)
    orders.value = result.items
    orderPage.value = result.page
    orderTotal.value = result.total
    Object.keys(orderDetails).forEach((key) => delete orderDetails[key])
  } catch (error) {
    if (error.name !== 'AbortError') {
      orders.value = []
      ordersError.value = orderErrorMessage(error)
    }
  } finally {
    ordersLoading.value = false
  }
}

function clearOrderMessages() {
  ordersError.value = ''
  orderNotice.value = ''
}

async function toggleOrderDetails(order) {
  if (orderDetails[order.id]) {
    delete orderDetails[order.id]
    return
  }
  const userId = currentUser.value?.id
  orderDetailLoading.value = order.id
  try {
    const detail = await fetchOrder(order.id)
    if (currentUser.value?.id === userId) orderDetails[order.id] = detail
  } catch (error) {
    ordersError.value = orderErrorMessage(error)
  } finally {
    orderDetailLoading.value = null
  }
}

async function createPendingOrder() {
  clearOrderMessages()
  if (!currentUser.value) {
    orderNotice.value = '请先登录后创建订单。'
    return
  }
  if (!cartItemCount.value) {
    ordersError.value = '租赁车为空，请先加入想租的卡带。'
    return
  }
  if (!selectedAddress.value) {
    ordersError.value = '请选择一个收货地址。'
    return
  }

  orderCreateController?.abort()
  orderCreateController = new AbortController()
  orderAction.value = 'create'
  try {
    const result = await createOrder(Number(selectedAddressId.value), orderCreateController.signal)
    orderNotice.value = result?.orderNo
      ? `订单 ${result.orderNo} 已创建，当前状态为待支付。`
      : '待支付订单已创建。'
    await Promise.all([loadCart({ silent: true }), loadOrders({ silent: true, page: 1 })])
    if (currentUser.value) navigate('orders')
  } catch (error) {
    if (error.name !== 'AbortError') {
      ordersError.value = orderErrorMessage(error)
      if (error.code === 'ADDRESS_NOT_FOUND') {
        await loadAddresses({ silent: true })
      }
      if (error.code === 'EMPTY_CART' || error.code === 'GAME_NOT_RENTABLE') {
        await loadCart({ silent: true })
      }
    }
  } finally {
    orderAction.value = ''
  }
}

function orderStatusLabel(status) {
  const labels = {
    PENDING_PAYMENT: '待支付',
    PENDING_SHIPMENT: '待发货',
    SHIPPED: '已发货',
    RENTING: '租赁中',
    RETURN_REQUESTED: '待归还',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
  }
  return labels[status] || status || '未知状态'
}

function formatOrderDate(value) {
  if (!value) {
    return '创建时间待补充'
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return String(value)
  }
  return date.toLocaleString('zh-CN', { dateStyle: 'medium', timeStyle: 'short' })
}

function orderItemsLabel(order) {
  const names = Array.isArray(order?.items)
    ? order.items.map((item) => item.gameName).filter(Boolean)
    : []
  if (!names.length) {
    return '暂无条目'
  }
  return names.join('、')
}

function orderAddressLabel(address) {
  if (!address) {
    return '地址快照暂缺'
  }
  return `${address.receiverName || ''} ${address.phone || ''} · ${address.province || ''} ${address.city || ''} ${address.district || ''} ${address.detail || ''}`.trim()
}

async function openDetail(game) {
  detailController?.abort()
  detailController = new AbortController()
  detailOpen.value = true
  detailLoading.value = true
  detailError.value = ''
  selectedGame.value = game

  try {
    selectedGame.value = await fetchGameById(game.id, detailController.signal)
  } catch (error) {
    if (error.name !== 'AbortError') {
      detailError.value = error.message || '暂时无法读取卡带详情。'
    }
  } finally {
    if (detailOpen.value) {
      detailLoading.value = false
    }
  }
}

function closeDetail() {
  detailOpen.value = false
  detailController?.abort()
  detailController = undefined
}

function utf8ByteLength(value) {
  return new TextEncoder().encode(value).length
}

function validateAuthForm() {
  const email = authForm.email.trim()
  if (!email) {
    return '请输入邮箱。'
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    return '请输入有效的邮箱地址。'
  }

  if (authMode.value === 'register') {
    if (!authForm.nickname.trim()) {
      return '请输入昵称。'
    }
    if (authForm.nickname.trim().length > 50) {
      return '昵称不能超过 50 个字符。'
    }
  }

  if (!authForm.password) {
    return '请输入密码。'
  }
  const passwordBytes = utf8ByteLength(authForm.password)
  if (passwordBytes < 8 || passwordBytes > 72) {
    return '密码需要为 8–72 个 UTF-8 字节。'
  }
  if (authMode.value === 'register' && authForm.password !== authForm.confirmPassword) {
    return '两次输入的密码不一致。'
  }
  return ''
}

function switchAuthMode(mode) {
  authMode.value = mode
  authError.value = ''
  authSuccess.value = ''
  authForm.password = ''
  authForm.confirmPassword = ''
  if (mode === 'login') {
    authForm.nickname = ''
  }
}

function authErrorMessage(error) {
  if (error instanceof AuthApiError) {
    if (error.code === 'EMAIL_ALREADY_REGISTERED') {
      return '该邮箱已注册，可以直接登录。'
    }
    if (error.code === 'INVALID_CREDENTIALS' || error.status === 401) {
      return '邮箱或密码错误。'
    }
    if (error.code === 'INVALID_REQUEST' || error.status === 400) {
      return '提交的信息不符合要求，请检查后重试。'
    }
    return error.message
  }
  return error?.message || '认证请求暂时无法完成，请稍后重试。'
}

async function refreshCurrentUser() {
  authController?.abort()
  authController = new AbortController()
  authChecking.value = true
  try {
    currentUser.value = await fetchCurrentUser(authController.signal)
  } catch (error) {
    if (error.name !== 'AbortError' && error.status !== 401) {
      authError.value = '暂时无法确认登录状态，请稍后重试。'
    }
    currentUser.value = null
    cart.value = null
    addresses.value = []
    selectedAddressId.value = ''
    orders.value = []
  } finally {
    authChecking.value = false
  }
  if (currentUser.value) {
    await loadCart({ silent: true })
    await loadAddresses({ silent: true })
    await loadOrders({ silent: true })
  }
}

async function submitAuth() {
  authError.value = ''
  authSuccess.value = ''
  const validationError = validateAuthForm()
  if (validationError) {
    authError.value = validationError
    return
  }

  authLoading.value = true
  try {
    if (authMode.value === 'register') {
      await register({
        email: authForm.email.trim(),
        nickname: authForm.nickname.trim(),
        password: authForm.password,
      })
      authMode.value = 'login'
      authForm.nickname = ''
      authForm.password = ''
      authForm.confirmPassword = ''
      authSuccess.value = '注册成功，请使用新账户登录。'
    } else {
      currentUser.value = await login({
        email: authForm.email.trim(),
        password: authForm.password,
      })
      await loadCart({ silent: true })
      await loadAddresses({ silent: true })
      await loadOrders({ silent: true })
      authForm.password = ''
      authForm.confirmPassword = ''
      if (currentUser.value) {
        authSuccess.value = `登录成功，欢迎回来，${currentUser.value.nickname}。`
      }
    }
  } catch (error) {
    if (error.name !== 'AbortError') {
      authError.value = authErrorMessage(error)
    }
  } finally {
    authLoading.value = false
  }
}

function clearAuthenticatedState() {
  receiptController?.abort()
  receiptController = undefined
  receiptAction.value = null
  receiptConfirmId.value = null
  cartController?.abort()
  cartController = undefined
  addressController?.abort()
  addressController = undefined
  orderController?.abort()
  orderController = undefined
  orderCreateController?.abort()
  orderCreateController = undefined
  paymentController?.abort()
  paymentController = undefined
  currentUser.value = null
  cart.value = null
  addresses.value = []
  selectedAddressId.value = ''
  orders.value = []
  ordersError.value = ''
  orderAction.value = ''
  paymentAction.value = ''
  orderPage.value = 1
  orderTotal.value = 0
  Object.keys(orderDetails).forEach((key) => delete orderDetails[key])
  clearCartMessages()
  clearAddressMessages()
  clearOrderMessages()
  closeAddressForm()
  authMode.value = 'login'
  authForm.password = ''
  authForm.confirmPassword = ''
}

function expireSession() {
  clearAuthenticatedState()
  authSuccess.value = ''
  authError.value = '登录状态已失效，请重新登录。'
  navigate('account')
}

async function logoutCurrentUser() {
  authError.value = ''
  authSuccess.value = ''
  authLoading.value = true
  try {
    await logout()
    clearAuthenticatedState()
    authSuccess.value = '已退出登录。'
  } catch (error) {
    authError.value = authErrorMessage(error)
  } finally {
    authLoading.value = false
  }
}

onMounted(() => {
  window.addEventListener('hashchange', syncView)
  loadGames()
  refreshCurrentUser()
})
onUnmounted(() => window.removeEventListener('hashchange', syncView))
</script>

<template>
  <div class="joylink-site">
    <a class="skip-link" href="#main-content" @click.prevent="$refs.mainContent.focus()">跳到主要内容</a>
    <header class="site-header">
      <div class="site-header-inner">
        <a class="site-logo" href="#/catalog" aria-label="JoyLink 首页"><span class="logo-mark" aria-hidden="true">J<span>•</span></span>JoyLink<span class="logo-caption">卡带租赁</span></a>
        <nav class="site-nav" aria-label="主导航">
          <a href="#/catalog" :aria-current="activeView === 'catalog' ? 'page' : undefined">卡带库</a>
          <a href="#/cart" :aria-current="activeView === 'cart' ? 'page' : undefined">租赁车<span v-if="cartItemCount" class="nav-count">{{ cartItemCount }}</span></a>
          <a href="#/orders" :aria-current="activeView === 'orders' ? 'page' : undefined">我的订单</a>
          <a v-if="currentUser?.role === 'ADMIN'" href="#/admin" :aria-current="activeView === 'admin' ? 'page' : undefined">管理后台</a>
        </nav>
        <a class="account-link" href="#/account" :aria-current="activeView === 'account' ? 'page' : undefined"><span class="account-dot" aria-hidden="true"></span>{{ authChecking ? '账户' : currentUser ? currentUser.nickname : '登录 / 注册' }}</a>
      </div>
    </header>
    <main id="main-content" ref="mainContent" tabindex="-1" class="catalog-shell">
    <section v-show="activeView === 'catalog'" class="catalog-hero" aria-labelledby="page-title">
      <div class="hero-copy">
        <p class="eyebrow">LESS TO BUY. MORE TO PLAY.</p>
        <h1 id="page-title">下一段冒险，<br>不必买下。</h1>
        <p class="hero-description">想玩的卡带，租来试试。<br>在 JoyLink，让每一次好奇都有新的开始。</p>
        <a class="hero-cta" href="#catalog-browse" @click.prevent="$refs.catalogBrowse.scrollIntoView({ behavior: 'smooth' })">发现想玩的游戏 <span aria-hidden="true">↗</span></a>
        <p class="hero-note">Switch 实体卡带 · 3 / 7 / 14 天灵活租期</p>
      </div>
      <div class="hero-art" aria-hidden="true">
        <span class="art-orbit"></span><span class="art-spark">✳</span>
        <div class="art-ticket"><span>NEW ADVENTURE</span><strong>随时，开玩。</strong><span>YOUR NEXT PLAY / JOYLINK</span></div>
        <svg class="console-art" viewBox="0 0 480 290" fill="none">
          <rect x="24" y="66" width="432" height="186" rx="45" fill="#242b30"/>
          <path d="M69 66H92V252H69C44 252 24 232 24 207V111C24 86 44 66 69 66Z" fill="#ef725d"/>
          <path d="M388 66H411C436 66 456 86 456 111V207C456 232 436 252 411 252H388V66Z" fill="#c3d3bb"/>
          <rect x="104" y="80" width="272" height="158" rx="9" fill="#ece9d9"/>
          <circle cx="282" cy="117" r="23" fill="#efba66"/>
          <path d="M104 211L171 128L258 226L322 164L376 221V238H104Z" fill="#8b9d86"/>
          <path d="M104 227L218 175L296 238H104Z" fill="#485f52"/>
          <circle cx="58" cy="117" r="16" fill="#343a3c"/><path d="M48 180H68M58 170V190" stroke="#343a3c" stroke-width="8" stroke-linecap="round"/>
          <circle cx="422" cy="197" r="16" fill="#343a3c"/><g fill="#343a3c"><circle cx="422" cy="110" r="6"/><circle cx="422" cy="140" r="6"/><circle cx="407" cy="125" r="6"/><circle cx="437" cy="125" r="6"/></g>
        </svg>
        <span class="art-caption">借一份快乐，开启新世界。</span>
      </div>
    </section>
    <div v-show="activeView === 'catalog'" class="rental-steps" aria-label="租赁流程"><span><b>01</b> 挑选喜欢的卡带</span><span><b>02</b> 选择租期并下单</span><span><b>03</b> 确认收货，开始畅玩</span></div>
    <header v-if="activeView !== 'catalog'" class="page-heading"><p class="eyebrow">JOYLINK / {{ activeView.toUpperCase() }}</p><h1>{{ viewTitles[activeView] }}</h1><a href="#/catalog">← 继续挑选卡带</a></header>
    <div v-if="!currentUser && !authChecking && ['cart', 'orders'].includes(activeView)" class="signin-prompt"><p>登录后，把想玩的卡带和租赁记录留在这里。</p><a href="#/account" class="hero-cta">登录 / 注册 →</a></div>
    <div v-if="activeView === 'catalog' && (cartNotice || cartError)" class="site-notice" role="status"><span>{{ cartError || cartNotice }}</span><a href="#/cart">查看租赁车 →</a></div>
    <div v-if="activeView === 'orders' && orderNotice" class="site-notice" role="status">{{ orderNotice }}</div>
    <p v-if="activeView === 'orders' && ordersError && orderList.length" class="auth-message auth-error" role="alert">{{ ordersError }}</p>

    <section v-show="activeView === 'account'" class="auth-panel" aria-labelledby="auth-title">
      <div class="section-heading auth-heading">
        <div>
          <p class="eyebrow">ACCOUNT</p>
          <h2 id="auth-title">{{ currentUser ? '当前账户' : authMode === 'login' ? '登录 JoyLink' : '创建顾客账户' }}</h2>
        </div>
        <p class="section-hint">登录后可继续使用需要身份的功能</p>
      </div>

      <div v-if="authChecking" class="auth-status" role="status">正在确认登录状态…</div>

      <div v-else-if="currentUser" class="auth-session">
        <div>
          <p class="auth-user-name">{{ currentUser.nickname }}</p>
          <p class="auth-user-meta">{{ currentUser.email }} · {{ currentUser.role === 'ADMIN' ? '管理员' : '顾客' }}</p>
        </div>
        <button class="secondary-button auth-action" type="button" :disabled="authLoading" @click="logoutCurrentUser">
          {{ authLoading ? '处理中…' : '退出登录' }}
        </button>
      </div>

      <template v-else>
        <div class="auth-tabs" role="tablist" aria-label="认证方式">
          <button
            type="button"
            :class="['auth-tab', { active: authMode === 'login' }]"
            :aria-selected="authMode === 'login'"
            role="tab"
            @click="switchAuthMode('login')"
          >
            登录
          </button>
          <button
            type="button"
            :class="['auth-tab', { active: authMode === 'register' }]"
            :aria-selected="authMode === 'register'"
            role="tab"
            @click="switchAuthMode('register')"
          >
            注册
          </button>
        </div>

        <form class="auth-form" novalidate @submit.prevent="submitAuth">
          <label>
            <span>邮箱</span>
            <input
              v-model="authForm.email"
              type="email"
              name="email"
              autocomplete="email"
              placeholder="you@example.com"
              required
            />
          </label>

          <label v-if="authMode === 'register'">
            <span>昵称</span>
            <input
              v-model="authForm.nickname"
              type="text"
              name="nickname"
              autocomplete="nickname"
              maxlength="50"
              placeholder="用于展示的昵称"
              required
            />
          </label>

          <label>
            <span>密码</span>
            <input
              v-model="authForm.password"
              type="password"
              name="password"
              :autocomplete="authMode === 'login' ? 'current-password' : 'new-password'"
              minlength="8"
              maxlength="72"
              placeholder="8–72 个 UTF-8 字节"
              required
            />
          </label>

          <label v-if="authMode === 'register'">
            <span>确认密码</span>
            <input
              v-model="authForm.confirmPassword"
              type="password"
              name="confirmPassword"
              autocomplete="new-password"
              minlength="8"
              maxlength="72"
              placeholder="再次输入密码"
              required
            />
          </label>

          <button class="primary-button auth-submit" type="submit" :disabled="authLoading">
            {{ authLoading ? '提交中…' : authMode === 'login' ? '登录' : '注册' }}
          </button>
        </form>
      </template>

      <p v-if="authError" class="auth-message auth-error" role="alert">{{ authError }}</p>
      <p v-if="authSuccess" class="auth-message auth-success" role="status">{{ authSuccess }}</p>
    </section>

    <AdminOrders v-if="currentUser?.role === 'ADMIN' && activeView === 'admin'" :key="currentUser.id"
      @session-expired="expireSession" @permission-denied="refreshCurrentUser" />

    <section v-show="activeView === 'cart'" class="cart-panel" aria-labelledby="cart-title">
      <div class="section-heading cart-heading">
        <div>
          <p class="eyebrow">RENTAL CART</p>
          <h2 id="cart-title">我的租赁车</h2>
        </div>
        <p class="section-hint">
          {{ currentUser ? `${cartItemCount} 款卡带` : '登录后管理待租卡带' }}
        </p>
      </div>

      <div v-if="!currentUser" class="cart-guest">
        <p class="state-title">登录后加入租赁车</p>
        <p>先浏览目录，登录后即可保存卡带和租期。</p>
      </div>

      <div v-else-if="cartLoading" class="cart-state" role="status">正在读取租赁车…</div>

      <div v-else-if="cartError && !cart" class="cart-state cart-error" role="alert">
        <p>{{ cartError }}</p>
        <button class="secondary-button" type="button" @click="loadCart()">再试一次</button>
      </div>

      <template v-else-if="cart">
        <div class="cart-toolbar">
          <span class="cart-label">统一租期</span>
          <div class="rental-days" role="group" aria-label="选择租期">
            <button
              v-for="days in [3, 7, 14]"
              :key="days"
              type="button"
              :class="['rental-day', { active: cart.rentalDays === days }]"
              :disabled="Boolean(cartAction)"
              @click="setRentalDays(days)"
            >
              {{ days }} 天
            </button>
          </div>
        </div>

        <div v-if="cartItems.length" class="cart-layout">
          <ul class="cart-items">
            <li v-for="item in cartItems" :key="item.id || item.gameId" class="cart-item">
              <div class="cart-item-cover cover-frame">
                <img v-if="item.coverUrl" :src="item.coverUrl" :alt="`${item.name} 封面`" />
                <span v-else class="cover-placeholder">无封面</span>
              </div>
              <div class="cart-item-info">
                <h3>{{ item.name }}</h3>
                <p>{{ formatMoney(item.dailyRent) }} / 天 · 押金 {{ formatMoney(item.deposit) }}</p>
                <p class="cart-stock">可租库存 {{ item.availableQuantity ?? 0 }} / {{ item.totalQuantity ?? 0 }}</p>
              </div>
              <button
                class="cart-remove"
                type="button"
                :disabled="Boolean(cartAction)"
                @click="removeFromCart(item)"
              >
                {{ cartAction === `remove:${item.gameId}` ? '移除中…' : '移除' }}
              </button>
            </li>
          </ul>

          <aside class="cart-summary" aria-label="租赁车金额汇总">
            <div><span>租金</span><strong>{{ formatMoney(cart.rentAmount) }}</strong></div>
            <div><span>押金</span><strong>{{ formatMoney(cart.depositAmount) }}</strong></div>
            <div class="cart-total"><span>应付总额</span><strong>{{ formatMoney(cart.payableAmount) }}</strong></div>
          </aside>
        </div>

        <div v-else class="cart-empty">
          <p class="state-title">租赁车还是空的</p>
          <p>从目录中选择想玩的卡带，加入后会在这里统一计算。</p>
        </div>
      </template>

      <p v-if="cartError && cart" class="cart-message cart-error" role="alert">{{ cartError }}</p>
      <p v-if="cartNotice" class="cart-message cart-success" role="status">{{ cartNotice }}</p>
    </section>

    <section v-show="activeView === 'account' && currentUser" class="address-panel" aria-labelledby="address-title">
      <div class="section-heading address-heading">
        <div>
          <p class="eyebrow">SHIPPING ADDRESS</p>
          <h2 id="address-title">收货地址</h2>
        </div>
        <button
          v-if="currentUser && !addressFormOpen"
          class="primary-button address-add-button"
          type="button"
          :disabled="Boolean(addressAction)"
          @click="openNewAddressForm"
        >
          新增地址
        </button>
        <p v-else-if="!currentUser" class="section-hint">登录后管理收货信息</p>
      </div>

      <div v-if="!currentUser" class="address-guest">
        <p class="state-title">登录后保存收货地址</p>
        <p>下单时可以从已保存的地址中选择寄送位置。</p>
      </div>

      <div v-else-if="addressLoading && !addressList.length" class="address-state" role="status">
        正在读取收货地址…
      </div>

      <div v-else-if="addressError && !addressList.length && !addressFormOpen" class="address-state address-error" role="alert">
        <p>{{ addressError }}</p>
        <button class="secondary-button" type="button" @click="loadAddresses()">再试一次</button>
      </div>

      <template v-else>
        <form v-if="addressFormOpen" class="address-form" novalidate @submit.prevent="submitAddress">
          <div class="address-form-heading">
            <h3>{{ addressFormTitle }}</h3>
            <button class="text-button" type="button" :disabled="Boolean(addressAction)" @click="closeAddressForm">
              取消
            </button>
          </div>

          <label>
            <span>收件人</span>
            <input v-model="addressForm.receiverName" type="text" maxlength="50" autocomplete="name" required />
          </label>
          <label>
            <span>联系电话</span>
            <input v-model="addressForm.phone" type="tel" maxlength="30" autocomplete="tel" required />
          </label>
          <label>
            <span>省份</span>
            <input v-model="addressForm.province" type="text" maxlength="50" autocomplete="address-level1" required />
          </label>
          <label>
            <span>城市</span>
            <input v-model="addressForm.city" type="text" maxlength="50" autocomplete="address-level2" required />
          </label>
          <label>
            <span>区/县</span>
            <input v-model="addressForm.district" type="text" maxlength="50" autocomplete="address-level3" required />
          </label>
          <label>
            <span>邮政编码（可选）</span>
            <input v-model="addressForm.postalCode" type="text" maxlength="20" autocomplete="postal-code" />
          </label>
          <label class="address-detail-field">
            <span>详细地址</span>
            <input v-model="addressForm.detail" type="text" maxlength="255" autocomplete="street-address" required />
          </label>
          <label class="address-default-field">
            <input v-model="addressForm.isDefault" type="checkbox" />
            <span>设为默认地址</span>
          </label>
          <div class="address-form-actions">
            <button class="primary-button" type="submit" :disabled="Boolean(addressAction)">
              {{ addressAction.startsWith('save:') ? '保存中…' : '保存地址' }}
            </button>
          </div>
        </form>

        <div v-if="addressList.length" class="address-list">
          <article v-for="address in addressList" :key="address.id" class="address-card">
            <div class="address-card-main">
              <div class="address-card-heading">
                <div>
                  <strong>{{ address.receiverName }}</strong>
                  <span>{{ address.phone }}</span>
                </div>
                <span v-if="address.isDefault" class="address-default-badge">默认</span>
              </div>
              <p class="address-line">
                {{ address.province }} {{ address.city }} {{ address.district }} {{ address.detail }}
                <span v-if="address.postalCode">（{{ address.postalCode }}）</span>
              </p>
            </div>
            <div class="address-actions">
              <button
                class="text-button"
                type="button"
                :disabled="Boolean(addressAction)"
                @click="openEditAddressForm(address)"
              >
                编辑
              </button>
              <button
                v-if="!address.isDefault"
                class="text-button"
                type="button"
                :disabled="Boolean(addressAction)"
                @click="makeAddressDefault(address)"
              >
                {{ addressAction === `default:${address.id}` ? '设置中…' : '设为默认' }}
              </button>
              <button
                class="address-delete-button"
                type="button"
                :disabled="Boolean(addressAction)"
                @click="removeAddress(address)"
              >
                {{ addressAction === `delete:${address.id}` ? '删除中…' : '删除' }}
              </button>
            </div>
          </article>
        </div>

        <div v-else-if="!addressFormOpen" class="address-empty">
          <p class="state-title">还没有收货地址</p>
          <p>新增一个地址，结算时就能快速选择。</p>
          <button class="secondary-button" type="button" @click="openNewAddressForm">新增地址</button>
        </div>
      </template>

      <p v-if="addressError && (addressList.length || addressFormOpen)" class="address-message address-error" role="alert">
        {{ addressError }}
      </p>
      <p v-if="addressNotice" class="address-message address-success" role="status">{{ addressNotice }}</p>
    </section>

    <section v-show="activeView === 'cart' && currentUser" class="order-panel" aria-labelledby="order-create-title">
      <div class="section-heading order-heading">
        <div>
          <p class="eyebrow">CHECKOUT</p>
          <h2 id="order-create-title">确认下单</h2>
        </div>
        <p class="section-hint">只创建待支付订单，不处理支付</p>
      </div>

      <div v-if="!currentUser" class="order-guest">
        <p class="state-title">登录后确认订单</p>
        <p>登录后选择收货地址，并提交当前租赁车中的卡带。</p>
      </div>

      <template v-else>
        <div v-if="addressList.length" class="order-checkout-grid">
          <div class="order-checkout-main">
            <label class="order-address-select">
              <span>收货地址</span>
              <select v-model="selectedAddressId" :disabled="Boolean(orderAction)">
                <option value="" disabled>请选择收货地址</option>
                <option v-for="address in addressList" :key="address.id" :value="String(address.id)">
                  {{ address.receiverName }} · {{ address.phone }} · {{ address.detail }}
                  {{ address.isDefault ? '（默认）' : '' }}
                </option>
              </select>
              <a class="inline-link" href="#/account">管理收货地址 →</a>
            </label>

            <div class="order-cart-preview">
              <div class="order-preview-heading">
                <span>当前租赁车</span>
                <strong>{{ cartItemCount }} 款 · {{ cart?.rentalDays || '—' }} 天</strong>
              </div>
              <p v-if="cartItems.length" class="order-preview-items">
                {{ cartItems.map((item) => item.name).join('、') }}
              </p>
              <p v-else class="order-preview-empty">租赁车为空，请先从目录加入卡带。</p>
            </div>
          </div>

          <aside class="order-summary" aria-label="订单金额预览">
            <div><span>租金</span><strong>{{ formatMoney(cart?.rentAmount) }}</strong></div>
            <div><span>押金</span><strong>{{ formatMoney(cart?.depositAmount) }}</strong></div>
            <div class="order-total"><span>应付总额</span><strong>{{ formatMoney(cart?.payableAmount) }}</strong></div>
            <button
              class="primary-button order-submit"
              type="button"
              :disabled="!canCreateOrder"
              @click="createPendingOrder"
            >
              {{ orderAction === 'create' ? '创建中…' : '创建待支付订单' }}
            </button>
          </aside>
        </div>

        <div v-else class="order-empty-address">
          <p class="state-title">请先添加收货地址</p>
          <p>订单会保存下单时的地址快照。<a href="#/account">前往账户添加收货地址 →</a></p>
        </div>
      </template>

      <p v-if="ordersError" class="order-message order-error" role="alert">{{ ordersError }}</p>
      <p v-if="orderNotice" class="order-message order-success" role="status">{{ orderNotice }}</p>
    </section>

    <section v-show="activeView === 'orders'" class="orders-panel" aria-labelledby="orders-title">
      <div class="section-heading orders-heading">
        <div>
          <p class="eyebrow">MY ORDERS</p>
          <h2 id="orders-title">租赁记录</h2>
        </div>
        <p class="section-hint">订单金额和地址均为下单时快照</p>
        <button v-if="currentUser" class="secondary-button" type="button" :disabled="ordersLoading || receiptAction !== null" @click="loadOrders()">刷新订单</button>
      </div>

      <div v-if="!currentUser" class="orders-guest">
        <p class="state-title">登录后查看订单</p>
        <p>创建待支付订单后，订单会保存在这里。</p>
      </div>
      <div v-else-if="ordersLoading" class="orders-state" role="status">正在读取订单…</div>
      <div v-else-if="ordersError && !orderList.length" class="orders-state order-error" role="alert">
        <p>{{ ordersError }}</p>
        <button class="secondary-button" type="button" @click="loadOrders()">再试一次</button>
      </div>
      <div v-else-if="orderList.length" class="orders-list">
        <article v-for="order in orderList" :key="order.id" class="order-card">
          <div class="order-card-heading">
            <div>
              <strong>{{ order.orderNo || `订单 #${order.id}` }}</strong>
              <span>{{ formatOrderDate(order.createdAt) }}</span>
            </div>
            <span :class="['order-status-badge', { pending: order.status === 'PENDING_PAYMENT' }]">
              {{ orderStatusLabel(order.status) }}
            </span>
          </div>
          <div class="order-card-body">
            <p><span>租期</span>{{ order.rentalDays || '—' }} 天</p>
            <p><span>应付</span><strong>{{ formatMoney(order.payableAmount) }}</strong></p>
            <button class="secondary-button" type="button" :disabled="orderDetailLoading !== null || receiptAction !== null" @click="toggleOrderDetails(order)">
              {{ orderDetailLoading === order.id ? '读取中…' : orderDetails[order.id] ? '收起详情' : '查看详情' }}
            </button>
            <template v-if="orderDetails[order.id]">
              <p><span>条目</span>{{ orderItemsLabel(orderDetails[order.id]) }}</p>
              <p class="order-address-snapshot"><span>地址</span>{{ orderAddressLabel(orderDetails[order.id].shippingAddress) }}</p>
              <template v-if="orderDetails[order.id].shipment">
                <p><span>物流公司</span>{{ orderDetails[order.id].shipment.carrier }}</p>
                <p><span>物流单号</span>{{ orderDetails[order.id].shipment.trackingNo }}</p>
                <p><span>发货时间</span>{{ formatOrderDate(orderDetails[order.id].shipment.shippedAt) }}</p>
              </template>
              <template v-if="orderDetails[order.id].receivedAt">
                <p><span>确认收货</span>{{ formatOrderDate(orderDetails[order.id].receivedAt) }}</p>
                <p><span>归还截止</span>{{ formatOrderDate(orderDetails[order.id].returnDueAt) }}</p>
              </template>
            </template>
          </div>
          <div v-if="order.status === 'SHIPPED'" class="order-card-actions">
            <template v-if="receiptConfirmId === order.id">
              <span>请确认已收到卡带。提交后开始计算 {{ order.rentalDays }} 天租期。</span>
              <button class="primary-button" type="button" :disabled="receiptAction !== null || orderDetailLoading !== null" @click="receiveOrder(order)">{{ receiptAction === order.id ? '确认中…' : '已收到，开始租期' }}</button>
              <button class="secondary-button" type="button" :disabled="receiptAction !== null" @click="receiptConfirmId = null">取消</button>
            </template>
            <button v-else class="primary-button" type="button" :disabled="receiptAction !== null || orderDetailLoading !== null" @click="receiptConfirmId = order.id">确认收货</button>
          </div>
          <div v-if="order.status === 'PENDING_PAYMENT'" class="order-card-actions">
            <button
              class="primary-button order-pay-button"
              type="button"
              :disabled="Boolean(paymentAction)"
              @click="payPendingOrder(order)"
            >
              {{ paymentAction === `pay:${order.id}` ? '支付中…' : '模拟支付' }}
            </button>
            <span class="order-pay-hint">本地模拟，不产生真实扣款</span>
          </div>
        </article>
      </div>
      <div v-else class="orders-empty">
        <p class="state-title">还没有订单</p>
        <p>确认下单后，待支付订单会显示在这里。</p>
      </div>
      <div v-if="currentUser && orderTotal > 0" class="order-card-actions">
        <button class="secondary-button" type="button" :disabled="ordersLoading || receiptAction !== null || orderPage <= 1" @click="loadOrders({ page: orderPage - 1 })">上一页</button>
        <span>第 {{ orderPage }} / {{ Math.ceil(orderTotal / 10) }} 页，共 {{ orderTotal }} 笔</span>
        <button class="secondary-button" type="button" :disabled="ordersLoading || receiptAction !== null || orderPage * 10 >= orderTotal" @click="loadOrders({ page: orderPage + 1 })">下一页</button>
      </div>
    </section>

    <section v-show="activeView === 'catalog'" id="catalog-browse" ref="catalogBrowse" class="filter-panel" aria-labelledby="filter-title">
      <div class="section-heading">
        <div>
          <p class="eyebrow">CATALOG</p>
          <h2 id="filter-title">找到你的下一款游戏</h2>
        </div>
        <p class="section-hint">按喜好挑选，按自己的节奏玩。</p>
      </div>

      <form class="filter-form" @submit.prevent="applyFilters">
        <label class="search-field">
          <span>关键词</span>
          <input
            v-model="filters.keyword"
            type="search"
            placeholder="按游戏名称搜索"
            autocomplete="off"
          />
        </label>

        <details class="advanced-filters"><summary>更多筛选</summary><div class="advanced-fields"><label>
          <span>分类 ID</span>
          <input v-model="filters.categoryId" type="number" min="1" inputmode="numeric" placeholder="可选" />
        </label>

        <label>
          <span>语言代码</span>
          <input v-model="filters.languageCode" type="text" placeholder="如 zh-CN" />
        </label>

        <label>
          <span>支持人数</span>
          <input v-model="filters.players" type="number" min="1" inputmode="numeric" placeholder="可选" />
        </label>
        </div></details>

        <label class="checkbox-field">
          <input v-model="filters.availableOnly" type="checkbox" />
          <span>只看有库存</span>
        </label>

        <div class="form-actions">
          <button class="primary-button" type="submit" :disabled="loading">
            {{ loading ? '查询中…' : '查询目录' }}
          </button>
          <button class="text-button" type="button" :disabled="loading" @click="resetFilters">
            重置
          </button>
        </div>
      </form>
    </section>

    <section v-show="activeView === 'catalog'" class="results-section" aria-live="polite" aria-labelledby="results-title">
      <div class="results-heading">
        <div>
          <h2 id="results-title">{{ hasActiveFilters ? '筛选结果' : '在架卡带' }}</h2>
        </div>
        <p v-if="!loading && !errorMessage" class="result-count">共 {{ total }} 条</p>
      </div>

      <div v-if="loading" class="state-card" role="status">
        <span class="loading-dot" aria-hidden="true"></span>
        <p>正在读取目录…</p>
      </div>

      <div v-else-if="errorMessage" class="state-card error-state" role="alert">
        <p class="state-title">目录暂时不可用</p>
        <p>{{ errorMessage }}</p>
        <button class="secondary-button" type="button" @click="loadGames()">再试一次</button>
      </div>

      <div v-else-if="items.length" class="game-grid">
        <article v-for="game in items" :key="game.id" class="game-card">
          <div class="cover-frame">
            <img v-if="game.coverUrl" :src="game.coverUrl" :alt="`${game.name} 封面`" />
            <span v-else class="cover-placeholder">暂未上传封面</span>
          </div>
          <div class="game-content">
            <div class="game-title-row">
              <div>
                <p class="category-label">{{ game.categoryName || '未分类' }}</p>
                <h3>{{ game.name }}</h3>
              </div>
              <span :class="['stock-badge', { available: game.availableQuantity > 0 }]">
                {{ game.availableQuantity > 0 ? '可租' : '无库存' }}
              </span>
            </div>
            <p class="game-description">{{ game.description || '暂无简介' }}</p>
            <dl class="game-meta">
              <div>
                <dt>人数</dt>
                <dd>{{ formatPlayers(game) }}</dd>
              </div>
              <div>
                <dt>日租</dt>
                <dd>{{ formatMoney(game.dailyRent) }}</dd>
              </div>
              <div>
                <dt>库存</dt>
                <dd>{{ game.availableQuantity ?? 0 }} / {{ game.totalQuantity ?? 0 }}</dd>
              </div>
            </dl>
            <p class="language-line">语言：{{ formatLanguages(game.languages) }}</p>
            <div class="card-actions">
              <button class="detail-button" type="button" @click="openDetail(game)">查看详情</button>
              <button
                class="cart-add-button"
                type="button"
                :disabled="isInCart(game) || Boolean(cartAction)"
                @click="addToCart(game)"
              >
                {{ cartButtonLabel(game) }}
              </button>
            </div>
          </div>
        </article>
      </div>

      <div v-else class="state-card empty-state">
        <div class="empty-mark" aria-hidden="true">◌</div>
        <p class="state-title">{{ emptyTitle }}</p>
        <p>{{ emptyDescription }}</p>
      </div>

      <nav v-if="!loading && !errorMessage && total > 0" class="pagination" aria-label="目录分页">
        <button type="button" :disabled="page <= 1" @click="changePage(page - 1)">上一页</button>
        <span>第 {{ page }} / {{ totalPages }} 页</span>
        <button type="button" :disabled="page >= totalPages" @click="changePage(page + 1)">下一页</button>
      </nav>
    </section>

    <div v-if="detailOpen" class="dialog-backdrop" @click.self="closeDetail">
      <section class="detail-dialog" role="dialog" aria-modal="true" aria-labelledby="detail-title">
        <button class="dialog-close" type="button" aria-label="关闭详情" @click="closeDetail">×</button>
        <div v-if="selectedGame" class="detail-body">
          <div class="detail-cover cover-frame">
            <img v-if="selectedGame.coverUrl" :src="selectedGame.coverUrl" :alt="`${selectedGame.name} 封面`" />
            <span v-else class="cover-placeholder">暂未上传封面</span>
          </div>
          <div>
            <p class="category-label">{{ selectedGame.categoryName || '未分类' }}</p>
            <h2 id="detail-title">{{ selectedGame.name }}</h2>
            <p class="detail-description">{{ selectedGame.description || '暂无简介' }}</p>
            <p v-if="detailLoading" class="detail-status">正在读取最新详情…</p>
            <p v-if="detailError" class="detail-status detail-error">{{ detailError }}</p>
            <dl class="detail-list">
              <div><dt>支持人数</dt><dd>{{ formatPlayers(selectedGame) }}</dd></div>
              <div><dt>语言</dt><dd>{{ formatLanguages(selectedGame.languages) }}</dd></div>
              <div><dt>日租金</dt><dd>{{ formatMoney(selectedGame.dailyRent) }}</dd></div>
              <div><dt>押金</dt><dd>{{ formatMoney(selectedGame.deposit) }}</dd></div>
              <div><dt>可租库存</dt><dd>{{ selectedGame.availableQuantity ?? 0 }}</dd></div>
            </dl>
            <button
              class="detail-cart-button"
              type="button"
              :disabled="isInCart(selectedGame) || Boolean(cartAction)"
              @click="addToCart(selectedGame)"
            >
              {{ cartButtonLabel(selectedGame) }}
            </button>
            <p v-if="cartError || cartNotice" class="auth-message" role="status">{{ cartError || cartNotice }}</p>
            <a v-if="isInCart(selectedGame)" class="inline-link" href="#/cart">前往租赁车 →</a>
          </div>
        </div>
      </section>
    </div>
  </main>
  <footer class="site-footer"><a class="footer-brand" href="#/catalog">JoyLink<span>让好游戏，连接下一份快乐。</span></a><p>Switch 卡带租赁平台 · 课程项目</p><a href="#/account">账户与收货地址 ↗</a></footer>
  </div>
</template>
