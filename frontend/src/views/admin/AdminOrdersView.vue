<script setup lang="ts">
import {
  ElAlert,
  ElButton,
  ElCheckbox,
  ElForm,
  ElFormItem,
  ElInput,
  ElOption,
  ElPagination,
  ElPopconfirm,
  ElSelect,
  ElTable,
  ElTableColumn,
  ElTag,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { computed, onMounted, onBeforeUnmount, reactive, ref, watch } from 'vue'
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
import InPagePanel from '../../components/InPagePanel.vue'
import { useSessionStore } from '../../stores/session'
import { errorInfo, errorMessage } from '../../shared/errors'
import { showMessage } from '../../shared/message'
import {
  MailAttemptState,
  ErrorCode,
  OrderStatus,
  orderStatusLabels,
  emailStatusLabels,
} from '../../domain/enums'
import type { Id, MailAttempt, Order, OrderSummary, ShipmentNotice } from '../../domain/types'
import { formatMoney as money, formatOrderDate as date } from '../../shared/format'

const session = useSessionStore()
watch(
  () => session.revision,
  () => {
    disposed = true
    controller?.abort()
    orders.value = []
    selected.value = null
    delivery.value = null
    mailHistory.value = []
    mailTotal.value = 0
    total.value = 0
    form.tracking = ''
    forbidden.value = true
  },
  { flush: 'sync' },
)
const status = ref<OrderStatus | ''>(OrderStatus.PENDING_SHIPMENT)
const overdueOnly = ref(false)
const page = ref(1)
const total = ref(0)
const orders = ref<OrderSummary[]>([])
const selected = ref<Order | null>(null)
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
let controller: AbortController | undefined
let disposed = false

function handleError(rawCause: unknown) {
  const cause = errorInfo(rawCause)
  if (disposed || cause.name === 'AbortError') return
  if (cause.status === 401 || cause.code === ErrorCode.ACCESS_DENIED) {
    orders.value = []
    selected.value = null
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
  const result = await fetchAdminOrders(
    { status: status.value, overdue: overdueOnly.value ? true : undefined, page: targetPage },
    signal,
  )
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
    mailHistory.value = []
    mailTotal.value = 0
    await readList(targetPage, signal)
  })
}
function filterOverdue() {
  if (overdueOnly.value) status.value = ''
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
  if (!selected.value) panelTrigger.value = document.activeElement as HTMLElement | null
  return perform(async (signal) => {
    delivery.value = null
    mailHistory.value = []
    mailTotal.value = 0
    const detail = await fetchAdminOrder(id, signal)
    if (disposed) return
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
onMounted(() => load())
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
      <div>
        <h2 id="admin-orders-title">订单与发货</h2>
      </div>
    </div>
    <ElForm v-if="!forbidden" v-show="!selected" inline class="admin-toolbar" @submit.prevent="load(page)">
      <ElFormItem label="订单状态"
        ><ElSelect
          v-model="status"
          aria-label="订单状态"
          :empty-values="[null, undefined]"
          :disabled="busy"
          class="admin-status-select"
          @change="load(1)"
          ><ElOption label="全部状态" value="" /><ElOption
            v-for="(label, value) in statuses"
            :key="value"
            :label="label"
            :value="value" /></ElSelect
      ></ElFormItem>
      <ElFormItem
        ><ElCheckbox v-model="overdueOnly" :disabled="busy" @change="filterOverdue"
          >只看逾期订单</ElCheckbox
        ></ElFormItem
      >
      <ElFormItem><ElButton native-type="submit" :loading="busy">刷新订单</ElButton></ElFormItem>
    </ElForm>
    <ElAlert v-if="error" :title="error" type="error" show-icon :closable="false" />
    <div v-if="!forbidden" class="admin-workspace">
      <div v-show="!selected" class="admin-list-pane">
        <ElTable
          :data="orders"
          row-key="id"
          :current-row-key="selected?.id"
          highlight-current-row
          :empty-text="busy ? '正在读取订单…' : '当前筛选条件下没有订单。'"
          @row-click="(row) => openOrder(row.id)"
        >
          <ElTableColumn label="订单" min-width="180"
            ><template #default="{ row }"
              ><ElButton
                text
                type="primary"
                class="admin-order-row"
                :disabled="busy"
                :aria-label="`查看订单 ${row.id}`"
                @click.stop="openOrder(row.id)"
                >{{ row.id }}</ElButton
              >
              <div class="table-meta">{{ date(row.createdAt) }}</div></template
            ></ElTableColumn
          >
          <ElTableColumn label="状态" min-width="100"
            ><template #default="{ row }"
              ><ElTag effect="plain">{{ statuses[row.status as OrderStatus] }}</ElTag>
              <div v-if="row.overdueDays > 0" class="overdue-label">
                逾期 {{ row.overdueDays }} 天
              </div></template
            ></ElTableColumn
          >
          <ElTableColumn label="应付 / 租期" min-width="110"
            ><template #default="{ row }"
              >{{ money(row.totalAmount) }}
              <div class="table-meta">{{ row.rentalDays }} 天</div></template
            ></ElTableColumn
          >
        </ElTable>
        <ElPagination
          class="admin-pagination"
          :current-page="page"
          :page-size="10"
          :total="total"
          :disabled="busy"
          :pager-count="5"
          layout="total, prev, pager, next"
          @current-change="load"
        />
      </div>
      <InPagePanel v-if="selected" class="admin-detail" aria-label="管理订单详情"
        :title="`订单 #${selected.id}`" back-label="返回订单列表" :busy="busy"
        :return-focus="panelTrigger" @back="selected = null">
        <p>
          <ElTag effect="plain">{{ statuses[selected.status] }}</ElTag> · 应付
          {{ money(selected.totalAmount) }}
        </p>
        <ElTag v-if="selected.overdueDays > 0" type="danger" effect="plain"
          >逾期 {{ selected.overdueDays }} 天</ElTag
        >
        <div class="admin-order-content">
          <OrderDetails :order="selected" />
          <div class="admin-order-operations">
            <h3>订单处理</h3>
            <div v-if="selected.status === OrderStatus.RETURNING" class="return-completion">
              <p>请核对归还单号，并确认本订单全部卡带已收齐。确认后退还原押金，租金保留。</p>
              <ElPopconfirm
                title="确认本订单全部卡带已收齐？提交后将完成订单并模拟退还原押金。"
                confirm-button-text="已收齐，完成订单"
                cancel-button-text="暂不确认"
                :width="300"
                @confirm="completeReturn"
              >
                <template #reference
                  ><ElButton type="primary" :disabled="busy" class="complete-return-button"
                    >确认整单收齐</ElButton
                  ></template
                >
              </ElPopconfirm>
            </div>
            <ElButton :disabled="busy" @click="openOrder(selected.id)">刷新详情</ElButton>
            <ElForm
              v-if="selected.status === OrderStatus.PENDING_SHIPMENT"
              ref="shipmentForm"
              :model="form"
              :rules="shipmentRules"
              label-position="top"
              class="admin-shipment-form"
              :disabled="busy"
              @submit.prevent="submitShipment"
            >
              <ElFormItem label="物流单号" prop="tracking"
                ><ElInput v-model.trim="form.tracking" maxlength="255" placeholder="填写发货单号"
              /></ElFormItem>
              <p>提交后订单变为已发货，当前页面不支持修改物流信息。</p>
              <ElButton type="primary" native-type="submit" :loading="busy">确认发货</ElButton>
            </ElForm>
            <div v-else-if="selected.shippedAt" class="admin-shipment-result">
              <h3>发货通知</h3>
              <p class="section-hint">发货后提交一次通知，发送服务已受理不代表顾客已收到</p>
              <div v-if="delivery" aria-label="发货邮件状态">
                <p>收件邮箱：{{ delivery.recipientEmail }}</p>
                <p>通知创建：{{ date(delivery.createdAt) }}</p>
                <p>
                  邮件状态：<ElTag :type="canRetryMail ? 'danger' : 'info'">{{
                    emailStatusLabels[delivery.latestAttempt.state]
                  }}</ElTag>
                </p>
                <p>请求编号：{{ delivery.latestAttempt.id }} · {{ date(delivery.latestAttempt.updatedAt) }}</p>
                <p>平台邮件编号：{{ delivery.latestAttempt.platformMessageId ?? '尚未取得' }}</p>
                <ElAlert
                  v-if="delivery.latestAttempt.failureReason"
                  :title="delivery.latestAttempt.failureReason"
                  type="warning"
                  :closable="false"
                />
                <div class="mail-actions">
                  <ElButton :disabled="busy" @click="updateMail()">核实邮件结果</ElButton
                  ><ElButton v-if="canRetryMail" :disabled="busy" @click="updateMail(true)"
                    >重试发货邮件</ElButton
                  >
                </div>
                <h4>发送历史</h4>
                <p class="section-hint">每条记录对应一次发送请求；核实更新原请求结果，手动重试会产生新记录。</p>
                <ElTable :data="mailHistory" row-key="id" empty-text="暂无发送记录" class="mail-history">
                  <ElTableColumn label="请求 / 平台邮件编号" min-width="175"
                    ><template #default="{ row }"
                      >{{ row.id }}
                      <div class="table-meta">{{ row.platformMessageId ?? '尚未取得' }}</div></template
                    ></ElTableColumn
                  >
                  <ElTableColumn label="状态 / 原因" min-width="155"
                    ><template #default="{ row }"
                      >{{ emailStatusLabels[row.state as MailAttemptState] }}
                      <div v-if="row.failureReason" class="table-meta">{{ row.failureReason }}</div></template
                    ></ElTableColumn
                  >
                  <ElTableColumn label="创建 / 更新" min-width="180"
                    ><template #default="{ row }"
                      >{{ date(row.createdAt) }}
                      <div class="table-meta">{{ date(row.updatedAt) }}</div></template
                    ></ElTableColumn
                  >
                </ElTable>
                <ElPagination
                  :current-page="mailPage"
                  :page-size="5"
                  :total="mailTotal"
                  :disabled="busy"
                  :pager-count="5"
                  layout="total, prev, pager, next"
                  @current-change="loadMailPage"
                />
              </div>
            </div>
            <p v-else-if="selected.status !== OrderStatus.RETURNING" class="section-hint">当前订单无需发货处理</p>
          </div>
        </div>
      </InPagePanel>
    </div>
  </section>
</template>

<style scoped>
.admin-detail {
  min-width: 0;
}
.return-completion {
  margin: 20px 0;
}
.overdue-label {
  margin-top: 6px;
  color: var(--el-color-danger);
  font-size: 12px;
}
.admin-shipment-result {
  overflow-wrap: anywhere;
}
</style>
