<script setup lang="ts">
import {
  ElAlert,
  ElButton,
  ElForm,
  ElFormItem,
  ElInput,
  ElPagination,
  ElPopconfirm,
  ElTable,
  ElTableColumn,
  ElTag,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { computed, onMounted, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  fetchAdminOrder,
  shipAdminOrder,
  completeOrderReturn,
  fetchShipmentNotice,
  fetchMailAttempts,
  verifyShipmentMail,
  retryShipmentMail,
} from '../../api/admin-orders'

import OrderDetails from '../../components/OrderDetails.vue'
import GameCover from '../../components/GameCover.vue'
import InPagePanel from '../../components/InPagePanel.vue'
import { useSessionStore } from '../../stores/session'
import { errorInfo, errorMessage } from '../../shared/errors'
import { showMessage } from '../../shared/message'
import {
  MailAttemptState,
  SiteView,
  ErrorCode,
  OrderStatus,
  orderStatusLabels,
  emailStatusLabels,
  refundResultLabels,
} from '../../domain/enums'
import type { Id, MailAttempt, Order, ShipmentNotice } from '../../domain/types'
import { formatMoney as money, formatOrderDate as date, rentalSubtotal } from '../../shared/format'

const session = useSessionStore()
const route = useRoute(), router = useRouter()
watch(
  () => session.revision,
  () => {
    disposed = true
    controller?.abort()
    selected.value = null
    delivery.value = null
    mailHistory.value = []
    mailTotal.value = 0
    form.tracking = ''
    forbidden.value = true
  },
  { flush: 'sync' },
)
const selected = ref<Order | null>(null)
const selectedGames = computed(() => selected.value?.games ?? [])
const delivery = ref<ShipmentNotice | null>(null)
const mailHistory = ref<MailAttempt[]>([]),
  mailPage = ref(1),
  mailTotal = ref(0)
const form = reactive({ tracking: '' })
const busy = ref(false)
const error = ref('')
const forbidden = ref(false)
const statuses = orderStatusLabels
const mailGuidance: Record<MailAttemptState, string> = {
  PENDING: '发送请求已建立，可核实当前处理结果。',
  QUEUED: '邮件正在发送平台排队，可稍后核实结果。',
  SUBMITTED: '发送服务已受理，不代表顾客已收到邮件。',
  UNKNOWN: '发送结果尚未确定，请先核实原请求。',
  FAILED: '本次发送失败，核对原因后可手动重试。',
  CANCELLED: '本次发送已取消，可手动重试。',
}
function statusTone(value: OrderStatus) {
  if (value === OrderStatus.PENDING_SHIPMENT || value === OrderStatus.RETURNING) return 'warning'
  if (value === OrderStatus.COMPLETED) return 'success'
  if (value === OrderStatus.CANCELLED || value === OrderStatus.PENDING_PAYMENT) return 'info'
  return 'primary'
}
let controller: AbortController | undefined
let disposed = false

function handleError(rawCause: unknown) {
  const cause = errorInfo(rawCause)
  if (disposed || cause.name === 'AbortError') return
  if (cause.status === 401 || cause.code === ErrorCode.ACCESS_DENIED) {
    selected.value = null
    delivery.value = null
    mailHistory.value = []
    mailTotal.value = 0
    form.tracking = ''
    forbidden.value = true
    if (cause.status === 401) session.clear(true)
    else void session.refresh()
  }
  error.value = errorMessage(cause)
}

async function perform(task: (signal: AbortSignal) => Promise<void>) {
  if (busy.value || forbidden.value) return
  controller = new AbortController()
  const request = controller
  busy.value = true
  error.value = ''
  try {
    await task(request.signal)
  } catch (cause) {
    if (!request.signal.aborted) handleError(cause)
  } finally {
    if (!disposed && controller === request) busy.value = false
  }
}

async function readMailHistory(orderId: Id, targetPage: number, signal: AbortSignal) {
  const result = await fetchMailAttempts(orderId, targetPage, signal)
  if (!disposed) {
    mailHistory.value = result.list
    mailPage.value = result.page
    mailTotal.value = result.total
  }
}
async function readDelivery(orderId: Id, signal: AbortSignal) {
  const result = await fetchShipmentNotice(orderId, signal)
  if (disposed) return
  delivery.value = result
  await readMailHistory(orderId, 1, signal)
}
function loadMailPage(targetPage: number) {
  if (!selected.value) return
  const orderId = selected.value.id
  return perform((signal) => readMailHistory(orderId, targetPage, signal))
}

function openOrder(id: Id) {
  if (busy.value) return
  return perform(async (signal) => {
    delivery.value = null
    mailHistory.value = []
    mailTotal.value = 0
    const detail = await fetchAdminOrder(id, signal)
    if (disposed || signal.aborted) return
    selected.value = detail
    form.tracking = detail.shippingTracking || ''
    if (detail.shippedAt) {
      await readDelivery(id, signal)
    }
  })
}

function ship() {
  if (!selected.value || selected.value.status !== OrderStatus.PENDING_SHIPMENT) return
  const orderId = selected.value.id
  return perform(async (signal) => {
    try {
      const result = await shipAdminOrder(orderId, form, signal)
      if (disposed) return
      selected.value = result
      showMessage('订单 ' + result.id + ' 已发货。')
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
        showMessage(saved.shippedAt
          ? '已核实订单已发货，请继续核对邮件结果。'
          : '订单尚未发货，请核对后再操作。', 'info')
      } catch (readFailure) {
        throw new Error(errorMessage(cause) + '；订单结果核对失败：' + errorMessage(readFailure))
      }
    }
    if (!disposed && selected.value?.shippedAt) {
      await readDelivery(orderId, signal)
    }
  })
}

