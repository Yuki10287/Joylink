<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { fetchAdminOrders, fetchAdminOrder, shipAdminOrder, fetchShipmentNotice, verifyShipmentMail, retryShipmentMail } from '../../api/admin-orders'

import { useSessionStore } from '../../stores/session'
import { errorInfo, errorMessage } from '../../shared/errors'
import { MailAttemptState, ErrorCode, OrderStatus, orderStatusLabels, emailStatusLabels } from '../../domain/enums'
import type { Id, Order, OrderSummary, ShipmentNotice } from '../../domain/types'
import { formatMoney as money, formatOrderDate as date, orderAddressLabel as addressText, rentalSubtotal } from '../../shared/format'

const session = useSessionStore()
watch(() => session.revision, () => { disposed = true; controller?.abort(); orders.value = []; selected.value = null; delivery.value = null; total.value = 0; form.tracking = ''; notice.value = ''; forbidden.value = true }, { flush: 'sync' })
const status = ref<OrderStatus | ''>(OrderStatus.PENDING_SHIPMENT)
const page = ref(1)
const total = ref(0)
const orders = ref<OrderSummary[]>([])
const selected = ref<Order | null>(null)
const delivery = ref<ShipmentNotice | null>(null)
const form = reactive({ tracking: '' })
const busy = ref(false)
const error = ref('')
const notice = ref('')
const forbidden = ref(false)
const pages = computed(() => Math.max(1, Math.ceil(total.value / 10)))
const statuses = orderStatusLabels
let controller: AbortController | undefined
let disposed = false

function handleError(rawCause: unknown) {
  const cause = errorInfo(rawCause)
  if (disposed || cause.name === 'AbortError') return
  if (cause.status === 401 || cause.code === ErrorCode.ACCESS_DENIED) {
    orders.value = []
    selected.value = null
    delivery.value = null
    total.value = 0
    form.tracking = ''
    notice.value = ''
    forbidden.value = true
    if (cause.status === 401) session.clear(true)
    else void session.refresh()
  }
  error.value = errorMessage(cause)
}

async function perform(task: (signal: AbortSignal) => Promise<void>) {
  if (busy.value || forbidden.value) return
  controller = new AbortController()
  busy.value = true
  error.value = ''
  try {
    await task(controller.signal)
  } catch (cause) {
    handleError(cause)
  } finally {
    if (!disposed) busy.value = false
  }
}

async function readList(targetPage: number, signal?: AbortSignal): Promise<void> {
  const result = await fetchAdminOrders({ status: status.value, page: targetPage }, signal)
  if (disposed) return
  // 发货后当前筛选页可能变空，回到仍然存在的最后一页。
  const lastPage = Math.max(1, Math.ceil(result.total / 10))
  if (targetPage > lastPage) return readList(lastPage, signal)
  orders.value = result.list
  page.value = result.page
  total.value = result.total
}

function load(targetPage = 1) {
  return perform(async (signal) => {
    selected.value = null
    delivery.value = null
    notice.value = ''
    await readList(targetPage, signal)
  })
}

function openOrder(id: Id) {
  return perform(async (signal) => {
    selected.value = null
    delivery.value = null
    notice.value = ''
    const detail = await fetchAdminOrder(id, signal)
    if (disposed) return
    selected.value = detail
    form.tracking = detail.shippingTracking || ''
    if (detail.shippedAt) {
      const result = await fetchShipmentNotice(id, signal)
      if (!disposed) delivery.value = result
    }
  })
}

