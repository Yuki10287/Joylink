<script setup lang="ts">
import {
  ElAlert,
  ElButton,
  ElCheckbox,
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
  fetchAdminOrders,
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
import type { Id, MailAttempt, Order, OrderListItem, OrderGamePreview, ShipmentNotice } from '../../domain/types'
import { formatMoney as money, formatOrderDate as date, rentalSubtotal } from '../../shared/format'

const session = useSessionStore()
const route = useRoute(), router = useRouter()
watch(
  () => session.revision,
  () => {
    disposed = true
    controller?.abort()
    orders.value = []
    selected.value = null
    selectedGames.value = []
    delivery.value = null
    mailHistory.value = []
    mailTotal.value = 0
    total.value = 0
    form.tracking = ''
    forbidden.value = true
  },
  { flush: 'sync' },
)
const status = ref<OrderStatus | ''>(route.query.status === 'all' ? '' : Object.values(OrderStatus).find(value => value === route.query.status) ?? OrderStatus.PENDING_SHIPMENT)
const overdueOnly = ref(route.query.overdue === '1')
const page = ref(Math.max(1, Number(route.query.page) || 1))
const total = ref(0)
const orders = ref<OrderListItem[]>([])
const selected = ref<Order | null>(null)
const selectedGames = ref<OrderGamePreview[]>([])
const panelTrigger = ref<HTMLElement | null>(null)
const delivery = ref<ShipmentNotice | null>(null)
const mailHistory = ref<MailAttempt[]>([]),
  mailPage = ref(1),
  mailTotal = ref(0)
const form = reactive({ tracking: '' })
const busy = ref(false)
const error = ref('')
const forbidden = ref(false)
const statuses = orderStatusLabels
const statusFilters = [
  { value: '', label: '全部订单' },
  ...Object.values(OrderStatus).map(value => ({ value, label: value === OrderStatus.RETURNING ? '待验收' : statuses[value] })),
] as const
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
function orderAction(value: OrderStatus) {
  return value === OrderStatus.PENDING_SHIPMENT ? '去发货' : value === OrderStatus.RETURNING ? '核对归还' : '查看详情'
}
let controller: AbortController | undefined
let disposed = false

function handleError(rawCause: unknown) {
  const cause = errorInfo(rawCause)
  if (disposed || cause.name === 'AbortError') return
  if (cause.status === 401 || cause.code === ErrorCode.ACCESS_DENIED) {
    orders.value = []
    selected.value = null
    selectedGames.value = []
    delivery.value = null
    mailHistory.value = []
    mailTotal.value = 0
    total.value = 0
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

async function readList(targetPage: number, signal?: AbortSignal): Promise<void> {
  const result = await fetchAdminOrders(
    { status: status.value, overdue: overdueOnly.value ? true : undefined, page: targetPage,
      customerId: typeof route.query.customer === 'string' ? route.query.customer : undefined },
    signal,
  )
  if (disposed || signal?.aborted) return
  // 发货后当前筛选页可能变空，回到仍然存在的最后一页。
  const lastPage = Math.max(1, Math.ceil(result.total / 10))
  if (targetPage > lastPage) return readList(lastPage, signal)
  orders.value = result.list
  page.value = result.page
  total.value = result.total
  const query = { ...route.query, status: status.value === OrderStatus.PENDING_SHIPMENT ? undefined : status.value || 'all',
    page: page.value > 1 ? String(page.value) : undefined, overdue: overdueOnly.value ? '1' : undefined }
  if (router.resolve({ query }).fullPath !== route.fullPath) await router.replace({ query })
}

function load(targetPage = 1) {
  return perform(async (signal) => {
    selected.value = null
    selectedGames.value = []
    delivery.value = null
    mailHistory.value = []
    mailTotal.value = 0
    await readList(targetPage, signal)
  })
}
function filterOverdue() {
  if (overdueOnly.value) status.value = ''
  return load(1)
}
function selectStatus(value: OrderStatus | '') {
  status.value = value
  overdueOnly.value = false
  return load(1)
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
  if (!selected.value) {
    panelTrigger.value = document.activeElement as HTMLElement | null
    selectedGames.value = orders.value.find(order => order.id === id)?.games ?? []
  }
  return perform(async (signal) => {
    delivery.value = null
    mailHistory.value = []
    mailTotal.value = 0
    const detail = await fetchAdminOrder(id, signal)
    if (disposed || signal.aborted) return
    selected.value = detail
    if (route.query.orderId !== id) await router.push({ query: { ...route.query, orderId: id } })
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
    await readList(page.value, signal)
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
    await readList(page.value, signal)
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
onMounted(async () => {
  await load(page.value)
  if (typeof route.query.orderId === 'string') await openOrder(route.query.orderId)
})
watch([() => route.query.orderId, () => route.query.customer], async ([id, customer], [, previousCustomer]) => {
  if (route.name !== SiteView.ADMIN) return
  if (customer !== previousCustomer) {
    controller?.abort()
    busy.value = false
    selected.value = null
    status.value = route.query.status === 'all' ? '' : Object.values(OrderStatus).find(value => value === route.query.status) ?? OrderStatus.PENDING_SHIPMENT
    overdueOnly.value = route.query.overdue === '1'
    await load(Math.max(1, Number(route.query.page) || 1))
    if (typeof route.query.orderId === 'string') await openOrder(route.query.orderId)
    return
  }
  if (id === selected.value?.id) return
  controller?.abort()
  busy.value = false
  if (typeof id === 'string') void openOrder(id)
  else { selected.value = null; delivery.value = null; mailHistory.value = [] }
})
function closeOrder() {
  if (typeof route.query.customer === 'string') {
    const previous = router.options.history.state.back
    if (typeof previous === 'string' && previous.split('?')[0] === '/admin/customers/' + route.query.customer) router.back()
    else void router.replace({ name: SiteView.ADMIN_CUSTOMER, params: { customerId: route.query.customer } })
  } else if (typeof router.options.history.state.back === 'string' && String(router.options.history.state.back).split('?')[0] === '/admin/orders') router.back()
  else { selected.value = null; void router.replace({ query: { ...route.query, orderId: undefined } }) }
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
  <section class="orders-panel admin-orders" aria-labelledby="admin-orders-title" :aria-busy="busy">
    <div v-show="!selected" class="section-heading">
      <div><h2 id="admin-orders-title">订单与发货</h2><p class="section-hint">从待发货到归还验收，在这里处理每一单。</p></div>
      <ElButton v-if="!forbidden" :loading="busy" @click="load(page)">刷新订单</ElButton>
    </div>
    <div v-if="!forbidden" v-show="!selected" class="order-filters">
      <div class="status-filters" role="group" aria-label="订单状态">
        <button v-for="filter in statusFilters" :key="filter.value" type="button"
          :aria-pressed="!overdueOnly && status === filter.value" :disabled="busy"
          @click="selectStatus(filter.value)">{{ filter.label }}</button>
      </div>
      <div class="filter-summary">
        <span>当前筛选共 <strong>{{ total }}</strong> 笔订单</span>
        <ElCheckbox v-model="overdueOnly" :disabled="busy" @change="filterOverdue">只看逾期订单</ElCheckbox>
      </div>
    </div>
    <ElAlert v-if="error" :title="error" type="error" show-icon :closable="false" />
    <div v-if="!forbidden" class="admin-workspace">
      <div v-show="!selected" class="admin-list-pane">
        <ElTable :data="orders" row-key="id" :current-row-key="selected?.id" highlight-current-row
          :empty-text="busy ? '正在读取订单…' : '当前筛选条件下没有订单。'" @row-click="(row) => openOrder(row.id)">
          <ElTableColumn label="订单与卡带" min-width="310">
            <template #default="{ row }">
              <div class="order-identity">
                <div class="order-cover-pair" aria-hidden="true">
                  <GameCover v-for="game in row.games.slice(0, 2)" :key="game.gameId" :src="game.coverUrl" :name="game.gameName" />
                </div>
                <div class="order-game-names">
                  <strong :title="row.games.map((game: OrderGamePreview) => game.gameName).join('、')">
                    {{ row.games.slice(0, 2).map((game: OrderGamePreview) => game.gameName).join(' / ') }}
                    <template v-if="row.games.length > 2"> 等 {{ row.games.length }} 款</template>
                  </strong>
                  <div class="table-meta">订单 #{{ row.id }} <span>· {{ row.games.length }} 张卡带</span></div>
                </div>
              </div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="状态" min-width="105">
            <template #default="{ row }">
              <ElTag :type="statusTone(row.status)" effect="light">{{ statuses[row.status as OrderStatus] }}</ElTag>
              <div v-if="row.overdueDays > 0" class="overdue-label">逾期 {{ row.overdueDays }} 天</div>
            </template>
          </ElTableColumn>
          <ElTableColumn label="订单金额 / 租期" min-width="130">
            <template #default="{ row }"><strong class="order-amount">{{ money(row.totalAmount) }}</strong><div class="table-meta">租期 {{ row.rentalDays }} 天</div></template>
          </ElTableColumn>
          <ElTableColumn label="下单时间" min-width="155">
            <template #default="{ row }"><span class="order-created">{{ date(row.createdAt) }}</span></template>
          </ElTableColumn>
          <ElTableColumn label="操作" width="126" fixed="right">
            <template #default="{ row }">
              <ElButton text type="primary" class="admin-order-row" :disabled="busy"
                :aria-label="'查看订单 ' + row.id" @click.stop="openOrder(row.id)">{{ orderAction(row.status) }} →</ElButton>
            </template>
          </ElTableColumn>
        </ElTable>
        <ElPagination class="admin-pagination" :current-page="page" :page-size="10" :total="total"
          :disabled="busy" :pager-count="5" layout="total, prev, pager, next" @current-change="load" />
      </div>
      <InPagePanel v-if="selected" class="admin-detail" aria-label="管理订单详情"
        :title="'订单 #' + selected.id" :back-label="route.query.customer ? '返回客户记录' : '返回订单列表'" :busy="busy"
        :return-focus="panelTrigger" @back="closeOrder">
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
        <details class="record-disclosure order-records">
          <summary>费用与完整订单记录<span>支付、退款、物流与关键时间</span></summary>
          <OrderDetails :order="selected" records-expanded />
        </details>
      </InPagePanel>
    </div>
  </section>
</template>

<style scoped>
.admin-detail { min-width: 0; }
.section-heading .section-hint { margin: 8px 0 0; }
.order-filters { margin-bottom: 18px; }
.status-filters { display: flex; flex-wrap: wrap; gap: 8px; padding-bottom: 18px; border-bottom: 1px solid var(--jl-border); }
.status-filters button { border: 1px solid transparent; padding: 9px 16px; border-radius: 8px; background: transparent; color: var(--jl-muted); font: inherit; font-size: 14px; cursor: pointer; }
.status-filters button:hover { background: var(--jl-surface); color: var(--jl-ink); }
.status-filters button[aria-pressed="true"] { color: var(--jl-primary-strong); background: var(--jl-primary-soft); font-weight: 600; }
.status-filters button:focus-visible, summary:focus-visible { outline: 2px solid var(--jl-primary-strong); outline-offset: 3px; }
.status-filters button:disabled { cursor: wait; opacity: .6; }
.filter-summary { display: flex; justify-content: space-between; align-items: center; gap: 12px; padding-top: 12px; color: var(--jl-muted); font-size: 13px; }
.filter-summary strong { color: var(--jl-ink); }
.order-identity { display: flex; align-items: center; gap: 14px; }
.order-cover-pair { display: flex; gap: 4px; flex: 0 0 auto; }
.order-cover-pair :deep(.cover-frame) { width: 56px; height: 42px; border-radius: 4px; }
.admin-orders :deep(.cover-frame), .admin-orders :deep(.cover-frame img) { min-height: 0; }
.admin-orders :deep(.cover-placeholder) { padding: 2px; font-size: 10px; line-height: 1.4; text-align: center; }
.order-game-names { min-width: 0; }
.order-game-names > strong { display: -webkit-box; -webkit-box-orient: vertical; -webkit-line-clamp: 2; overflow: hidden; font-size: 14px; font-weight: 600; line-height: 1.65; }
.order-game-names .table-meta { margin-top: 5px; font-size: 12px; }
.order-game-names .table-meta span { white-space: nowrap; }
.order-amount { font-size: 16px; font-variant-numeric: tabular-nums; }
.order-created { font-size: 13px; color: var(--jl-muted); }
.overdue-label { margin-top: 6px; color: var(--el-color-danger); font-size: 12px; }
.detail-summary { display: flex; align-items: center; flex-wrap: wrap; gap: 20px; padding: 0 0 22px; border-bottom: 1px solid var(--jl-border); }
.detail-status { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; color: var(--jl-muted); font-size: 13px; }
.detail-total { display: flex; align-items: baseline; gap: 10px; margin-left: auto; }
.detail-total span { font-size: 12px; color: var(--jl-muted); }
.detail-total strong { font-size: 24px; font-variant-numeric: tabular-nums; }
.admin-orders .admin-order-content { grid-template-columns: minmax(0, 1.35fr) minmax(280px, 1fr); gap: 24px; }
.order-checklist { min-width: 0; padding: 24px; background: var(--jl-surface); border: 1px solid var(--jl-border); border-radius: 12px; }
.card-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 18px; }
.card-heading h3, .admin-order-operations h3 { font-size: 18px; margin: 0; }
.card-heading > span, .minor-label { font-size: 12px; color: var(--jl-muted); }
.minor-label { margin: 0 0 12px; }
.checklist-games { list-style: none; padding: 0; margin: 0; }
.checklist-games li { display: flex; align-items: center; gap: 14px; padding: 14px 0; }
.checklist-games li:first-child { padding-top: 0; }
.checklist-games :deep(.cover-frame) { width: 88px; height: 60px; border-radius: 4px; flex: 0 0 auto; }
.checklist-games li > div { min-width: 0; }
.checklist-games strong { font-size: 14px; line-height: 1.6; }
.checklist-games p { margin: 7px 0 0; font-size: 12px; color: var(--jl-muted); }
.checklist-games p span { display: inline-block; margin-left: 12px; }
.item-quantity { margin-left: auto; white-space: nowrap; font-size: 13px; color: var(--jl-muted); }
.recipient-card { padding-top: 20px; margin-top: 8px; border-top: 1px solid var(--jl-border); overflow-wrap: anywhere; }
.recipient-card strong { display: flex; flex-wrap: wrap; gap: 12px; font-size: 14px; }
.recipient-card strong span { font-weight: 400; }
.recipient-card > p:last-child { font-size: 13px; line-height: 1.7; margin: 8px 0 0; color: var(--jl-muted); }
.operation-hint { color: var(--jl-muted); font-size: 14px; line-height: 1.8; margin: 12px 0 20px; }
.operation-note { color: var(--jl-muted); font-size: 12px; line-height: 1.8; margin: 14px 0 0; }
.admin-shipment-form { margin-top: 20px; }
.admin-shipment-form > .el-button, .complete-return-button { width: 100%; min-height: 40px; }
.tracking-card { display: grid; gap: 9px; padding: 16px; margin: 20px 0; border-radius: 8px; background: var(--jl-background); overflow-wrap: anywhere; }
.tracking-card span { font-size: 12px; color: var(--jl-muted); }
.tracking-card strong { font-size: 15px; font-weight: 600; }
.admin-shipment-result { padding: 24px; border: 1px solid var(--jl-border); border-radius: 12px; background: var(--jl-surface); overflow-wrap: anywhere; }
.mail-overview { display: flex; gap: 20px; align-items: center; justify-content: space-between; margin-bottom: 16px; }
.mail-overview p { font-size: 14px; line-height: 1.7; margin: 10px 0 6px; }
.mail-recipient { color: var(--jl-muted); font-size: 12px; }
.mail-actions { display: flex; flex-wrap: wrap; gap: 8px; flex-shrink: 0; }
.mail-actions .el-button { margin-left: 0; }
.record-disclosure { border-top: 1px solid var(--jl-border); margin-top: 20px; }
.record-disclosure > summary { padding: 18px 0; cursor: pointer; font-size: 14px; font-weight: 600; }
.record-disclosure > summary::marker { color: var(--jl-muted); }
.record-disclosure > summary span { margin-left: 16px; color: var(--jl-muted); font-size: 12px; font-weight: 400; }
.mail-request-info { font-size: 12px; color: var(--jl-muted); line-height: 1.8; }
.order-records :deep(.order-details) { padding: 0 0 20px; margin-top: 0; border-top: 0; }
@media (max-width: 1000px) {
  .admin-orders .admin-order-content { grid-template-columns: minmax(0, 1fr); }
  .mail-overview { align-items: flex-start; flex-direction: column; }
}
@media (max-width: 640px) {
  .status-filters { gap: 4px; }
  .status-filters button { padding: 8px 10px; }
  .detail-summary { gap: 14px; }
  .detail-status { width: 100%; }
  .detail-total { margin-left: 0; margin-right: auto; }
  .order-checklist, .admin-shipment-result { padding: 18px; }
  .record-disclosure > summary span { display: block; margin: 8px 0 0 16px; }
}
</style>
