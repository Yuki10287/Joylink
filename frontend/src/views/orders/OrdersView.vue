<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import {
  ElAlert,
  ElButton,
  ElCheckbox,
  ElCollapseTransition,
  ElEmpty,
  ElForm,
  ElFormItem,
  ElInput,
  ElPagination,
  ElPopconfirm,
  ElSkeleton,
  ElTag,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { OrderStatus, SiteView, UserRole } from '../../domain/enums'
import type { OrderListItem } from '../../domain/types'
import {
  formatMoney,
  formatOrderDate,
  orderStatusLabel,
  formatCountdown,
  paymentSecondsLeft,
  orderOverdueDays,
} from '../../shared/format'
import InPagePanel from '../../components/InPagePanel.vue'
import OrderDetails from '../../components/OrderDetails.vue'
import { useOrders } from './useOrders'
import SiteIcon from '../../components/SiteIcon.vue'
import OrderCartridges from '../../components/OrderCartridges.vue'
const orderShortcuts = [
  { status: OrderStatus.PENDING_PAYMENT, label: '待付款', icon: 'wallet' },
  { status: OrderStatus.PENDING_SHIPMENT, label: '待发货', icon: 'package' },
  { status: OrderStatus.SHIPPED, label: '待收货', icon: 'truck' },
  { status: OrderStatus.RENTING, label: '待寄回', icon: 'game' },
  { status: OrderStatus.RETURNING, label: '归还中', icon: 'return' },
] as const
const route = useRoute()
const overview = ref(route.name !== SiteView.ORDERS && !route.query.created)
const {
  currentUser,
  ordersError,
  ordersLoading,
  orderList,
  orderDetailLoading,
  orderDetails,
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
} = useOrders()
const visibleOrders = computed(() => overview.value ? orderList.value.slice(0, 2) : orderList.value)
const listTitle = computed(() => overview.value ? '最近订单' : status.value ? `${orderShortcuts.find(item => item.status === status.value)?.label ?? orderStatusLabel(status.value)}订单` : '全部订单')
watch(() => route.query.created, created => { if (created) overview.value = false })
function gameNames(order: OrderListItem) {
  return order.games.slice(0, 2).map(game => game.gameName).join('、') + (order.games.length > 2 ? ` 等 ${order.games.length} 款` : '')
}
const panelTrigger = ref<HTMLElement | null>(null)
const returnForm = ref<FormInstance>()
const returnRules: FormRules = {
  tracking: [
    {
      required: true,
      min: 1,
      max: 255,
      whitespace: true,
      message: '请填写 1～255 个字符的归还单号。',
      trigger: 'blur',
    },
  ],
}
async function submitReturn() {
  if (await returnForm.value?.validate().catch(() => false)) await returnCustomerOrder()
}
function filterStatus(value: OrderStatus | '') {
  overview.value = false
  status.value = value
  overdueOnly.value = false
  void loadOrders({ page: 1 })
}
function showOverview() {
  overview.value = true
  status.value = ''
  overdueOnly.value = false
  void loadOrders({ page: 1 })
}
function collapseDetailsFromBlank(orderId?: string) {
  if (window.getSelection()?.type === 'Range') return
  const expanded = orderId ? [orderDetails[orderId]] : Object.values(orderDetails)
  expanded.forEach(detail => { if (detail) void toggleOrderDetails(detail) })
}

</script>
<template>
  <ElAlert v-if="ordersError && !returnOrder" :title="ordersError" type="error" :closable="false" show-icon />
  <section v-if="currentUser?.role === UserRole.CUSTOMER" v-show="!returnOrder" class="orders-panel" aria-label="租赁记录" @click.self="collapseDetailsFromBlank()">
    <div class="order-hub-heading" @click.self="collapseDetailsFromBlank()"><h2>我的订单</h2><ElButton text :disabled="ordersLoading || actionBusy || orderDetailLoading !== null" @click="filterStatus('')">全部订单 →</ElButton></div>
    <div class="order-shortcuts" aria-label="按订单状态查看">
      <button v-for="shortcut in orderShortcuts" :key="shortcut.status" type="button" :aria-pressed="status === shortcut.status" :disabled="ordersLoading || actionBusy || orderDetailLoading !== null" @click="filterStatus(shortcut.status)">
        <SiteIcon :name="shortcut.icon" /><span>{{ shortcut.label }}</span>
      </button>
    </div>
    <ElForm
      v-if="!overview" inline
      class="orders-toolbar"
      :disabled="ordersLoading || actionBusy || orderDetailLoading !== null"
      @submit.prevent="loadOrders({ page: 1 })"
    >
      <ElFormItem><div class="order-history-filters" aria-label="历史订单筛选">
        <ElButton :aria-pressed="status === ''" @click="filterStatus('')">全部</ElButton>
        <ElButton :aria-pressed="status === OrderStatus.COMPLETED" @click="filterStatus(OrderStatus.COMPLETED)">已完成</ElButton>
        <ElButton :aria-pressed="status === OrderStatus.CANCELLED" @click="filterStatus(OrderStatus.CANCELLED)">已取消</ElButton>
      </div></ElFormItem>
      <ElFormItem
        ><ElCheckbox v-model="overdueOnly" @change="loadOrders({ page: 1 })">只看逾期</ElCheckbox></ElFormItem
      >
      <ElFormItem><ElButton native-type="submit" :loading="ordersLoading">刷新订单</ElButton></ElFormItem>
    </ElForm>
    <div class="order-list-heading" @click.self="collapseDetailsFromBlank()"><h3>{{ listTitle }}</h3><ElButton v-if="!overview" text :disabled="ordersLoading || actionBusy || orderDetailLoading !== null" @click="showOverview">返回概览</ElButton></div>
    <ElSkeleton v-if="ordersLoading" :rows="4" animated aria-label="正在读取订单" />
    <div v-else-if="orderList.length" class="orders-list" @click.self="collapseDetailsFromBlank()">
      <article v-for="order in visibleOrders" :key="order.id" class="order-card"
        :class="{ 'is-expanded': Boolean(orderDetails[order.id]) }" :data-order-id="order.id" @click.self="collapseDetailsFromBlank(order.id)">
        <div class="order-card-heading" @click.self="collapseDetailsFromBlank(order.id)">
          <div>
            <strong>订单 #{{ order.id }}</strong
            ><span>{{ formatOrderDate(order.createdAt) }}</span>
          </div>
          <div class="order-tags">
            <ElTag :type="order.status === OrderStatus.PENDING_PAYMENT ? 'warning' : order.status === OrderStatus.COMPLETED ? 'success' : 'info'" effect="plain">{{
              orderStatusLabel(order.status)
            }}</ElTag>
            <ElTag v-if="orderOverdueDays(order, now) > 0" type="danger" effect="plain"
              >逾期 {{ orderOverdueDays(order, now) }} 天</ElTag
            >
          </div>
        </div>
        <div class="order-card-overview" @click.self="collapseDetailsFromBlank(order.id)">
          <OrderCartridges :games="order.games" :order="orderDetails[order.id]"
            :disabled="orderDetailLoading !== null || actionBusy" :controls-id="`order-details-${order.id}`"
            @expand="toggleOrderDetails(order)" @blank-click="collapseDetailsFromBlank(order.id)" />
          <div v-show="!orderDetails[order.id]" class="order-card-copy" @click.self="collapseDetailsFromBlank(order.id)">
            <h4 class="order-game-names">{{ gameNames(order) }}</h4>
            <p v-if="order.status === OrderStatus.PENDING_SHIPMENT" class="order-next-step">付款成功，等待商家发货</p>
            <p v-else-if="order.status === OrderStatus.SHIPPED" class="order-next-step">卡带已寄出，收到后请确认收货</p>
            <p v-else-if="order.status === OrderStatus.RENTING" class="order-next-step">租赁中 · {{ formatOrderDate(order.returnDueAt) }} 前归还</p>
            <p v-else-if="order.status === OrderStatus.RETURNING" class="order-next-step">已寄回，等待商家收齐后退押金</p>
            <p v-else-if="order.status === OrderStatus.COMPLETED" class="order-next-step">已完成 · 模拟退押金 {{ formatMoney(order.refundAmount) }}</p>
            <p v-else-if="order.status === OrderStatus.CANCELLED" class="order-next-step">{{ order.refundResult ? '已取消 · 租金与押金已模拟退还' : '已取消 · 未付款' }}</p>
            <p class="order-amount-line">租期 {{ order.rentalDays }} 天 <span>·</span> {{ order.paidAt ? '已付' : '应付' }} <strong>{{ formatMoney(order.totalAmount) }}</strong><span>（含押金）</span></p>
            <div v-if="order.status === OrderStatus.PENDING_PAYMENT" class="payment-deadline">
              <strong>剩余支付时间 {{ formatCountdown(paymentSecondsLeft(order, now)) }}</strong>
              <span v-if="paymentSecondsLeft(order, now) === 0">支付期限已到，请刷新核对订单状态。</span>
            </div>
          </div>
        </div>
        <div class="order-actions-row" @click.self="collapseDetailsFromBlank(order.id)">
          <ElButton
            class="order-detail-toggle"
            :aria-expanded="Boolean(orderDetails[order.id])"
            :aria-controls="`order-details-${order.id}`"
            :disabled="orderDetailLoading !== null || actionBusy"
            @click="toggleOrderDetails(order)"
            >{{
              orderDetailLoading === order.id ? '读取中…' : orderDetails[order.id] ? '收起详情' : '查看详情'
            }}</ElButton
          >
        <div
          class="order-card-actions"
          v-if="
            [
              OrderStatus.PENDING_PAYMENT,
              OrderStatus.PENDING_SHIPMENT,
              OrderStatus.SHIPPED,
              OrderStatus.RENTING,
            ].includes(order.status)
          "
        >
          <ElButton
            v-if="order.status === OrderStatus.PENDING_PAYMENT"
            type="primary"
            class="order-pay-button"
            :disabled="actionBusy || orderDetailLoading !== null || paymentSecondsLeft(order, now) === 0"
            :loading="action?.id === order.id && action.kind === 'payment'"
            @click="payPendingOrder(order)"
            >模拟支付</ElButton
          >
          <ElPopconfirm
            v-if="[OrderStatus.PENDING_PAYMENT, OrderStatus.PENDING_SHIPMENT].includes(order.status)"
            title="确认取消整笔订单？已支付且未发货时，将模拟退还原租金和押金。"
            confirm-button-text="确认取消订单"
            cancel-button-text="保留订单"
            :width="300"
            @confirm="cancelCustomerOrder(order)"
          >
            <template #reference
              ><ElButton
                class="order-cancel-button"
                :disabled="actionBusy || orderDetailLoading !== null"
                :loading="action?.id === order.id && action.kind === 'cancellation'"
                >取消订单</ElButton
              ></template
            >
          </ElPopconfirm>
          <ElPopconfirm
            v-if="order.status === OrderStatus.SHIPPED"
            :title="'确认已收到卡带？提交后开始计算 ' + order.rentalDays + ' 天租期。'"
            confirm-button-text="已收到，开始租期"
            cancel-button-text="取消"
            :width="300"
            @confirm="receiveOrder(order)"
            @cancel="receiptConfirmId = null"
          >
            <template #reference
              ><ElButton
                type="primary"
                :disabled="actionBusy || orderDetailLoading !== null"
                :loading="action?.id === order.id && action.kind === 'receipt'"
                @click="receiptConfirmId = order.id"
                >确认收货</ElButton
              ></template
            >
          </ElPopconfirm>
          <ElButton
            v-if="order.status === OrderStatus.RENTING"
            type="primary"
            :disabled="actionBusy || orderDetailLoading !== null"
            @click="panelTrigger = $event.currentTarget as HTMLElement; openReturn(order)"
            >提交整单归还</ElButton
          >
          <span v-if="order.status === OrderStatus.PENDING_PAYMENT" class="order-pay-hint"
            >本地模拟，不产生真实扣款</span
          >
        </div>
        </div>
        <ElCollapseTransition>
          <div v-if="orderDetails[order.id]" class="order-expanded-details" @click.self="collapseDetailsFromBlank(order.id)">
            <OrderDetails :id="`order-details-${order.id}`" :order="orderDetails[order.id]!" />
          </div>
        </ElCollapseTransition>
        <p v-if="orderOverdueDays(order, now) > 0" class="order-stage-hint">
          逾期仅作记录，不增加费用；整单收齐后仍退还原押金。
        </p>
      </article>
    </div>
    <ElEmpty
      v-else-if="!ordersError"
      :description="
        status || overdueOnly ? '当前筛选条件下没有订单。' : '还没有订单，确认下单后会显示在这里。'
      "
      :image-size="80"
    />
    <ElPagination
      v-if="!overview && currentUser && orderTotal > 0"
      :current-page="orderPage"
      :page-size="10"
      :total="orderTotal"
      :disabled="ordersLoading || actionBusy || orderDetailLoading !== null"
      :pager-count="5"
      layout="total, prev, pager, next"
      @current-change="(page) => loadOrders({ page })"
    />
    <p v-if="orderList.length" class="orders-footnote">金额与地址以下单时保存的信息为准 · 时间为北京时间</p>
  </section>
  <InPagePanel :return-focus="panelTrigger" v-if="returnOrder" class="order-return-panel"
    :title="`归还订单 #${returnOrder.id}`" back-label="取消归还" :busy="actionBusy" @back="returnOrder = null">
    <p>请寄出本订单的全部卡带后填写归还单号。提交后等待管理员收齐确认；归还单号提交成功后不能修改。</p>
    <ElAlert v-if="ordersError" :title="ordersError" type="error" :closable="false" show-icon />
    <ElForm
      ref="returnForm"
      class="return-form"
      :model="{ tracking: returnTracking }"
      :rules="returnRules"
      :disabled="actionBusy"
      label-position="top"
      @submit.prevent="submitReturn"
    >
      <ElFormItem label="归还单号" prop="tracking"
        ><ElInput
          v-model.trim="returnTracking"
          name="returnTracking"
          maxlength="255"
          placeholder="填写归还物流单号"
      /></ElFormItem>
      <ElButton type="primary" native-type="submit" :loading="actionBusy">确认提交归还</ElButton>
    </ElForm>
  </InPagePanel>
</template>
<style scoped>
.orders-panel { padding: 20px; margin-top: 0; }
.order-hub-heading { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-bottom: 8px; }
.order-hub-heading h2 { margin: 0; font-size: 23px; }
.order-shortcuts { display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); gap: 12px; padding-bottom: 12px; margin-bottom: 12px; border-bottom: 1px solid var(--jl-border); }
.order-shortcuts button { display: flex; flex-direction: column; align-items: center; gap: 7px; padding: 10px 4px; border: 0; border-radius: 12px; background: transparent; color: var(--jl-ink); font: inherit; font-size: 14px; cursor: pointer; }
.order-shortcuts button[aria-pressed="true"] { color: var(--jl-primary-strong); background: var(--jl-primary-soft); }
.order-shortcuts button:hover { background: var(--jl-subtle); }
.order-shortcuts button:disabled { cursor: wait; opacity: .6; }
.order-shortcuts .site-icon { width: 28px; height: 28px; }
.order-list-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 14px; }
.order-list-heading h3 { margin: 0; font-size: 14px; font-weight: 500; color: var(--jl-muted); }
.order-history-filters { display: flex; gap: 8px; flex-wrap: wrap; }
.order-history-filters .el-button { margin-left: 0; }
.order-history-filters [aria-pressed="true"] { color: var(--jl-primary-strong); border-color: var(--jl-primary-strong); }
.orders-toolbar { display: flex; flex-wrap: wrap; gap: 4px 16px; }
.orders-toolbar :deep(.el-form-item) { margin-right: 0; margin-bottom: 12px; }
.order-card {
  min-width: 0;
  padding: 18px 20px;
  display: grid;
  grid-template-columns: minmax(0, 1fr) 130px;
  column-gap: 18px;
}
.order-card-heading { grid-column: 1 / -1; align-items: center; padding-bottom: 10px; }
.order-card-heading > div:first-child { display: flex; flex-wrap: wrap; align-items: baseline; gap: 6px 14px; }
.order-card-heading strong { font-size: 12px; font-weight: 500; color: var(--jl-muted); }
.order-card-heading > div > span:not(.el-tag) { font-size: 12px; }
.order-card-overview { display: flex; align-items: center; gap: 24px; padding-top: 12px; }
.order-card-copy { flex: 1; min-width: 0; }
.order-game-names { margin: 0 0 9px; font-size: 18px; line-height: 1.6; overflow-wrap: anywhere; }
.order-next-step { margin: 0 0 8px; color: var(--jl-primary-strong); font-size: 14px; line-height: 1.7; }
.order-amount-line { margin: 0; color: var(--jl-muted); font-size: 13px; line-height: 1.8; }
.order-amount-line strong { color: var(--jl-ink); font-size: 16px; }
.order-amount-line > span { margin-inline: 5px; }
.order-actions-row { display: flex; flex-direction: column-reverse; align-items: stretch; justify-content: center; gap: 10px; padding-top: 12px; }
.order-actions-row .order-card-actions { margin: 0; padding: 0; border: 0; flex-direction: column; align-items: stretch; gap: 10px; }
.order-actions-row .el-button { margin-left: 0; }
.order-actions-row .order-pay-hint { text-align: center; font-size: 11px; }
.order-expanded-details { grid-column: 1 / -1; }
.order-card.is-expanded .order-card-overview { grid-column: 1 / -1; padding: 18px 0 24px; }
.order-card.is-expanded .order-actions-row { grid-column: 1 / -1; flex-direction: row; align-items: center; justify-content: space-between; flex-wrap: wrap; padding-top: 16px; border-top: 1px solid var(--jl-border); }
.order-card.is-expanded .order-card-actions { flex-direction: row; flex-wrap: wrap; align-items: center; }
.order-card.is-expanded .order-detail-toggle { margin-right: auto; }
.order-stage-hint { grid-column: 1 / -1; }
.order-tags {
  justify-items: end;
}
.order-card-actions {
  flex-wrap: wrap;
}
.payment-deadline {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 20px;
  margin-top: 16px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.payment-deadline strong {
  color: var(--el-color-primary);
  font-variant-numeric: tabular-nums;
}
.order-stage-hint {
  margin: 16px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.orders-footnote { margin: 24px 0 0; color: var(--jl-muted); font-size: 13px; text-align: center; }
@media (max-width: 760px) {
  .order-card { grid-template-columns: minmax(0, 1fr); }
  .order-card-overview { gap: 14px; }
  .order-actions-row { flex-direction: row; align-items: center; justify-content: space-between; flex-wrap: wrap; }
  .order-actions-row .order-card-actions { flex-direction: row; flex-wrap: wrap; align-items: center; justify-content: flex-end; }
}
@media (max-width: 560px) {
  .orders-panel { padding: 16px 12px; }
  .order-shortcuts { gap: 2px; }
  .order-shortcuts button { font-size: 12px; padding: 10px 2px; }
  .order-shortcuts .site-icon { width: 23px; height: 23px; }
  .order-card { padding: 14px 12px; }
  .order-card-heading { align-items: flex-start; }
  .order-card-heading > div:first-child { flex-direction: column; }
  .order-card-overview { gap: 10px; align-items: center; }
  .order-game-names { font-size: 15px; margin-bottom: 7px; }
  .order-next-step { font-size: 12px; }
  .order-amount-line { font-size: 12px; }
  .order-amount-line strong { font-size: 14px; }
  .order-amount-line > span { margin-inline: 2px; }
  .payment-deadline { margin-top: 8px; font-size: 12px; }
  .order-actions-row { justify-content: flex-end; }
  .order-actions-row .order-detail-toggle { margin-right: auto; }
  .order-actions-row .order-card-actions { gap: 7px; }
}
@media (prefers-reduced-motion: reduce) { .order-expanded-details { transition: none !important; } }
</style>