function ship() {
  if (!selected.value || selected.value.status !== OrderStatus.PENDING_SHIPMENT) return
  if (!form.tracking.trim() || form.tracking.trim().length > 255) {
    error.value = '物流单号长度须为 1～255 个字符。'
    return
  }
  const orderId = selected.value.id
  return perform(async signal => {
    notice.value = ''
    try {
      const result = await shipAdminOrder(orderId, form, signal)
      if (disposed) return
      selected.value = result
      notice.value = '订单 ' + result.id + ' 已发货。'
    } catch (cause) {
      if (disposed) return
      const failure = errorInfo(cause)
      if (failure.status > 0 && failure.status < 500) throw cause
      // 邮件调用可能在发货事务提交后报错，只读取结果，不重放发货。
      try {
        const saved = await fetchAdminOrder(orderId, signal)
        if (disposed) return
        selected.value = saved
        error.value = errorMessage(cause)
        notice.value = saved.shippedAt ? '已核实订单已发货，请继续核对邮件结果。' : '订单尚未发货，请核对后再操作。'
      } catch (readFailure) {
        throw new Error(errorMessage(cause) + '；订单结果核对失败：' + errorMessage(readFailure))
      }
    }
    await readList(page.value, signal)
    if (!disposed && selected.value?.shippedAt) {
      const result = await fetchShipmentNotice(orderId, signal)
      if (!disposed) delivery.value = result
    }
  })
}

const canRetryMail = computed(() => delivery.value && [MailAttemptState.FAILED, MailAttemptState.CANCELLED].includes(delivery.value.latestAttempt.state))
function updateMail(retry = false) {
  if (!selected.value?.shippedAt || !delivery.value || (retry && !canRetryMail.value)) return
  const orderId = selected.value.id, attemptId = delivery.value.latestAttempt.id
  return perform(async signal => {
    const result = await (retry ? retryShipmentMail : verifyShipmentMail)(orderId, attemptId, signal)
    if (!disposed && delivery.value) delivery.value.latestAttempt = result
  })
}
onMounted(() => load())
onBeforeUnmount(() => { disposed = true; controller?.abort() })
</script>

<template>
  <section class="orders-panel admin-orders" aria-labelledby="admin-orders-title" :aria-busy="busy">
    <div class="section-heading">
      <div><p class="eyebrow">ADMIN · FULFILLMENT</p><h2 id="admin-orders-title">订单发货管理</h2></div>
      <p class="section-hint">仅管理员可用 · 不重复扣减库存</p>
    </div>
    <p class="admin-mail-note">发货后提交一次通知；已提交发送服务不等于顾客已收到，请核对发送状态。</p>
    <div v-if="!forbidden" class="admin-toolbar">
      <label>订单状态
        <select v-model="status" :disabled="busy" @change="load(1)">
          <option value="">全部状态</option>
          <option v-for="(label, value) in statuses" :key="value" :value="value">{{ label }}</option>
        </select>
      </label>
      <button type="button" class="secondary-button" :disabled="busy" @click="load(page)">刷新订单</button>
    </div>
    <p v-if="error" class="order-error" role="alert">{{ error }}</p>
    <p v-if="notice" class="order-success" role="status">{{ notice }}</p>
    <p v-if="busy" role="status">正在处理，请稍候…</p>
    <div v-if="!forbidden" class="admin-workspace">
      <div>
        <div class="admin-order-list">
          <button v-for="order in orders" :key="order.id" type="button"
            :class="['admin-order-row', { selected: selected?.id === order.id }]"
            :disabled="busy" :aria-label="`查看订单 ${order.id}`" @click="openOrder(order.id)">
            <strong>{{ order.id }}</strong>
            <span>{{ statuses[order.status] || order.status }} · {{ order.rentalDays }} 天 · {{ money(order.totalAmount) }}</span>
            <small>{{ date(order.createdAt) }}</small>
          </button>
        </div>
        <p v-if="!orders.length && !busy">当前筛选条件下没有订单。</p>
        <nav class="admin-pagination" aria-label="管理订单分页">
          <button class="secondary-button" :disabled="busy || page <= 1" @click="load(page - 1)">上一页</button>
          <span>第 {{ page }} / {{ pages }} 页，共 {{ total }} 笔</span>
          <button class="secondary-button" :disabled="busy || page >= pages" @click="load(page + 1)">下一页</button>
        </nav>
      </div>
      <section v-if="selected" class="admin-detail" aria-label="发货订单详情">
        <h3>{{ selected.id }}</h3>
        <p><strong>{{ statuses[selected.status] || selected.status }}</strong> · 应付 {{ money(selected.totalAmount) }}</p>
        <p>{{ addressText(selected) }}</p>
        <p v-if="selected.receivedAt">确认收货：{{ date(selected.receivedAt) }} · 归还截止：{{ date(selected.returnDueAt) }}</p>
        <ul><li v-for="item in selected.items" :key="item.gameId">{{ item.gameName }} · 租金 {{ money(rentalSubtotal(item.dailyRent, selected.rentalDays)) }}</li></ul>
        <button class="secondary-button" :disabled="busy" @click="openOrder(selected.id)">刷新详情</button>
        <form v-if="selected.status === OrderStatus.PENDING_SHIPMENT" class="admin-shipment-form" @submit.prevent="ship">
          <label>物流单号<input v-model="form.tracking" required maxlength="255" :disabled="busy" placeholder="填写发货单号" /></label>
          <p>提交后订单变为已发货，当前页面不支持修改物流信息。</p>
          <button class="primary-button" type="submit" :disabled="busy">{{ busy ? '提交中…' : '确认发货' }}</button>
        </form>
        <div v-else-if="selected.shippedAt" class="admin-shipment-result">
          <p>物流单号：{{ selected.shippingTracking }}</p>
          <p>发货时间：{{ date(selected.shippedAt) }}</p>
          <div v-if="delivery" aria-label="发货邮件状态">
            <p>邮件状态：{{ emailStatusLabels[delivery.latestAttempt.state] }}</p>
            <p>请求编号：{{ delivery.latestAttempt.id }} · {{ date(delivery.latestAttempt.updatedAt) }}</p>
            <p v-if="delivery.latestAttempt.failureReason">{{ delivery.latestAttempt.failureReason }}</p>
            <button class="secondary-button" :disabled="busy" @click="updateMail()">核实邮件结果</button>
            <button v-if="canRetryMail" class="secondary-button" :disabled="busy" @click="updateMail(true)">重试发货邮件</button>
          </div>
        </div>
        <p v-else>当前订单状态不能发货。</p>
      </section>
      <p v-else class="admin-detail">选择一笔订单，核对收货地址后录入物流。</p>
    </div>
  </section>