function completeReturn() {
  if (selected.value?.status !== OrderStatus.RETURNING) return
  const orderId = selected.value.id
  return perform(async (signal) => {
    try {
      const result = await completeOrderReturn(orderId, signal)
      if (disposed) return
      selected.value = result
      showMessage('已确认整单收齐，订单已完成；原押金的模拟退款结果见订单详情。')
    } catch (cause) {
      if (disposed) return
      error.value = errorMessage(cause)
      const saved = await fetchAdminOrder(orderId, signal)
      if (disposed) return
      selected.value = saved
      showMessage('已重新读取订单，请核对完成状态和模拟退款结果。', 'info')
    }
  })
}

const canRetryMail = computed(
  () =>
    delivery.value &&
    [MailAttemptState.FAILED, MailAttemptState.CANCELLED].includes(delivery.value.latestAttempt.state),
)
function updateMail(retry = false) {
  if (!selected.value?.shippedAt || !delivery.value || (retry && !canRetryMail.value)) return
  const orderId = selected.value.id,
    attemptId = delivery.value.latestAttempt.id
  return perform(async (signal) => {
    const result = await (retry ? retryShipmentMail : verifyShipmentMail)(orderId, attemptId, signal)
    if (!disposed && delivery.value) delivery.value.latestAttempt = result
    if (!disposed) await readDelivery(orderId, signal)
  })
}
const returnLocation = computed(() => {
  const value = route.query.returnTo
  if (typeof value === 'string' && value.startsWith('/admin/')) {
    const target = router.resolve(value)
    if (target.name === SiteView.ADMIN || target.name === SiteView.ADMIN_CUSTOMER) return target
  }
  return router.resolve({ name: SiteView.ADMIN })
})
onMounted(() => { void openOrder(String(route.params.orderId)) })
function closeOrder() {
  const target = returnLocation.value.fullPath
  // 返回来源由入口明确传入；仅在完整地址一致时消费该条历史，否则跳转到来源。
  if (router.options.history.state.back === target) router.back()
  else void router.replace(target)
}
function viewCustomer() {
  if (selected.value) void router.push({ name: SiteView.ADMIN_CUSTOMER, params: { customerId: selected.value.customerId } })
}
onBeforeUnmount(() => {
  disposed = true
  controller?.abort()
})