</template>

<style scoped>
.admin-orders { margin-top: 24px; }
.admin-mail-note { color: #706c64; font-size: 14px; }
.admin-toolbar, .admin-pagination { display: flex; align-items: end; flex-wrap: wrap; gap: 12px; margin: 20px 0; }
.admin-pagination { align-items: center; font-size: 13px; }
label { display: grid; gap: 8px; font-weight: 600; }
input, select { border: 1px solid #dedbd2; border-radius: 10px; padding: 12px; background: #faf9f5; font: inherit; width: 100%; }
input:focus, select:focus { outline: 2px solid #d5503e; outline-offset: 2px; }
.admin-workspace { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 24px; }
.admin-order-list { display: grid; gap: 10px; }
.admin-order-row { display: grid; gap: 8px; text-align: left; border: 1px solid #e3dfd5; border-radius: 12px; padding: 16px; background: #fff; color: #24272e; cursor: pointer; overflow-wrap: anywhere; }
.admin-order-row.selected { border-color: #d5503e; background: #fff6f2; }
.admin-order-row span, .admin-order-row small { color: #706c64; }
.admin-order-row:disabled { cursor: wait; opacity: .65; }
.admin-detail { border-radius: 16px; background: #f7f5ef; padding: 24px; align-self: start; margin: 0; overflow-wrap: anywhere; }
.admin-detail h3 { margin-top: 0; }
.admin-detail p, .admin-detail li { line-height: 1.7; }
.admin-shipment-form { display: grid; gap: 16px; margin-top: 24px; }
.admin-shipment-form p { font-size: 13px; margin: 0; color: #706c64; }
@media (max-width: 850px) { .admin-workspace { grid-template-columns: 1fr; } }
</style>