const shipmentForm = ref<FormInstance>()
const shipmentRules: FormRules = {
  tracking: [
    {
      required: true,
      min: 1,
      max: 255,
      whitespace: true,
      message: '物流单号长度须为 1～255 个字符。',
      trigger: 'blur',
    },
  ],
}
async function submitShipment() {
  if (await shipmentForm.value?.validate().catch(() => false)) await ship()
}
</script>
<template>
  <section class="orders-panel admin-orders" aria-label="订单详情" :aria-busy="busy">
    <ElAlert v-if="error" :title="error" type="error" show-icon :closable="false" />
    <div v-if="!selected" class="section-heading">
      <p>{{ busy ? '正在读取订单…' : '无法显示订单详情。' }}</p>
      <ElButton :disabled="busy" @click="closeOrder">返回</ElButton>
      <ElButton v-if="!forbidden && !busy" @click="openOrder(String(route.params.orderId))">重新读取</ElButton>
    </div>
      <InPagePanel v-if="selected" class="admin-detail" aria-label="管理订单详情"
        :title="'订单 #' + selected.id" :back-label="returnLocation.name === SiteView.ADMIN_CUSTOMER ? '返回客户记录' : '返回订单列表'" :busy="busy"
        @back="closeOrder">
        <div class="detail-summary">
          <div class="detail-status">
            <ElTag :type="statusTone(selected.status)" effect="light">{{ statuses[selected.status] }}</ElTag>
            <ElTag v-if="selected.overdueDays > 0" type="danger" effect="plain">逾期 {{ selected.overdueDays }} 天</ElTag>
            <span>{{ selected.items.length }} 张卡带 · 租期 {{ selected.rentalDays }} 天</span>
          </div>
          <div class="detail-total"><span>订单金额</span><strong>{{ money(selected.totalAmount) }}</strong></div>
          <ElButton :disabled="busy" @click="openOrder(selected.id)">刷新详情</ElButton>
          <ElButton :disabled="busy" @click="viewCustomer">查看客户</ElButton>
        </div>
        <div class="admin-order-content">
          <div class="order-checklist">
            <div class="card-heading"><h3>卡带清单</h3><span>共 {{ selected.items.length }} 张</span></div>
            <ul class="checklist-games">
              <li v-for="item in selected.items" :key="item.gameId">
                <GameCover :src="selectedGames.find(game => game.gameId === item.gameId)?.coverUrl ?? ''" :name="item.gameName" />
                <div><strong>{{ item.gameName }}</strong><p>租金 {{ money(rentalSubtotal(item.dailyRent, selected.rentalDays)) }} <span>押金 {{ money(item.deposit) }}</span></p><p>{{ money(item.dailyRent) }} / 天 × {{ selected.rentalDays }} 天</p></div>
                <span class="item-quantity">× 1</span>
              </li>
            </ul>
            <div class="recipient-card">
              <p class="minor-label">收货信息</p>
              <strong>{{ selected.recipientName }}<span>{{ selected.phone }}</span></strong>
              <p>{{ selected.addressText }}</p>
            </div>
          </div>
          <div class="admin-order-operations">
            <p class="minor-label">当前处理</p>
            <template v-if="selected.status === OrderStatus.PENDING_SHIPMENT">
              <h3>准备发货</h3><p class="operation-hint">核对卡带清单与收货信息，填写物流单号。</p>
              <ElForm ref="shipmentForm" :model="form" :rules="shipmentRules" label-position="top"
                class="admin-shipment-form" :disabled="busy" @submit.prevent="submitShipment">
                <ElFormItem label="物流单号" prop="tracking"><ElInput v-model.trim="form.tracking" maxlength="255" placeholder="填写发货单号" /></ElFormItem>
                <ElButton type="primary" native-type="submit" :loading="busy">确认发货</ElButton>
                <p class="operation-note">提交后订单变为已发货，当前页面不支持修改物流信息。</p>
              </ElForm>
            </template>
            <div v-else-if="selected.status === OrderStatus.RETURNING" class="return-completion">
              <h3>核对归还卡带</h3><p class="operation-hint">请核对清单，确认本订单全部卡带已收齐。</p>
              <div class="tracking-card"><span>归还单号</span><strong>{{ selected.returnTracking }}</strong></div>
              <ElPopconfirm title="确认本订单全部卡带已收齐？提交后将完成订单并模拟退还原押金。"
                confirm-button-text="已收齐，完成订单" cancel-button-text="暂不确认" :width="300" @confirm="completeReturn">
                <template #reference><ElButton type="primary" :disabled="busy" class="complete-return-button">确认整单收齐</ElButton></template>
              </ElPopconfirm>
              <p class="operation-note">确认后模拟退还原押金 {{ money(selected.depositAmount) }}，租金保留。</p>
            </div>
            <template v-else-if="selected.status === OrderStatus.SHIPPED">
              <h3>等待顾客收货</h3>
              <div class="tracking-card"><span>发货单号</span><strong>{{ selected.shippingTracking }}</strong></div>
              <p class="operation-hint">发货时间 {{ date(selected.shippedAt) }}</p><p class="operation-note">确认收货后开始计算租期。</p>
            </template>
            <template v-else-if="selected.status === OrderStatus.RENTING">
              <h3>卡带租赁中</h3><div class="tracking-card"><span>归还截止</span><strong>{{ date(selected.returnDueAt) }}</strong></div>
              <p class="operation-hint">顾客寄回并填写归还单号后，在这里核对验收。</p>
            </template>
            <template v-else-if="selected.status === OrderStatus.PENDING_PAYMENT">
              <h3>等待顾客付款</h3><div class="tracking-card"><span>支付截止</span><strong>{{ date(selected.paymentDueAt) }}</strong></div>
              <p class="operation-note">付款成功后，可处理发货。</p>
            </template>
            <template v-else>
              <h3>{{ selected.status === OrderStatus.COMPLETED ? '本单已完成' : '本单已取消' }}</h3>
              <p v-if="selected.refundResult" class="operation-hint">模拟退款：{{ refundResultLabels[selected.refundResult] }} · {{ money(selected.refundAmount) }}</p>
              <p class="operation-note">完整费用和处理记录可在下方展开查看。</p>
            </template>
          </div>
        </div>
        <section v-if="selected.shippedAt" class="admin-shipment-result">
          <div class="card-heading"><h3>发货通知</h3><span>邮件</span></div>
          <div v-if="delivery" aria-label="发货邮件状态">
            <div class="mail-overview">
              <div>
                <ElTag :type="canRetryMail ? 'danger' : 'info'">{{ emailStatusLabels[delivery.latestAttempt.state] }}</ElTag>
                <p>{{ mailGuidance[delivery.latestAttempt.state] }}</p><span class="mail-recipient">收件邮箱：{{ delivery.recipientEmail }}</span>
              </div>
              <div class="mail-actions">
                <ElButton :disabled="busy" @click="updateMail()">核实邮件结果</ElButton>
                <ElButton v-if="canRetryMail" type="primary" :disabled="busy" @click="updateMail(true)">重试发货邮件</ElButton>
              </div>
            </div>
            <ElAlert v-if="delivery.latestAttempt.failureReason" :title="delivery.latestAttempt.failureReason" type="warning" :closable="false" />
            <details class="record-disclosure mail-records">
              <summary>请求信息与发送历史</summary>
              <div class="mail-request-info">
                <p>通知创建：{{ date(delivery.createdAt) }}</p>
                <p>请求编号：{{ delivery.latestAttempt.id }} · {{ date(delivery.latestAttempt.updatedAt) }}</p>
                <p>平台邮件编号：{{ delivery.latestAttempt.platformMessageId ?? '尚未取得' }}</p>
              </div>
              <p class="section-hint">每条记录对应一次发送请求；核实更新原请求结果，手动重试会产生新记录。</p>
              <ElTable :data="mailHistory" row-key="id" empty-text="暂无发送记录" class="mail-history">
                <ElTableColumn label="请求 / 平台邮件编号" min-width="175"><template #default="{ row }">{{ row.id }}<div class="table-meta">{{ row.platformMessageId ?? '尚未取得' }}</div></template></ElTableColumn>
                <ElTableColumn label="状态 / 原因" min-width="155"><template #default="{ row }">{{ emailStatusLabels[row.state as MailAttemptState] }}<div v-if="row.failureReason" class="table-meta">{{ row.failureReason }}</div></template></ElTableColumn>
                <ElTableColumn label="创建 / 更新" min-width="180"><template #default="{ row }">{{ date(row.createdAt) }}<div class="table-meta">{{ date(row.updatedAt) }}</div></template></ElTableColumn>
              </ElTable>
              <ElPagination :current-page="mailPage" :page-size="5" :total="mailTotal" :disabled="busy"
                :pager-count="5" layout="total, prev, pager, next" @current-change="loadMailPage" />
            </details>
          </div>
        </section>
        <OrderDetails :order="selected" />
      </InPagePanel>
  </section>
</template>
<style scoped src="./admin-orders.css"></style>
